// scripts/convert_templates.js
// Converts the v2 template source .ts files (packs/flow-packs/apex-templates-*.ts)
// into app/src/main/java/com/apexstudio/app/data/template/v2/ApexTemplates1000*.kt.
//
// Output is split into multiple small objects (CHUNK_SIZE templates each) because
// a single Kotlin object initializer with all 1000 templates exceeds the JVM
// 64KB method limit (Method too large: <clinit>). `ApexTemplates1000.ALL`
// stitches the chunks together.
//
// Usage: node scripts/convert_templates.js
// Requires Node >= 14. No third-party dependencies.

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const SRC_DIR = path.join(ROOT, 'packs', 'flow-packs');
const OUT_DIR = path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'apexstudio', 'app', 'data', 'template', 'v2');
const CHUNK_SIZE = 100;

function escapeKt(s) {
    return String(s)
        .replace(/\\/g, '\\\\')
        .replace(/"/g, '\\"')
        .replace(/\n/g, '\\n')
        .replace(/\r/g, '\\r')
        .replace(/\t/g, '\\t');
}

function badgePriority(badge) {
    switch (String(badge).toLowerCase()) {
        case 'trending': return 0;
        case 'latest': return 1;
        case 'top': return 2;
        case 'new': return 3;
        default: return 4;
    }
}

function emitTemplate(lines, t, isLast) {
    lines.push('        TemplateV2(');
    lines.push('            id = "' + escapeKt(t.id) + '",');
    lines.push('            name = "' + escapeKt(t.name) + '",');
    lines.push('            category = "' + escapeKt(t.category) + '",');
    lines.push('            badge = "' + escapeKt(t.badge) + '",');
    lines.push('            aspectRatio = "' + escapeKt(t.aspectRatio) + '",');
    lines.push('            durationSec = ' + (t.durationSec | 0) + ',');
    lines.push('            slotCount = ' + (t.slotCount | 0) + ',');
    lines.push('            slots = listOf(');
    (t.slots || []).forEach((s, si) => {
        lines.push('                TemplateV2Slot(');
        lines.push('                    sec = ' + (s.sec | 0) + ',');
        lines.push('                    media = "' + escapeKt(s.media) + '",');
        lines.push('                    effect = "' + escapeKt(s.effect) + '",');
        lines.push('                    filter = "' + escapeKt(s.filter) + '",');
        lines.push('                    animation = "' + escapeKt(s.animation) + '",');
        lines.push('                    transition = "' + escapeKt(s.transition) + '",');
        lines.push('                    text = "' + escapeKt(s.text) + '",');
        lines.push('                    textStyle = "' + escapeKt(s.textStyle) + '"');
        lines.push('                )' + (si < t.slots.length - 1 ? ',' : ''));
    });
    lines.push('            ),');
    lines.push('            music = TemplateV2Music(');
    lines.push('                type = "' + escapeKt(t.music.type) + '",');
    lines.push('                bpm = ' + (t.music.bpm | 0) + ',');
    lines.push('                mood = "' + escapeKt(t.music.mood) + '"');
    lines.push('            ),');
    lines.push('            cover = TemplateV2Cover(');
    lines.push('                imageUrl = "' + escapeKt(t.cover.imageUrl) + '",');
    lines.push('                description = "' + escapeKt(t.cover.description) + '"');
    lines.push('            ),');
    lines.push('            uses = ' + (t.uses | 0));
    lines.push('        )' + (isLast ? '' : ','));
}

function main() {
    const files = fs.readdirSync(SRC_DIR)
        .filter(f => /^apex-templates-\d+\.ts$/.test(f))
        .sort();
    if (files.length === 0) {
        console.error('No apex-templates-*.ts found in ' + SRC_DIR);
        process.exit(1);
    }

    const all = [];
    const seen = new Set();
    let dupes = 0;
    for (const f of files) {
        const raw = fs.readFileSync(path.join(SRC_DIR, f), 'utf8');
        const m = raw.match(/export\s+const\s+\w+\s*=\s*([\s\S]*?);\s*$/);
        if (!m) { console.error('Could not parse ' + f); process.exit(1); }
        let arr;
        try {
            arr = eval(m[1]); // eslint-disable-line no-eval
        } catch (e) {
            console.error('eval failed for ' + f + ': ' + e.message);
            process.exit(1);
        }
        if (!Array.isArray(arr)) { console.error(f + ' is not an array'); process.exit(1); }
        for (const t of arr) {
            if (seen.has(t.id)) { dupes++; continue; }
            seen.add(t.id);
            all.push(t);
        }
        console.log(f + ': ' + arr.length + ' templates');
    }

    all.sort((a, b) => {
        const pa = badgePriority(a.badge), pb = badgePriority(b.badge);
        if (pa !== pb) return pa - pb;
        return (b.uses || 0) - (a.uses || 0);
    });

    // Clean previous generated part files.
    for (const f of fs.readdirSync(OUT_DIR)) {
        if (/^ApexTemplates1000Part\d+\.kt$/.test(f)) {
            fs.unlinkSync(path.join(OUT_DIR, f));
        }
    }

    const chunkCount = Math.ceil(all.length / CHUNK_SIZE);
    const partNames = [];
    for (let c = 0; c < chunkCount; c++) {
        const chunk = all.slice(c * CHUNK_SIZE, (c + 1) * CHUNK_SIZE);
        const num = String(c + 1).padStart(2, '0');
        const objName = 'ApexTemplates1000Part' + num;
        partNames.push(objName);
        const lines = [];
        lines.push('package com.apexstudio.app.data.template.v2');
        lines.push('');
        lines.push('/**');
        lines.push(' * V2 1000+ template library (part ' + num + ' of ' + String(chunkCount).padStart(2, '0') + ').');
        lines.push(' * Auto-generated by scripts/convert_templates.js. Do not edit by hand.');
        lines.push(' * Total: ' + chunk.length + ' templates.');
        lines.push(' */');
        lines.push('object ' + objName + ' {');
        lines.push('    val TEMPLATES: List<TemplateV2> = listOf(');
        chunk.forEach((t, idx) => emitTemplate(lines, t, idx === chunk.length - 1));
        lines.push('    )');
        lines.push('}');
        lines.push('');
        const outPath = path.join(OUT_DIR, objName + '.kt');
        fs.writeFileSync(outPath, lines.join('\n'), 'utf8');
        console.log('Wrote ' + chunk.length + ' templates to ' + outPath);
    }

    // Aggregator.
    const aggLines = [];
    aggLines.push('package com.apexstudio.app.data.template.v2');
    aggLines.push('');
    aggLines.push('/**');
    aggLines.push(' * V2 1000+ template library. Auto-generated by scripts/convert_templates.js');
    aggLines.push(' * from packs/flow-packs/apex-templates-*.ts. Do not edit by hand.');
    aggLines.push(' * Total: ' + all.length + ' templates, ' + dupes + ' duplicates skipped.');
    aggLines.push(' * Split across ' + chunkCount + ' part objects to stay under the JVM 64KB method limit.');
    aggLines.push(' */');
    aggLines.push('object ApexTemplates1000 {');
    aggLines.push('    val ALL: List<TemplateV2> =');
    partNames.forEach((name, idx) => {
        aggLines.push('        ' + name + '.TEMPLATES' + (idx < partNames.length - 1 ? ' +' : ''));
    });
    aggLines.push('    val count: Int get() = ALL.size');
    aggLines.push('}');
    aggLines.push('');
    const aggPath = path.join(OUT_DIR, 'ApexTemplates1000.kt');
    fs.writeFileSync(aggPath, aggLines.join('\n'), 'utf8');
    console.log('Wrote aggregator to ' + aggPath);
    console.log('Total templates: ' + all.length);
    console.log('Duplicates skipped: ' + dupes);
}

main();
