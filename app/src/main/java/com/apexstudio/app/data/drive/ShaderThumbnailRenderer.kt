package com.apexstudio.app.data.drive

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log

/**
 * Renders a downloaded pack shader on an offscreen EGL surface and reads back a bitmap.
 * Uses the same wrapped GLSL as preview and export, so the card thumbnail is the real look.
 */
object ShaderThumbnailRenderer {
    private const val TAG = "ShaderThumbnail"
    private const val SIZE = 128

    private var display: EGLDisplay? = null
    private var context: EGLContext? = null
    private var surface: EGLSurface? = null
    private var failed = false

    @Synchronized
    fun render(
        shaderSource: String,
        sample: Bitmap,
        settings: ShaderSettings = ShaderSettings(),
        animated: Boolean = false,
    ): Bitmap? {
        if (!ensureEgl()) return null
        val program = buildProgram(shaderSource) ?: return null
        val textures = IntArray(2)
        val fbo = IntArray(1)
        try {
            GLES20.glGenTextures(2, textures, 0)
            val inputTex = textures[0]
            val targetTex = textures[1]
            fun params(tex: Int) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            }
            params(inputTex)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, sample, 0)
            params(targetTex)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                SIZE, SIZE, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
            )
            GLES20.glGenFramebuffers(1, fbo, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, targetTex, 0,
            )
            GLES20.glViewport(0, 0, SIZE, SIZE)
            GLES20.glUseProgram(program)
            val vertex = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
            val buf = IntArray(1)
            GLES20.glGenBuffers(1, buf, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf[0])
            GLES20.glBufferData(
                GLES20.GL_ARRAY_BUFFER, vertex.size * 4,
                java.nio.FloatBuffer.wrap(vertex), GLES20.GL_STATIC_DRAW,
            )
            val aPos = GLES20.glGetAttribLocation(program, "a_pos")
            GLES20.glEnableVertexAttribArray(aPos)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, inputTex)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_tex"), 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "u_texel"), 1f / SIZE, 1f / SIZE)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_strength"), settings.strength)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_time"), if (animated) 1f else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_brightness"), settings.brightness)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_contrast"), settings.contrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_saturation"), settings.saturation)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_bypass"), 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_size"), settings.size)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_angle"), Math.toRadians(settings.angle.toDouble()).toFloat())
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "u_tint"), settings.tintRgb[0], settings.tintRgb[1], settings.tintRgb[2])
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_temp"), settings.temperature)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_tintShift"), settings.tintShift)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_sharpness"), settings.sharpness)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_vignette"), settings.vignette)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_grain"), settings.grain)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_blend"), settings.blendMode.toFloat())
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDeleteBuffers(1, buf, 0)
            val pixels = IntArray(SIZE * SIZE)
            val raw = java.nio.ByteBuffer.allocateDirect(SIZE * SIZE * 4)
            GLES20.glReadPixels(0, 0, SIZE, SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, raw)
            raw.rewind()
            val row = ByteArray(SIZE * 4)
            val flipped = IntArray(SIZE * SIZE)
            for (y in 0 until SIZE) {
                raw.get(row)
                val srcY = SIZE - 1 - y
                for (x in 0 until SIZE) {
                    val i = x * 4
                    val r = row[i].toInt() and 0xFF
                    val g = row[i + 1].toInt() and 0xFF
                    val b = row[i + 2].toInt() and 0xFF
                    val a = row[i + 3].toInt() and 0xFF
                    pixels[srcY * SIZE + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            System.arraycopy(pixels, 0, flipped, 0, pixels.size)
            return Bitmap.createBitmap(flipped, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail render failed", e)
            return null
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            if (fbo[0] != 0) GLES20.glDeleteFramebuffers(1, fbo, 0)
            if (textures[0] != 0) GLES20.glDeleteTextures(2, textures, 0)
            GLES20.glDeleteProgram(program)
        }
    }

    private fun buildProgram(shaderSource: String): Int? {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER) ?: return null
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, ShaderPackAdapter.wrapPack(shaderSource))
        if (fs == null) {
            GLES20.glDeleteShader(vs)
            return null
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] == 0) {
            Log.w(TAG, "Program link failed: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            return null
        }
        return program
    }

    private fun compile(type: Int, src: String): Int? {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.w(TAG, "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return null
        }
        return shader
    }

    private fun ensureEgl(): Boolean {
        if (context != null) return true
        if (failed) return false
        val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
            !EGL14.eglInitialize(eglDisplay, version, 0, version, 1)
        ) {
            failed = true
            return false
        }
        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] == 0 || configs[0] == null
        ) {
            failed = true
            return false
        }
        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        val eglContext = EGL14.eglCreateContext(
            eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0,
        )
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            failed = true
            return false
        }
        val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val pbuffer = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfaceAttribs, 0)
        if (pbuffer == EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            failed = true
            return false
        }
        if (!EGL14.eglMakeCurrent(eglDisplay, pbuffer, pbuffer, eglContext)) {
            EGL14.eglDestroySurface(eglDisplay, pbuffer)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            failed = true
            return false
        }
        display = eglDisplay
        context = eglContext
        surface = pbuffer
        return true
    }

    private const val VERTEX_SHADER = """
        attribute vec2 a_pos;
        varying vec2 v_uv;
        void main() {
            v_uv = a_pos * 0.5 + 0.5;
            gl_Position = vec4(a_pos, 0.0, 1.0);
        }
    """
}
