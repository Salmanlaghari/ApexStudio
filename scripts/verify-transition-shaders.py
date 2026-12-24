#!/usr/bin/env python3
"""Compile/render every bundled gl_transitions shader on host Mesa EGL.

NOT an Android/device test. For each manifest entry the production
fragment shader (assets/gl_transitions/<id>.glsl, #version 300 es) is
compiled and rendered with uFrom=solid red, uTo=solid blue and the
manifest parameter defaults at uProgress 0.0 / 0.5 / 1.0.

Black-frame guard: the frame at both ends of the transition window
(p=0 and p=1) must not be mostly black and must be opaque; a dark
midpoint is only a warning (fade-through-black is legitimately black
half-way). Requires numpy and PyOpenGL.

Packed pass (16 Dec 2026 black-preview regression): every shader is
also rendered through the production packed A/B rewrite (mirror of
PackedTransitionShaderSource.rewrite, including the alpha-coverage
freeze fallback) with a 2W x H packed texture — left red, right blue —
and again with one half transparent, which must freeze on the other
clip instead of going black. The original pass alone could not catch
packed-path defects because preview/export never run the raw shader.
"""
import ctypes
import json
import os
import re
from pathlib import Path

os.environ.setdefault("PYOPENGL_PLATFORM", "egl")
os.environ.setdefault("EGL_PLATFORM", "surfaceless")
import numpy as np
from OpenGL import EGL as egl
from OpenGL import GLES3 as gl

VERTEX = """#version 300 es
in vec4 aFramePosition;
out vec2 vTexCoord;
void main() {
    gl_Position = aFramePosition;
    vTexCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""
SIZE = 64


def make_texture(pixels):
    tex = gl.glGenTextures(1)
    gl.glBindTexture(gl.GL_TEXTURE_2D, tex)
    for param in (gl.GL_TEXTURE_MIN_FILTER, gl.GL_TEXTURE_MAG_FILTER):
        gl.glTexParameteri(gl.GL_TEXTURE_2D, param, gl.GL_LINEAR)
    for param in (gl.GL_TEXTURE_WRAP_S, gl.GL_TEXTURE_WRAP_T):
        gl.glTexParameteri(gl.GL_TEXTURE_2D, param, gl.GL_CLAMP_TO_EDGE)
    gl.glTexImage2D(gl.GL_TEXTURE_2D, 0, gl.GL_RGBA, SIZE, SIZE, 0,
                    gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, pixels)
    return tex


def compile_shader(kind, text):
    shader = gl.glCreateShader(kind)
    gl.glShaderSource(shader, text)
    gl.glCompileShader(shader)
    if not gl.glGetShaderiv(shader, gl.GL_COMPILE_STATUS):
        log = gl.glGetShaderInfoLog(shader)
        gl.glDeleteShader(shader)
        raise RuntimeError(f"compile failed: {log!r}")
    return shader


def set_param(program, param, texture_unit):
    loc = gl.glGetUniformLocation(program, param["name"])
    if loc < 0:
        return texture_unit
    kind = param["type"].lower()
    default = param.get("default")
    if isinstance(default, str):
        # Legacy manifest entries store vec defaults as "vec2(0.0, 1.0)";
        # mirror GlTransitionManifest.parseDefaults' number extraction.
        values = [float(v) for v in re.findall(
            r"(?<![A-Za-z_])[-+]?(?:\d*\.?\d+)(?:[eE][-+]?\d+)?(?![A-Za-z_])", default)]
    elif isinstance(default, list):
        values = default
    else:
        values = [default]
    if kind == "sampler2d":
        gl.glUniform1i(loc, texture_unit)
        return texture_unit + 1
    if kind in ("int", "bool"):
        gl.glUniform1i(loc, int(values[0] or 0))
    elif kind == "ivec2":
        gl.glUniform2i(loc, int(values[0] or 0), int(values[1] if len(values) > 1 else values[0] or 0))
    elif kind == "float":
        gl.glUniform1f(loc, float(values[0] or 0.0))
    elif kind in ("vec2", "vec3", "vec4"):
        n = int(kind[-1])
        vals = [float(v or 0.0) for v in values[:n]]
        vals += [vals[-1] if vals else 0.0] * (n - len(vals))
        getattr(gl, f"glUniform{n}f")(loc, *vals)
    else:
        raise RuntimeError(f"unsupported param type {kind}")
    return texture_unit


def rewrite_packed(source):
    """Mirror of PackedTransitionShaderSource.rewrite (Kotlin)."""
    if "uniform sampler2D uFrom;" not in source or "uniform sampler2D uTo;" not in source:
        return None
    if "void main()" not in source:
        return None
    rewritten = source.replace(
        "uniform sampler2D uFrom;",
        "uniform sampler2D uPacked;\n"
        "vec2 packedFrom(vec2 uv) { return vec2(clamp(uv.x, 0.0, 1.0) * 0.5, clamp(uv.y, 0.0, 1.0)); }\n"
        "vec2 packedTo(vec2 uv) { return vec2(0.5 + clamp(uv.x, 0.0, 1.0) * 0.5, clamp(uv.y, 0.0, 1.0)); }",
        1)
    rewritten = rewritten.replace("uniform sampler2D uTo;", "", 1)
    rewritten = re.sub(r"texture\(\s*uFrom\s*,\s*([^)]+)\)",
                       r"texture(uPacked, packedFrom(\1))", rewritten)
    rewritten = re.sub(r"texture\(\s*uTo\s*,\s*([^)]+)\)",
                       r"texture(uPacked, packedTo(\1))", rewritten)
    # Comments may still mention uFrom/uTo (e.g. "Ported uFrom <url>");
    # the Kotlin lexer ignores them, so only fail on live references.
    live = re.sub(r"//[^\n]*", "", rewritten)
    live = re.sub(r"/\*.*?\*/", "", live, flags=re.S)
    # Local variables may shadow uFrom/uTo (vec4 uFrom = ...); only a
    # surviving sampler declaration or texture() call is a failure.
    if re.search(r"uniform\s+sampler2D\s+u(From|To)\b|texture\(\s*u(From|To)\b", live):
        return None
    rewritten = rewritten.replace("void main()", "void packedTransitionMain()", 1)
    rewritten += """
