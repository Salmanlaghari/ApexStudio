const fs = require('fs');
const src = fs.readFileSync('packs/flow-packs/ae-laghari-pack.ts','utf8');
let js = src.replace(/export interface [\s\S]*?\n}\n/g, '');
js = js.replace(/export const /g, 'const ');
js = js.replace(/const AE_PRESETS: AePreset\[\] =/g, 'const AE_PRESETS =');
js += '\nmodule.exports = { AE_PRESETS };\n';
fs.writeFileSync('/tmp/ae.js', js);
const { AE_PRESETS } = require('/tmp/ae.js');

function esc(s){ return String(s).replace(/\\/g,'\\\\').replace(/"/g,'\\"'); }

const lines = [];
lines.push('package com.apexstudio.app.data.aelaghari');
lines.push('');
lines.push('data class AeKeyframe(');
lines.push('    val t: Float,');
lines.push('    val opacity: Float,');
lines.push('    val scale: Float,');
lines.push('    val x: Float,');
lines.push('    val y: Float,');
lines.push('    val rotation: Float,');
lines.push('    val blur: Float');
lines.push(')');
lines.push('');
lines.push('data class AePreset(');
lines.push('    val id: String,');
lines.push('    val name: String,');
lines.push('    val category: String,');
lines.push('    val durationMs: Long,');
lines.push('    val loop: Boolean,');
lines.push('    val easing: String,');
lines.push('    val keyframes: List<AeKeyframe>,');
lines.push('    val glsl: String,');
lines.push('    val compose: String,');
lines.push('    val intensity: Float,');
lines.push('    val color: String,');
lines.push('    val size: Float');
lines.push(')');
lines.push('');
lines.push('object AeLaghariPack {');
lines.push('    val ALL: List<AePreset> = listOf(');

const entries = AE_PRESETS.map(p => {
  const kfs = p.keyframes.map(k =>
    `AeKeyframe(${k.t}f,${k.opacity}f,${k.scale}f,${k.x}f,${k.y}f,${k.rotation}f,${k.blur}f)`
  ).join(',');
  return `        AePreset(\n            id = "${esc(p.id)}",\n            name = "${esc(p.name)}",\n            category = "${esc(p.category)}",\n            durationMs = ${p.durationMs}L,\n            loop = ${p.loop},\n            easing = "${esc(p.easing)}",\n            keyframes = listOf(${kfs}),\n            glsl = "${esc(p.glsl)}",\n            compose = "${esc(p.compose)}",\n            intensity = ${p.params.intensity}f,\n            color = "${esc(p.params.color)}",\n            size = ${p.params.size}f\n        )`;
});
lines.push(entries.join(',\n'));
lines.push('    )');
lines.push('}');
lines.push('');

const out = lines.join('\n');
const outPath = 'app/src/main/java/com/apexstudio/app/data/aelaghari/AeLaghariPack.kt';
fs.writeFileSync(outPath, out);
console.log('Wrote', AE_PRESETS.length, 'presets to', outPath);
