package com.apexstudio.app.data.lens

/** Converts pack GLSL ES 3.00 to ES 1.00 for the Media3 export pipeline. */
object LensGlsl {
    fun toEs100(glsl: String): String = glsl
        .replace(Regex("(?m)^#version.*$"), "")
        .replace("in vec2 vTexCoord;", "varying vec2 vTextureCoord;")
        .replace("vTexCoord", "vTextureCoord")
        .replace("out vec4 fragColor;", "")
        .replace("uniform sampler2D uTexture2;", "")
        .replace("uniform sampler2D uTexture;", "uniform sampler2D uTexSampler;")
        .replace("uTexture2", "uTexSampler")
        .replace("uTexture", "uTexSampler")
        .replace("texture(", "texture2D(")
        .replace("fragColor", "gl_FragColor")
}