void main() {
    vec4 packedA = texture(uPacked, packedFrom(vTexCoord));
    vec4 packedB = texture(uPacked, packedTo(vTexCoord));
    if (packedA.a < 0.5 && packedB.a >= 0.5) {
        fragColor = vec4(packedB.rgb, 1.0);
        return;
    }
    if (packedB.a < 0.5 && packedA.a >= 0.5) {
        fragColor = vec4(packedA.rgb, 1.0);
        return;
    }
    packedTransitionMain();
    fragColor.a = 1.0;
}
"""
    return rewritten


def run():
    root = Path(__file__).resolve().parents[1]
    assets = root / "app/src/main/assets/gl_transitions"
    manifest = json.loads((assets / "manifest.json").read_text())["transitions"]
    assert len(manifest) >= 254, f"expected 254+ transitions, found {len(manifest)}"

    display = egl.eglGetDisplay(egl.EGL_DEFAULT_DISPLAY)
    major, minor = egl.EGLint(), egl.EGLint()
    assert egl.eglInitialize(display, major, minor), "EGL initialization failed"
    attrs = (egl.EGLint * 15)(egl.EGL_SURFACE_TYPE, egl.EGL_PBUFFER_BIT,
        egl.EGL_RENDERABLE_TYPE, egl.EGL_OPENGL_ES3_BIT, egl.EGL_RED_SIZE, 8,
        egl.EGL_GREEN_SIZE, 8, egl.EGL_BLUE_SIZE, 8, egl.EGL_ALPHA_SIZE, 8,
        egl.EGL_NONE, 0, 0)
    configs, count = (egl.EGLConfig * 1)(), egl.EGLint()
    assert egl.eglChooseConfig(display, attrs, configs, 1, count) and count.value
    surface_attrs = (egl.EGLint * 5)(egl.EGL_WIDTH, SIZE, egl.EGL_HEIGHT, SIZE, egl.EGL_NONE)
    surface = egl.eglCreatePbufferSurface(display, configs[0], surface_attrs)
    context_attrs = (egl.EGLint * 3)(egl.EGL_CONTEXT_CLIENT_VERSION, 3, egl.EGL_NONE)
    egl.eglBindAPI(egl.EGL_OPENGL_ES_API)
    context = egl.eglCreateContext(display, configs[0], egl.EGL_NO_CONTEXT, context_attrs)
    assert egl.eglMakeCurrent(display, surface, surface, context)
    try:
        red = np.full((SIZE, SIZE, 4), (255, 0, 0, 255), np.uint8)
        blue = np.full((SIZE, SIZE, 4), (0, 0, 255, 255), np.uint8)
        y, x = np.indices((SIZE, SIZE))
        noise = np.stack([(x * 255 // (SIZE - 1)), (y * 255 // (SIZE - 1)),
                          ((x // 8 + y // 8) % 2) * 160 + 40,
                          np.full_like(x, 255)], axis=-1).astype(np.uint8)
        tex_from = make_texture(red)
        tex_to = make_texture(blue)
        tex_aux = make_texture(noise)
        target = make_texture(np.zeros((SIZE, SIZE, 4), np.uint8))
        fbo = gl.glGenFramebuffers(1)
        gl.glBindFramebuffer(gl.GL_FRAMEBUFFER, fbo)
        gl.glFramebufferTexture2D(gl.GL_FRAMEBUFFER, gl.GL_COLOR_ATTACHMENT0,
                                  gl.GL_TEXTURE_2D, target, 0)
        assert gl.glCheckFramebufferStatus(gl.GL_FRAMEBUFFER) == gl.GL_FRAMEBUFFER_COMPLETE
        gl.glViewport(0, 0, SIZE, SIZE)
        positions = np.array([[-1, -1, 0, 1], [1, -1, 0, 1],
                              [-1, 1, 0, 1], [1, 1, 0, 1]], dtype=np.float32)
        buffer = gl.glGenBuffers(1)
        gl.glBindBuffer(gl.GL_ARRAY_BUFFER, buffer)
        gl.glBufferData(gl.GL_ARRAY_BUFFER, positions.nbytes, positions, gl.GL_STATIC_DRAW)
        vertex = compile_shader(gl.GL_VERTEX_SHADER, VERTEX)

        failures, warnings, passed = [], [], 0
        for entry in manifest:
            tid = entry["id"]
            try:
                source = (assets / f"{tid}.glsl").read_text()
                fragment = compile_shader(gl.GL_FRAGMENT_SHADER, source)
                program = gl.glCreateProgram()
                gl.glAttachShader(program, vertex)
                gl.glAttachShader(program, fragment)
                gl.glLinkProgram(program)
                gl.glDeleteShader(fragment)
                if not gl.glGetProgramiv(program, gl.GL_LINK_STATUS):
                    raise RuntimeError(f"link failed: {gl.glGetProgramInfoLog(program)!r}")
                gl.glUseProgram(program)
                attribute = gl.glGetAttribLocation(program, "aFramePosition")
                if attribute >= 0:
                    gl.glVertexAttribPointer(attribute, 4, gl.GL_FLOAT, False, 0, ctypes.c_void_p(0))
                    gl.glEnableVertexAttribArray(attribute)
                for unit, tex, name in ((0, tex_from, "uFrom"), (1, tex_to, "uTo")):
                    gl.glActiveTexture(gl.GL_TEXTURE0 + unit)
                    gl.glBindTexture(gl.GL_TEXTURE_2D, tex)
                    loc = gl.glGetUniformLocation(program, name)
                    if loc >= 0:
                        gl.glUniform1i(loc, unit)
                # Auxiliary samplers (uDisplacementMap / uLuma) share unit 2.
                gl.glActiveTexture(gl.GL_TEXTURE0 + 2)
                gl.glBindTexture(gl.GL_TEXTURE_2D, tex_aux)
                loc = gl.glGetUniformLocation(program, "uRatio")
                if loc >= 0:
                    gl.glUniform1f(loc, 1.0)
                unit = 2
                for param in entry.get("params", []):
                    unit = set_param(program, param, unit)
                stats = {}
                for progress in (0.0, 0.5, 1.0):
                    loc = gl.glGetUniformLocation(program, "uProgress")
                    if loc >= 0:
                        gl.glUniform1f(loc, progress)
                    gl.glDrawArrays(gl.GL_TRIANGLE_STRIP, 0, 4)
                    gl.glFinish()
                    output = np.empty((SIZE, SIZE, 4), np.uint8)
                    gl.glReadPixels(0, 0, SIZE, SIZE, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, output)
                    assert gl.glGetError() == gl.GL_NO_ERROR
                    f = output.astype(np.float32) / 255.0
                    stats[progress] = (
                        float((0.2126 * f[..., 0] + 0.7152 * f[..., 1] + 0.0722 * f[..., 2]).mean()),
                        float(f[..., 3].mean()),
                    )
                for progress in (0.0, 1.0):
                    lum, alpha = stats[progress]
                    if lum <= 0.05:
                        failures.append(f"{tid}: black frame at p={progress} (lum={lum:.4f})")
                    if alpha <= 0.9:
                        failures.append(f"{tid}: non-opaque at p={progress} (alpha={alpha:.4f})")
                if stats[0.5][0] <= 0.02:
                    warnings.append(f"{tid}: dark midpoint lum={stats[0.5][0]:.4f}")
                if attribute >= 0:
                    gl.glDisableVertexAttribArray(attribute)
                gl.glDeleteProgram(program)
                passed += 1
            except Exception as e:  # collect every broken shader, not just the first
                failures.append(f"{tid}: {e}")
        # --- Packed A/B pass: the exact path preview/export render ---
        def packed_texture(left, right):
            pixels = np.empty((SIZE, SIZE * 2, 4), np.uint8)
            pixels[:, :SIZE] = left
            pixels[:, SIZE:] = right
            tex = gl.glGenTextures(1)
            gl.glBindTexture(gl.GL_TEXTURE_2D, tex)
            for param in (gl.GL_TEXTURE_MIN_FILTER, gl.GL_TEXTURE_MAG_FILTER):
                gl.glTexParameteri(gl.GL_TEXTURE_2D, param, gl.GL_LINEAR)
            for param in (gl.GL_TEXTURE_WRAP_S, gl.GL_TEXTURE_WRAP_T):
                gl.glTexParameteri(gl.GL_TEXTURE_2D, param, gl.GL_CLAMP_TO_EDGE)
            gl.glTexImage2D(gl.GL_TEXTURE_2D, 0, gl.GL_RGBA, SIZE * 2, SIZE, 0,
                            gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, pixels)
            return tex

        transparent = (0, 0, 0, 0)
        tex_packed = packed_texture((255, 0, 0, 255), (0, 0, 255, 255))
        tex_packed_no_a = packed_texture(transparent, (0, 0, 255, 255))
        tex_packed_no_b = packed_texture((255, 0, 0, 255), transparent)
        packed_passed = 0
        for entry in manifest:
            tid = entry["id"]
            try:
                source = (assets / f"{tid}.glsl").read_text()
                rewritten = rewrite_packed(source)
                if rewritten is None:
                    raise RuntimeError("packed rewrite returned None")
                fragment = compile_shader(gl.GL_FRAGMENT_SHADER, rewritten)
                program = gl.glCreateProgram()
                gl.glAttachShader(program, vertex)
                gl.glAttachShader(program, fragment)
                gl.glLinkProgram(program)
                gl.glDeleteShader(fragment)
                if not gl.glGetProgramiv(program, gl.GL_LINK_STATUS):
                    raise RuntimeError(f"packed link failed: {gl.glGetProgramInfoLog(program)!r}")
                gl.glUseProgram(program)
                attribute = gl.glGetAttribLocation(program, "aFramePosition")
                if attribute >= 0:
                    gl.glVertexAttribPointer(attribute, 4, gl.GL_FLOAT, False, 0, ctypes.c_void_p(0))
                    gl.glEnableVertexAttribArray(attribute)
                loc = gl.glGetUniformLocation(program, "uRatio")
                if loc >= 0:
                    gl.glUniform1f(loc, 1.0)
                gl.glActiveTexture(gl.GL_TEXTURE0 + 2)
                gl.glBindTexture(gl.GL_TEXTURE_2D, tex_aux)
                unit = 2
                for param in entry.get("params", []):
                    unit = set_param(program, param, unit)

                def render_packed(tex, progress):
                    gl.glActiveTexture(gl.GL_TEXTURE0)
                    gl.glBindTexture(gl.GL_TEXTURE_2D, tex)
                    loc = gl.glGetUniformLocation(program, "uPacked")
                    if loc >= 0:
                        gl.glUniform1i(loc, 0)
                    loc = gl.glGetUniformLocation(program, "uProgress")
                    if loc >= 0:
                        gl.glUniform1f(loc, progress)
                    gl.glDrawArrays(gl.GL_TRIANGLE_STRIP, 0, 4)
                    gl.glFinish()
                    output = np.empty((SIZE, SIZE, 4), np.uint8)
                    gl.glReadPixels(0, 0, SIZE, SIZE, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, output)
                    assert gl.glGetError() == gl.GL_NO_ERROR
                    f = output.astype(np.float32) / 255.0
                    return (float((0.2126 * f[..., 0] + 0.7152 * f[..., 1] + 0.0722 * f[..., 2]).mean()),
                            float(f[..., 3].mean()), output)

                for progress in (0.0, 1.0):
                    lum, alpha, _ = render_packed(tex_packed, progress)
                    if lum <= 0.05:
                        failures.append(f"{tid}: packed black frame at p={progress} (lum={lum:.4f})")
                    if alpha <= 0.9:
                        failures.append(f"{tid}: packed non-opaque at p={progress} (alpha={alpha:.4f})")
                # One clip frame missing: freeze on the other, never black.
                for tex, side in ((tex_packed_no_a, "A"), (tex_packed_no_b, "B")):
                    lum, alpha, out = render_packed(tex, 0.5)
                    if lum <= 0.05 or alpha <= 0.9:
                        nonzero = int(np.any(out[..., :3] > 0, axis=-1).sum())
                        c0 = out[0, 0].tolist()
                        cm = out[SIZE // 2, SIZE // 2].tolist()
                        c1 = out[SIZE - 1, SIZE - 1].tolist()
                        failures.append(
                            f"{tid}: packed missing-{side} freeze failed "
                            f"(lum={lum:.4f}, alpha={alpha:.4f}, lit_px={nonzero}/{SIZE * SIZE}, "
                            f"px00={c0}, pxmid={cm}, pxend={c1})")
                if attribute >= 0:
                    gl.glDisableVertexAttribArray(attribute)
                gl.glDeleteProgram(program)
                packed_passed += 1
            except Exception as e:
                failures.append(f"{tid}: packed {e}")
        result = {"backend": "host Mesa EGL / GLES3 (not Android)",
                  "packed_rendered": packed_passed,
                  "transitions": len(manifest), "rendered": passed,
                  "warnings": warnings, "failures": failures}
        print(json.dumps(result, indent=2))
        assert not failures, f"{len(failures)} transition shader failures"
        return result
    finally:
        egl.eglMakeCurrent(display, egl.EGL_NO_SURFACE, egl.EGL_NO_SURFACE, egl.EGL_NO_CONTEXT)
        egl.eglDestroyContext(display, context)
        egl.eglDestroySurface(display, surface)
        egl.eglTerminate(display)


if __name__ == "__main__":
    run()
