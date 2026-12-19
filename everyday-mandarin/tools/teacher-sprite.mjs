import {writeFileSync} from "node:fs";
import {Resvg} from "@resvg/resvg-js";
import {PNG} from "pngjs";
import {portrait} from "./portrait.mjs";
import {dialogueFrame} from "./dialogue-frame.mjs";

const width = 128, height = 160;
const phases = 32, expressions = 4, posesPerRow = 4;
const split = 79;

function render(phase, eyes, mouth) {
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"
        stroke-linecap="round" stroke-linejoin="round">${portrait(phase / phases, eyes, mouth)}</svg>`;
    return PNG.sync.read(new Resvg(svg, {font: {loadSystemFonts: false}}).render().asPng());
}

const sheet = new PNG({width: width * expressions * posesPerRow, height: height * phases / posesPerRow});
for (let phase = 0; phase < phases; phase++) {
    const neutral = render(phase, 0, 0);
    for (let i = 0; i < expressions; i++) {
        const cell = i === 0 ? neutral : render(phase, i, i);
        if (i !== 0) {
            const eyes = render(phase, i, 0);
            const upperEnd = width * (split + 1) * 4;
            const lowerStart = width * (split - 1) * 4;
            if (!eyes.data.subarray(0, upperEnd).equals(cell.data.subarray(0, upperEnd)) ||
                !eyes.data.subarray(lowerStart).equals(neutral.data.subarray(lowerStart))) {
                throw Error(`Eyes and lips overlap the split at phase ${phase}, expression ${i}`);
            }
        }
        const column = (phase % posesPerRow) * expressions + i;
        PNG.bitblt(cell, sheet, 0, 0, width, height, column * width, Math.floor(phase / posesPerRow) * height);
    }
}

const dest = new URL("../src/main/resources/assets/everyday_mandarin/textures/gui/teacher.png", import.meta.url);
writeFileSync(dest, PNG.sync.write(sheet));
for (const [file, showTeacher] of [["dialogue.png", true], ["dialogue_plain.png", false]]) {
    const frame = new Resvg(dialogueFrame(showTeacher), {font: {loadSystemFonts: false}});
    writeFileSync(new URL(file, dest), frame.render().asPng());
}
