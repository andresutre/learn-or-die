import {writeFileSync} from "node:fs";
import {PNG} from "pngjs";
import {width, height} from "./pixels.mjs";
import * as lin from "./portrait.mjs";
import * as mei from "./mei.mjs";

const phases = 32, expressions = 4, posesPerRow = 4;
const split = 40;

function render(teacher, phase, eyes, mouth) {
    const grid = teacher.portrait(phase / phases, eyes, mouth);
    const image = new PNG({width, height});
    for (const [y, row] of grid.entries()) {
        if (row.length !== width || row[0] !== "." || row[width - 1] !== ".") {
            throw Error(`Clipped portrait on row ${y} at phase ${phase}`);
        }
        for (const [x, color] of row.entries()) {
            if (color === ".") continue;
            if (y === 0) throw Error(`Clipped crown at phase ${phase}`);
            const hex = teacher.palette[color];
            if (!hex) throw Error(`Unknown color ${color} at ${x},${y}`);
            image.data.writeUInt32BE(parseInt(hex + "ff", 16), (y * width + x) * 4);
        }
    }
    return image;
}

for (const [name, teacher] of [["teacher", lin], ["mei", mei]]) {
    const sheet = new PNG({width: width * expressions * posesPerRow, height: height * phases / posesPerRow});
    for (let phase = 0; phase < phases; phase++) {
        const cells = Array.from({length: expressions}, (_, i) => render(teacher, phase, i, i));
        for (const [eyes, top] of cells.entries()) {
            for (const [mouth, bottom] of cells.entries()) {
                const {data} = render(teacher, phase, eyes, mouth);
                const upperEnd = width * (split + 1) * 4;
                const lowerStart = width * (split - 1) * 4;
                if (!data.subarray(0, upperEnd).equals(top.data.subarray(0, upperEnd)) ||
                    !data.subarray(lowerStart).equals(bottom.data.subarray(lowerStart))) {
                    throw Error(`Mismatched ${name} pose at phase ${phase}, eyes ${eyes}, mouth ${mouth}`);
                }
            }
            const column = (phase % posesPerRow) * expressions + eyes;
            PNG.bitblt(top, sheet, 0, 0, width, height, column * width, Math.floor(phase / posesPerRow) * height);
        }
    }
    const dest = new URL(`../src/main/resources/assets/everyday_mandarin/textures/gui/${name}.png`, import.meta.url);
    writeFileSync(dest, PNG.sync.write(sheet, {filterType: 0, deflateStrategy: 0}));
}
