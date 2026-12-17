package com.apexstudio.app.data.lens

/** Converts pack GLSL ES 3.00 to ES 1.00 for the Media3 export pipeline. */
object LensGlsl {
    fun toEs100(glsl: String): String = glsl
        .replace(Regex("(?m)^#version.*$"), "")
        .replace("in vec2 vTexCoord;", "varying vec2 vTextureCoord;")
        .replace(Regex("\\bvTexCoord\\b"), "vTextureCoord")
        .replace("out vec4 fragColor;", "")
        .replace("uniform sampler2D uTexture2;", "")
        .replace("uniform sampler2D uTexture;", "uniform sampler2D uTexSampler;")
        .replace(Regex("\\buTexture2\\b"), "uTexSampler")
        .replace(Regex("\\buTexture\\b"), "uTexSampler")
        .replace(Regex("\\btexture\\s*\\("), "texture2D(")
        .replace(Regex("\\bfragColor\\b"), "gl_FragColor")
}
