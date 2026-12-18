package com.apexstudio.app.data.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

/**
 * Offscreen renderer for the transition picker's live preview and card
 * thumbnails. It runs the REAL export shader (the same packed A/B
 * rewrite [PackedTransitionGlEffect] uses) on the user's two clip
 * boundary frames, so what Prince sees before Apply is what export
 * renders — for GL Pro shaders too, which previously degraded to a
 * dark illustrative gradient (Prince, 16 Dec 2026).
 *
 * On-demand only: programs are LRU-cached (max 4), frames are rendered
 * per progress step by the caller and cached there. Nothing is bundled,
 * so the APK does not grow with 254 thumbnail images.
 *
 * All rendering is serialized on one lock with a single kept EGL
 * context; any failure returns null (never throws) and the caller
 * falls back to a bright demo frame pair through the same shader.
 */
internal object TransitionPickerGlRenderer {
    private const val TAG = "TransitionPickerGl"
    private const val MAX_PROGRAMS = 4
    private const val VERTEX_SHADER = """#version 300 es
in vec4 aFramePosition;
out vec2 vTexCoord;
void main() {
    gl_Position = aFramePosition;
    vTexCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""
    private val QUAD = floatArrayOf(
        -1f, -1f, 0f, 1f,
        1f, -1f, 0f, 1f,
        -1f, 1f, 0f, 1f,
        1f, 1f, 0f, 1f
    )

    private val lock = Any()
    private var display: EGLDisplay? = null
    private var eglContext: EGLContext? = null
    private var surface: EGLSurface? = null
    private var eglFailed = false
    private var noiseTexture = 0
    private var lumaTexture = 0
    private val programs = LinkedHashMap<String, Int>(4, 0.75f, true)

    fun render(
        context: Context,
        glId: String,
        fromFrame: Bitmap,
        toFrame: Bitmap,
        progress: Float,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap? {
        if (glId.isBlank() || outputWidth !in 2..1024 || outputHeight !in 2..1024 ||
            fromFrame.isRecycled || toFrame.isRecycled
        ) return null
        synchronized(lock) {
            return try {
                renderLocked(context, glId, fromFrame, toFrame, progress, outputWidth, outputHeight)
            } catch (failure: Exception) {
                Log.w(TAG, "Picker GL render failed for $glId", failure)
                null
            } catch (failure: OutOfMemoryError) {
                Log.w(TAG, "Picker GL render OOM for $glId", failure)
                null
            }
        }
    }

    private fun renderLocked(
        context: Context,
        glId: String,
        fromFrame: Bitmap,
        toFrame: Bitmap,
        progress: Float,
        width: Int,
        height: Int
    ): Bitmap? {
        if (!ensureEgl()) return null
        if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
            Log.w(TAG, "eglMakeCurrent failed: ${EGL14.eglGetError()}")
            return null
        }
        val info = GlTransitionManifest.load(context).firstOrNull { it.id == glId } ?: return null
        val program = programFor(context, glId) ?: return null

        var packedTexture = 0
        var fbo = 0
        var outputTexture = 0
        try {
            packedTexture = uploadPacked(fromFrame, toFrame, width, height)
            // Texture 0 is never sampled (Transition Fix pack): a failed
            // upload returns null so the picker keeps its demo/labelled
            // fallback instead of rendering a sampled-black thumbnail.
            if (!TransitionWindowMath.isSampleableTexture(packedTexture)) return null
            val fboIds = IntArray(1)
            GLES30.glGenFramebuffers(1, fboIds, 0)
            fbo = fboIds[0]
            val texIds = IntArray(1)
            GLES30.glGenTextures(1, texIds, 0)
            outputTexture = texIds[0]
            if (fbo == 0 || !TransitionWindowMath.isSampleableTexture(outputTexture)) {
                Log.w(TAG, "Picker GL framebuffer/texture allocation failed")
                return null
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, outputTexture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, outputTexture, 0
            )
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                Log.w(TAG, "Framebuffer incomplete")
                return null
            }
            GLES30.glViewport(0, 0, width, height)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glUseProgram(program)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, packedTexture)
            uniform1i(program, "uPacked", 0)
            uniform1f(program, "uProgress", progress.coerceIn(0f, 1f))
            uniform1f(program, "uRatio", width.toFloat() / height.toFloat())
            var nextUnit = 1
            for (param in info.params) {
                val location = GLES30.glGetUniformLocation(program, param.name)
                if (location < 0) continue
                val values = param.default
                fun v(index: Int): Float = values.getOrElse(index) { values.lastOrNull() ?: 0f }
                when (param.type.lowercase()) {
                    "sampler2d" -> {
                        val texture = when (param.name) {
                            "uDisplacementMap" -> noiseTexture()
                            "uLuma" -> lumaTexture()
                            else -> return null
                        }
                        if (texture == 0) return null
                        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + nextUnit)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                        GLES30.glUniform1i(location, nextUnit)
                        nextUnit++
                    }
                    "int", "bool" -> GLES30.glUniform1i(location, v(0).toInt())
                    "ivec2" -> GLES30.glUniform2i(location, v(0).toInt(), v(1).toInt())
                    "vec2" -> GLES30.glUniform2f(location, v(0), v(1))
                    "vec3" -> GLES30.glUniform3f(location, v(0), v(1), v(2))
                    "vec4" -> GLES30.glUniform4f(location, v(0), v(1), v(2), v(3))
                    else -> GLES30.glUniform1f(location, v(0))
                }
            }

            // The rewritten wrapper declares uLastFrame for the
            // BOTH_MISSING guard (RealFix). In the picker both packed
            // halves always come from real decoded bitmaps, so binding
            // the packed texture here makes the guarded branch show a
            // real frame (never black) instead of an unbound sampler.
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + nextUnit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, packedTexture)
            uniform1i(program, "uLastFrame", nextUnit)

            val attrib = GLES30.glGetAttribLocation(program, "aFramePosition")
            if (attrib < 0) return null
            val buffer = ByteBuffer.allocateDirect(QUAD.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(QUAD); position(0) }
            GLES30.glEnableVertexAttribArray(attrib)
            GLES30.glVertexAttribPointer(attrib, 4, GLES30.GL_FLOAT, false, 0, buffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glDisableVertexAttribArray(attrib)
            GLES30.glFinish()

            val pixels = ByteBuffer.allocateDirect(width * height * 4)
                .order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            pixels.rewind()
            val argb = IntArray(width * height)
            val row = ByteArray(width * 4)
            for (y in 0 until height) {
                // GL origin is bottom-left; Bitmap rows are top-first.
                pixels.position((height - 1 - y) * width * 4)
                pixels.get(row)
                for (x in 0 until width) {
                    val r = row[x * 4].toInt() and 0xFF
                    val g = row[x * 4 + 1].toInt() and 0xFF
                    val b = row[x * 4 + 2].toInt() and 0xFF
                    argb[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            if (outputTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(outputTexture), 0)
            if (packedTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(packedTexture), 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
    }

    private fun uniform1i(program: Int, name: String, value: Int) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform1i(location, value)
    }

    private fun uniform1f(program: Int, name: String, value: Float) {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location >= 0) GLES30.glUniform1f(location, value)
    }

    private fun uploadPacked(fromFrame: Bitmap, toFrame: Bitmap, width: Int, height: Int): Int {
        val packed = Bitmap.createBitmap(width * 2, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(packed)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(fromFrame, null, Rect(0, 0, width, height), paint)
            canvas.drawBitmap(toFrame, null, Rect(width, 0, width * 2, height), paint)
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            if (!TransitionWindowMath.isSampleableTexture(ids[0])) return 0
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, packed, 0)
            return ids[0]
        } finally {
            packed.recycle()
        }
    }

    private fun programFor(context: Context, glId: String): Int? {
        programs[glId]?.let { return it }
        val raw = try {
            context.assets.open("gl_transitions/$glId.glsl").bufferedReader().use { it.readText() }
        } catch (failure: Exception) {
            Log.w(TAG, "Shader asset missing: $glId", failure)
            return null
        }
        val rewritten = PackedTransitionShaderSource.rewrite(raw) ?: return null
        val vertex = compile(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragment = compile(GLES30.GL_FRAGMENT_SHADER, rewritten)
        if (vertex == 0 || fragment == 0) {
            if (vertex != 0) GLES30.glDeleteShader(vertex)
            if (fragment != 0) GLES30.glDeleteShader(fragment)
            return null
        }
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertex)
        GLES30.glAttachShader(program, fragment)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.w(TAG, "Program link failed for $glId: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return null
        }
        programs[glId] = program
        while (programs.size > MAX_PROGRAMS) {
            val eldest = programs.entries.iterator().next()
            GLES30.glDeleteProgram(eldest.value)
            programs.remove(eldest.key)
        }
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.w(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun noiseTexture(): Int {
        if (noiseTexture != 0) return noiseTexture
        val size = 256
        val random = Random(0x4150455853545544L)
        val pixels = IntArray(size * size) {
            val value = random.nextInt(256)
            (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
        noiseTexture = uploadBitmap(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888))
        return noiseTexture
    }

    private fun lumaTexture(): Int {
        if (lumaTexture != 0) return lumaTexture
        val size = 256
        val pixels = IntArray(size * size) { index ->
            val x = index % size
            val y = index / size
            val value = ((0.7f * x + 0.3f * y) / (size - 1) * 255f).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
        lumaTexture = uploadBitmap(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888))
        return lumaTexture
    }

    private fun uploadBitmap(bitmap: Bitmap): Int {
        try {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            if (!TransitionWindowMath.isSampleableTexture(ids[0])) return 0
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            return ids[0]
        } finally {
            bitmap.recycle()
        }
    }

    private fun ensureEgl(): Boolean {
        if (eglContext != null) return true
        if (eglFailed) return false
        val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
            !EGL14.eglInitialize(eglDisplay, version, 0, version, 1)
        ) {
            eglFailed = true
            return false
        }
        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT (not exposed by android.opengl.EGL14)
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] == 0 || configs[0] == null
        ) {
            eglFailed = true
            return false
        }
        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        val context = EGL14.eglCreateContext(
            eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0
        )
        if (context == EGL14.EGL_NO_CONTEXT) {
            eglFailed = true
            return false
        }
        val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val pbuffer = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfaceAttribs, 0)
        if (pbuffer == EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroyContext(eglDisplay, context)
            eglFailed = true
            return false
        }
        display = eglDisplay
        eglContext = context
        surface = pbuffer
        return true
    }
}
