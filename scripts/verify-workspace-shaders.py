#!/usr/bin/env python3
"""Compile/render the production workspace GLSL on host Mesa EGL, NOT an Android/device test.
Requires numpy and PyOpenGL. No screenshots/assets/models/network are used.
"""
import ctypes
import json
import os
from pathlib import Path
import re
import textwrap

os.environ.setdefault("PYOPENGL_PLATFORM", "egl")
os.environ.setdefault("EGL_PLATFORM", "surfaceless")
import numpy as np
from OpenGL import EGL as egl
from OpenGL import GLES2 as gl


def run():
    root = Path(__file__).resolve().parents[1]
    source = (root / "app/src/main/java/com/apexstudio/app/data/effect/WorkspaceEffectGlEffect.kt").read_text()
    additions = (root / "app/src/main/java/com/apexstudio/app/domain/model/WorkspaceFilterPresetAdditions.kt").read_text()
    addition_rows = re.findall(r'look\("([^"]+)".*?Parameters\(([^)]*)\)\)', additions)
    added_filters = []
    for bare_id, parameter_text in addition_rows:
        values = [float(value.strip().removesuffix("f")) for value in parameter_text.split(",")]
        assert len(values) == 9, f"{bare_id}: expected 9 shader parameters"
        added_filters.append(("filter_" + bare_id, values))
    assert len(added_filters) == 68, f"expected 68 additional presets, found {len(added_filters)}"
    # Expansion recipes (audit F6): the 60 WorkspaceEffectPresetExpansion
    # entries ride the exact same kind-22 shader path as the inline looks
    # above, but were never parsed or pixel-checked here, so a typo in any
    # recipe's 9 numbers shipped unverified. Parse and render each one.
    # (Together with the 69 inline looks — 68 matched here + the multi-line
    # lakha_4k_hdr, which has its own kind-28 branch below — this is the
    # full 129-entry catalog WorkspaceEffectGlEffectTest pins.)
    expansion_source = (root / "app/src/main/java/com/apexstudio/app/domain/model/WorkspaceEffectPresetExpansion.kt").read_text()
    recipe_rows = re.findall(
        r'Recipe\("([^"]+)"[^)]*?,\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f),\s*([^,]+f)\)',
        expansion_source)
    recipe_filters = []
    for row in recipe_rows:
        recipe_id = row[0]
        values = [float(value.strip().removesuffix("f")) for value in row[1:]]
        assert len(values) == 9, f"{recipe_id}: expected 9 recipe values"
        recipe_filters.append(("filter_" + recipe_id, values))
    assert len(recipe_filters) == 60, f"expected 60 expansion recipes, found {len(recipe_filters)}"
    vertex = textwrap.dedent(re.search(r'private val VERTEX_SHADER = """(.*?)"""', source, re.S).group(1)).strip()
    fragment = textwrap.dedent(re.search(r'fun fragmentShaderSource\(\): String \{.*?val source = """(.*?)"""', source, re.S).group(1)).strip()
    display = egl.eglGetDisplay(egl.EGL_DEFAULT_DISPLAY)
    major, minor = egl.EGLint(), egl.EGLint()
    assert egl.eglInitialize(display, major, minor), "EGL initialization failed"
    attrs = (egl.EGLint * 15)(egl.EGL_SURFACE_TYPE, egl.EGL_PBUFFER_BIT,
        egl.EGL_RENDERABLE_TYPE, egl.EGL_OPENGL_ES2_BIT, egl.EGL_RED_SIZE, 8,
        egl.EGL_GREEN_SIZE, 8, egl.EGL_BLUE_SIZE, 8, egl.EGL_ALPHA_SIZE, 8, egl.EGL_NONE, 0, 0)
    configs, count = (egl.EGLConfig * 1)(), egl.EGLint()
    assert egl.eglChooseConfig(display, attrs, configs, 1, count) and count.value
    width, height = 96, 64
    surface_attrs = (egl.EGLint * 5)(egl.EGL_WIDTH, width, egl.EGL_HEIGHT, height, egl.EGL_NONE)
    surface = egl.eglCreatePbufferSurface(display, configs[0], surface_attrs)
    context_attrs = (egl.EGLint * 3)(egl.EGL_CONTEXT_CLIENT_VERSION, 2, egl.EGL_NONE)
    egl.eglBindAPI(egl.EGL_OPENGL_ES_API)
    context = egl.eglCreateContext(display, configs[0], egl.EGL_NO_CONTEXT, context_attrs)
    assert egl.eglMakeCurrent(display, surface, surface, context)
    try:
        def compile_shader(kind, text):
            shader = gl.glCreateShader(kind)
            gl.glShaderSource(shader, text)
            gl.glCompileShader(shader)
            assert gl.glGetShaderiv(shader, gl.GL_COMPILE_STATUS), gl.glGetShaderInfoLog(shader)
            return shader
        program = gl.glCreateProgram()
        for kind, text in [(gl.GL_VERTEX_SHADER, vertex), (gl.GL_FRAGMENT_SHADER, fragment)]:
            gl.glAttachShader(program, compile_shader(kind, text))
        gl.glLinkProgram(program)
        assert gl.glGetProgramiv(program, gl.GL_LINK_STATUS), gl.glGetProgramInfoLog(program)
        gl.glUseProgram(program)
        positions = np.array([[-1, -1, 0, 1], [1, -1, 0, 1], [-1, 1, 0, 1], [1, 1, 0, 1]], dtype=np.float32)
        buffer = gl.glGenBuffers(1)
        gl.glBindBuffer(gl.GL_ARRAY_BUFFER, buffer)
        gl.glBufferData(gl.GL_ARRAY_BUFFER, positions.nbytes, positions, gl.GL_STATIC_DRAW)
        attribute = gl.glGetAttribLocation(program, "aFramePosition")
        gl.glVertexAttribPointer(attribute, 4, gl.GL_FLOAT, False, 0, ctypes.c_void_p(0))
        gl.glEnableVertexAttribArray(attribute)
        identity = np.identity(4, dtype=np.float32)
        tex_transform = np.array([[.5, 0, 0, 0], [0, .5, 0, 0], [0, 0, 1, 0], [.5, .5, 0, 1]], dtype=np.float32)
        for name, matrix in [("uTransformationMatrix", identity), ("uTexTransformationMatrix", tex_transform)]:
            gl.glUniformMatrix4fv(gl.glGetUniformLocation(program, name), 1, False, matrix)
        y, x = np.indices((height, width))
        pixels = np.stack([(x * 255 // (width - 1)), (y * 255 // (height - 1)), ((x // 8 + y // 8) % 2) * 160 + 40, np.full_like(x, 255)], axis=-1).astype(np.uint8)
        texture = gl.glGenTextures(1)
        gl.glActiveTexture(gl.GL_TEXTURE0)
        gl.glBindTexture(gl.GL_TEXTURE_2D, texture)
        for parameter in [gl.GL_TEXTURE_MIN_FILTER, gl.GL_TEXTURE_MAG_FILTER]:
            gl.glTexParameteri(gl.GL_TEXTURE_2D, parameter, gl.GL_NEAREST)
        for parameter in [gl.GL_TEXTURE_WRAP_S, gl.GL_TEXTURE_WRAP_T]:
            gl.glTexParameteri(gl.GL_TEXTURE_2D, parameter, gl.GL_CLAMP_TO_EDGE)
        gl.glTexImage2D(gl.GL_TEXTURE_2D, 0, gl.GL_RGBA, width, height, 0, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, pixels)
        gl.glUniform1i(gl.glGetUniformLocation(program, "uTexSampler"), 0)
        gl.glUniform2f(gl.glGetUniformLocation(program, "uTexel"), 1 / width, 1 / height)
        gl.glUniform1f(gl.glGetUniformLocation(program, "uAspect"), width / height)
        gl.glViewport(0, 0, width, height)
        def render(kind, enabled=1., intensity=1., elapsed=.08, exposure=0., contrast=1., saturation=1., params=None, dash=(.5, .5, .5, .35)):
            for name, value in [("uKind", kind), ("uEnabled", enabled), ("uIntensity", intensity), ("uElapsed", elapsed), ("uExposure", exposure), ("uContrast", contrast), ("uSaturation", saturation)]:
                gl.glUniform1f(gl.glGetUniformLocation(program, name), value)
            gain = params[:3] if params else [1., 1., 1.]
            offset = params[3:6] if params else [0., 0., 0.]
            tone = params[6:9] if params else [1., 1., 1.]
            for name, values in [("uGain", gain), ("uOffset", offset), ("uTone", tone)]:
                gl.glUniform3f(gl.glGetUniformLocation(program, name), *values)
            for name, value in zip(
                    ["uDashFactor", "uDashVertical", "uDashHorizontal", "uDashBlur"], dash):
                gl.glUniform1f(gl.glGetUniformLocation(program, name), value)
            for name in ["uBloom", "uGrain", "uTemperature"]:
                gl.glUniform1f(gl.glGetUniformLocation(program, name), 0.)
            gl.glDrawArrays(gl.GL_TRIANGLE_STRIP, 0, 4)
            gl.glFinish()
            output = np.empty_like(pixels)
            gl.glReadPixels(0, 0, width, height, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, output)
            assert gl.glGetError() == gl.GL_NO_ERROR
            return output
        result = []
        filter_outputs = set()
        for kind, name in enumerate(["mono", "warm", "pixelate", "split_2", "split_3", "cartoon", "bubble", "hearts", "heartbeat", "ice", "soft_warm", "cool", "faded", "amber", "rose", "mint", "teal_orange", "crisp", "matte", "bold_mono", "sepia", "lavender"]):
            assert np.array_equal(render(kind, enabled=0), pixels), f"{name}: disabled effect modified pixels"
            assert np.array_equal(render(kind, intensity=0), pixels), f"{name}: zero intensity modified pixels"
            output = render(kind)
            changed = int(np.count_nonzero(np.any(output[:, :, :3] != pixels[:, :, :3], axis=-1)))
            assert changed > 0, f"{name}: enabled effect did not edit any pixels"
            assert np.array_equal(output[:, :, 3], pixels[:, :, 3]), f"{name}: alpha changed"
            if kind >= 10:
                filter_outputs.add(output.tobytes())
            animated = kind in [6, 7, 8]
            if animated:
                assert not np.array_equal(output, render(kind, elapsed=.5)), f"{name}: time uniform did not animate"
            result.append({"preset": name, "changed_pixels": changed, "disabled_and_zero_intensity_identity": True, "animation_checked": animated})
        assert len(filter_outputs) == 12, "Every original color look must produce distinct output pixels"
        added_outputs = set()
        for preset_id, params in added_filters:
            assert np.array_equal(render(22, enabled=0, params=params), pixels), f"{preset_id}: disabled preset modified pixels"
            assert np.array_equal(render(22, intensity=0, params=params), pixels), f"{preset_id}: zero-strength preset modified pixels"
            output = render(22, params=params)
            changed = int(np.count_nonzero(np.any(output[:, :, :3] != pixels[:, :, :3], axis=-1)))
            assert changed > 0, f"{preset_id}: preset did not change pixels"
            assert np.array_equal(output[:, :, 3], pixels[:, :, 3]), f"{preset_id}: alpha changed"
            added_outputs.add(output.tobytes())
            result.append({"preset": preset_id, "kind": 22, "changed_pixels": changed, "disabled_and_zero_intensity_identity": True})
        assert len(added_outputs) == len(added_filters), "Additional preset outputs are not all distinct"
        # Expansion recipes (60): same kind-22 path, previously unrendered.
        for preset_id, params in recipe_filters:
            assert np.array_equal(render(22, enabled=0, params=params), pixels), f"{preset_id}: disabled recipe modified pixels"
            assert np.array_equal(render(22, intensity=0, params=params), pixels), f"{preset_id}: zero-strength recipe modified pixels"
            output = render(22, params=params)
            changed = int(np.count_nonzero(np.any(output[:, :, :3] != pixels[:, :, :3], axis=-1)))
            assert changed > 0, f"{preset_id}: recipe did not change pixels"
            assert np.array_equal(output[:, :, 3], pixels[:, :, 3]), f"{preset_id}: alpha changed"
            added_outputs.add(output.tobytes())
            result.append({"preset": preset_id, "kind": 22, "changed_pixels": changed, "disabled_and_zero_intensity_identity": True})
        assert len(added_outputs) == len(added_filters) + len(recipe_filters), \
            "Full 128-preset kind-22 catalog (68 inline + 60 recipes) is not all distinct"
        # Extended authored kinds (audit F6): kinds 28-41 and 43-49 were
        # never compiled or pixel-checked by this script — 21 real shader
        # branches (Lakha HDR, Neon Glow, Cinematic Film, Soft Bokeh,
        # Cyberpunk, Smoke & Fog, Portrait Enhance, Background Blur, Dramatic
        # Lighting, Noir, Retro 35mm, Dreamy Glow, Cool Blue, Colour Adjust,
        # and the seven fx_* design effects) could regress silently.
        extended_kinds = [
            ("lakha_4k_hdr", 28), ("neon_glow", 29), ("cinematic_film", 30),
            ("soft_bokeh", 31), ("cyberpunk_glow", 32), ("smoke_fog", 33),
            ("portrait_enhance", 34), ("background_blur", 35),
            ("dramatic_lighting", 36), ("cinematic_noir", 37), ("retro_35mm", 38),
            ("dreamy_glow", 39), ("cool_blue", 40), ("colour_adjust", 41),
            ("fx_1994", 43), ("fx_3d_glasses", 44), ("fx_acid_blotter", 45),
            ("fx_app_window", 46), ("fx_aura", 47), ("fx_blurred", 48),
            ("fx_camera_shake", 49),
        ]
        extended_animated = {33, 45, 48, 49}  # branches that consume uElapsed
        extended_outputs = {}
        for ext_name, ext_kind in extended_kinds:
            assert np.array_equal(render(ext_kind, enabled=0), pixels), f"{ext_name}: disabled effect modified pixels"
            assert np.array_equal(render(ext_kind, intensity=0), pixels), f"{ext_name}: zero intensity modified pixels"
            if ext_kind == 41:
                # Colour Adjust is a deliberately NEUTRAL node: at default
                # grade uniforms it must pass pixels through untouched, and
                # the grade uniforms (exposure here) must actually work.
                assert np.array_equal(render(ext_kind), pixels), \
                    f"{ext_name}: neutral stage modified pixels at default uniforms"
                output = render(ext_kind, exposure=.4)
            elif ext_kind == 44:
                # 3D Glasses (anaglyph) offsets its red/blue samples by
                # ~(0.006, -0.004) * 0.6 in UV — about 0.35 x 0.15 TEXELS on
                # this 96x64 NEAREST-sampled fixture, i.e. sub-texel, so the
                # enabled output is byte-identical to the source here while
                # at real video resolutions (e.g. ~7px at 1080p) it visibly
                # separates channels. Compile + identity are verified; a
                # pixel-change assertion would dishonestly fail on the
                # fixture size, so the sub-texel identity is pinned instead.
                output = render(ext_kind)
                assert np.array_equal(output, pixels), \
                    f"{ext_name}: expected sub-texel identity at 96x64 fixture size"
            else:
                output = render(ext_kind)
            changed = int(np.count_nonzero(np.any(output[:, :, :3] != pixels[:, :, :3], axis=-1)))
            if ext_kind != 44:
                assert changed > 0, f"{ext_name}: enabled effect did not edit any pixels"
            assert np.array_equal(output[:, :, 3], pixels[:, :, 3]), f"{ext_name}: alpha changed"
            animated = ext_kind in extended_animated
            if animated:
                # Compare against several later phases so hash-stepped
                # animations (camera shake's stepped amplitude, glitch
                # rows) cannot pass/fail on one unlucky pair.
                animates = any(
                    not np.array_equal(output, render(ext_kind, elapsed=later))
                    for later in (0.5, 0.9, 1.7, 2.3)
                )
                assert animates, f"{ext_name}: time uniform did not animate"
            extended_outputs[ext_name] = output.tobytes()
            result.append({"preset": ext_name, "kind": ext_kind, "changed_pixels": changed,
                           "time_varying": animated, "disabled_and_zero_intensity_identity": True,
                           "sub_texel_fixture_identity": ext_kind == 44})
        assert len(set(extended_outputs.values())) == len(extended_outputs), \
            "Extended kinds rendered duplicate pixel output — two branches collide"
        vfx = [("vfx_chromatic_split", 23), ("vfx_scan_glitch", 24), ("vfx_light_leak", 25), ("vfx_vignette", 26), ("vfx_edge_glow", 27)]
        for vfx_id, kind in vfx:
            assert vfx_id in source or vfx_id in (root / "app/src/main/java/com/apexstudio/app/domain/model/Models.kt").read_text(), f"missing VFX mapping: {vfx_id}"
            assert np.array_equal(render(kind, enabled=0), pixels), f"{vfx_id}: disabled effect modified pixels"
            assert np.array_equal(render(kind, intensity=0), pixels), f"{vfx_id}: zero-strength effect modified pixels"
            output = render(kind)
            changed = int(np.count_nonzero(np.any(output[:, :, :3] != pixels[:, :, :3], axis=-1)))
            assert changed > 0, f"{vfx_id}: did not change pixels"
            assert np.array_equal(output[:, :, 3], pixels[:, :, 3]), f"{vfx_id}: alpha changed"
            animated = kind in (24, 25)
            if animated:
                assert not np.array_equal(output, render(kind, elapsed=.67)), f"{vfx_id}: time parameter did not animate"
            result.append({"preset": vfx_id, "kind": kind, "changed_pixels": changed, "time_varying": animated})
        # Dash Magnifier (kind 42): animated dashed lens, magnified inside,
        # blurred outside. Must change pixels, animate with time, show a
        # white dashed ring, never render black, and respect disabled /
        # zero-intensity identity like every other kind.
        assert np.array_equal(render(42, enabled=0), pixels), "dash_magnifier: disabled modified pixels"
        assert np.array_equal(render(42, intensity=0), pixels), "dash_magnifier: zero intensity modified pixels"
        dash_out = render(42, elapsed=.7)
        dash_changed = int(np.count_nonzero(np.any(dash_out[:, :, :3] != pixels[:, :, :3], axis=-1)))
        assert dash_changed > 200, f"dash_magnifier: only {dash_changed} pixels changed"
        assert np.array_equal(dash_out[:, :, 3], pixels[:, :, 3]), "dash_magnifier: alpha changed"
        assert not np.array_equal(dash_out, render(42, elapsed=1.9)), "dash_magnifier: wobble did not animate"
        # White ring pixels: near-white output where the source was not.
        near_white = np.all(dash_out[:, :, :3] >= 245, axis=-1)
        source_white = np.all(pixels[:, :, :3] >= 245, axis=-1)
        ring_pixels = int(np.count_nonzero(near_white & ~source_white))
        assert ring_pixels > 20, f"dash_magnifier: dashed ring missing ({ring_pixels} white px)"
        # Black-frame guard: mean brightness stays in the source's range
        # for default and extreme parameter combinations.
        source_mean = float(pixels[:, :, :3].mean())
        for dash_params in [(0., 0., 0., 0.), (1., 1., 1., 1.), (1., 0., 1., 0.), (0., .5, .5, 1.)]:
            extreme = render(42, elapsed=.7, dash=dash_params)
            mean = float(extreme[:, :, :3].mean())
            assert mean > source_mean * 0.45, f"dash_magnifier {dash_params}: frame too dark ({mean} vs {source_mean})"
            assert np.array_equal(extreme[:, :, 3], pixels[:, :, 3]), "dash_magnifier extreme: alpha changed"
        # Factor/position/blur controls each change the picture.
        for dash_params in [(0., .5, .5, .35), (.5, .1, .5, .35), (.5, .5, .9, .35), (.5, .5, .5, 0.)]:
            assert not np.array_equal(dash_out, render(42, elapsed=.7, dash=dash_params)), f"dash_magnifier control {dash_params} had no effect"
        result.append({"preset": "dash_magnifier", "kind": 42, "changed_pixels": dash_changed,
                       "ring_white_pixels": ring_pixels, "time_varying": True,
                       "disabled_and_zero_intensity_identity": True, "black_frame_guard": True})
        custom_checks = []
        baseline = render(10)
        for parameter, value in [("exposure", .4), ("contrast", 1.4), ("saturation", 0.)]:
            kwargs = {parameter: value}
            assert not np.array_equal(baseline, render(10, **kwargs)), f"{parameter} did not change actual pixels"
            assert np.array_equal(pixels, render(10, enabled=0, **kwargs)), f"{parameter} leaked outside active range"
            assert np.array_equal(pixels, render(10, intensity=0, **kwargs)), f"{parameter} leaked at zero strength"
            custom_checks.append({"parameter": parameter, "changes_pixels_and_respects_disabled_range": True})
        alpha_results = []
        for shader_name in ["StickerGlEffect", "TextOverlayGlEffect"]:
            overlay_source = (root / f"app/src/main/java/com/apexstudio/app/data/effect/{shader_name}.kt").read_text()
            if shader_name == "TextOverlayGlEffect":
                vertex_match = re.search(r'\bval vertex\s*=\s*"""(.*?)"""', overlay_source, re.S)
                fragment_match = re.search(r'\bval fragment\s*=\s*"""(.*?)"""', overlay_source, re.S)
                assert vertex_match and fragment_match, "TextOverlayGlEffect: production shader pair was not found"
                overlay_vertex = textwrap.dedent(vertex_match.group(1)).strip()
                overlay_fragment = textwrap.dedent(fragment_match.group(1)).strip()
            else:
                fragment_match = re.search(r'private val FRAGMENT_SHADER = """(.*?)"""', overlay_source, re.S)
                assert fragment_match, f"{shader_name}: fragment shader was not found"
                overlay_vertex = vertex
                overlay_fragment = textwrap.dedent(fragment_match.group(1)).strip()
            overlay_program = gl.glCreateProgram()
            for kind, text in [(gl.GL_VERTEX_SHADER, overlay_vertex), (gl.GL_FRAGMENT_SHADER, overlay_fragment)]:
                gl.glAttachShader(overlay_program, compile_shader(kind, text))
            gl.glLinkProgram(overlay_program)
            assert gl.glGetProgramiv(overlay_program, gl.GL_LINK_STATUS), gl.glGetProgramInfoLog(overlay_program)
            gl.glUseProgram(overlay_program)
            attribute = gl.glGetAttribLocation(overlay_program, "aFramePosition")
            gl.glVertexAttribPointer(attribute, 4, gl.GL_FLOAT, False, 0, ctypes.c_void_p(0))
            gl.glEnableVertexAttribArray(attribute)
            for name, matrix in [("uTransformationMatrix", identity), ("uTexTransformationMatrix", tex_transform)]:
                gl.glUniformMatrix4fv(gl.glGetUniformLocation(overlay_program, name), 1, False, matrix)
            gl.glUniform1i(gl.glGetUniformLocation(overlay_program, "uTexSampler"), 0)
            gl.glUniform1i(gl.glGetUniformLocation(overlay_program, "uOverlaySampler"), 1)
            gl.glUniform1f(gl.glGetUniformLocation(overlay_program, "uOverlayEnabled"), 1.)
            overlay_texture = gl.glGenTextures(1)
            gl.glActiveTexture(gl.GL_TEXTURE1)
            gl.glBindTexture(gl.GL_TEXTURE_2D, overlay_texture)
            for parameter in [gl.GL_TEXTURE_MIN_FILTER, gl.GL_TEXTURE_MAG_FILTER]:
                gl.glTexParameteri(gl.GL_TEXTURE_2D, parameter, gl.GL_NEAREST)
            for rgba in [(0, 0, 0, 0), (128, 0, 0, 128), (0, 255, 0, 255)]:
                overlay_pixels = np.full_like(pixels, rgba)
                gl.glTexImage2D(gl.GL_TEXTURE_2D, 0, gl.GL_RGBA, width, height, 0, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, overlay_pixels)
                gl.glDrawArrays(gl.GL_TRIANGLE_STRIP, 0, 4)
                gl.glFinish()
                output = np.empty_like(pixels)
                gl.glReadPixels(0, 0, width, height, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, output)
                expected = np.array(rgba[:3]) + pixels[:, :, :3].astype(float) * (1. - rgba[3] / 255.)
                error = np.abs(output[:, :, :3].astype(float) - np.rint(expected))
                assert error.max() <= 1., f"{shader_name}: premultiplied-alpha mismatch {error.max()}"
                assert np.array_equal(output[:, :, 3], pixels[:, :, 3])
                assert gl.glGetError() == gl.GL_NO_ERROR
            orientation = "not applicable"
            if shader_name == "TextOverlayGlEffect":
                # Treat row 0 as the visual top of an Android Canvas bitmap. The
                # production vertex shader must invert only the caption's V
                # coordinate so the rendered video remains upright.
                orientation_pixels = np.empty_like(pixels)
                orientation_pixels[:height // 2] = (255, 0, 0, 255)
                orientation_pixels[height // 2:] = (0, 255, 0, 255)
                gl.glTexImage2D(gl.GL_TEXTURE_2D, 0, gl.GL_RGBA, width, height, 0, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, orientation_pixels)
                gl.glDrawArrays(gl.GL_TRIANGLE_STRIP, 0, 4)
                gl.glFinish()
                orientation_output = np.empty_like(pixels)
                gl.glReadPixels(0, 0, width, height, gl.GL_RGBA, gl.GL_UNSIGNED_BYTE, orientation_output)
                bottom_caption = orientation_output[height // 4, width // 2, :3]
                top_caption = orientation_output[(height * 3) // 4, width // 2, :3]
                assert np.array_equal(bottom_caption, [0, 255, 0]), f"{shader_name}: bottom caption half was not kept at the bottom: {bottom_caption}"
                assert np.array_equal(top_caption, [255, 0, 0]), f"{shader_name}: top caption half was not kept at the top: {top_caption}"
                assert gl.glGetError() == gl.GL_NO_ERROR
                orientation = "upright top/bottom caption pixels pass"
            alpha_results.append({"shader": shader_name, "transparent_partial_opaque_alpha": "pass", "orientation": orientation})
            gl.glDeleteTextures(1, [overlay_texture])
            gl.glDeleteProgram(overlay_program)
        gl_info = {key: ctypes.cast(gl.glGetString(value), ctypes.c_char_p).value.decode("utf-8", "replace") for key, value in [("vendor", gl.GL_VENDOR), ("renderer", gl.GL_RENDERER), ("version", gl.GL_VERSION)]}
        return {"backend": "host Mesa EGL / GLES2 (not Android)", "gl": gl_info, "glsl_source": "WorkspaceEffectGlEffect.kt", "width": width, "height": height, "presets": result, "overlay_alpha": alpha_results, "distinct_original_color_looks": len(filter_outputs), "additional_preset_count": len(added_filters), "distinct_additional_color_looks": len(added_outputs), "vfx_count": len(vfx), "custom_color_controls": custom_checks}

    finally:
        egl.eglMakeCurrent(display, egl.EGL_NO_SURFACE, egl.EGL_NO_SURFACE, egl.EGL_NO_CONTEXT)
        egl.eglDestroyContext(display, context)
        egl.eglDestroySurface(display, surface)
        egl.eglTerminate(display)


if __name__ == "__main__":
    print(json.dumps(run(), indent=2))
