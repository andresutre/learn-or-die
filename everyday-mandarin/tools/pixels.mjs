export const width = 64, height = 80;

export function canvas() {
    const grid = Array.from({length: height}, () => Array(width).fill("."));
    let dx = 0, dy = 0;

    function offset(x, y) {
        dx = x;
        dy = y;
    }

    function stamp(x, y, rows) {
        rows.forEach((row, j) => {
            const line = y + dy + j;
            if (line >= height) return;
            for (let i = 0; i < row.length; i++) {
                if (row[i] !== ".") grid[line][x + dx + i] = row[i];
            }
        });
    }

    function fill(color, ...points) {
        const rows = [];
        for (let i = 0; i < points.length; i += 2) {
            const j = (i + 2) % points.length;
            const x1 = points[i], y1 = points[i + 1], x2 = points[j], y2 = points[j + 1];
            for (let y = Math.min(y1, y2); y < Math.max(y1, y2); y++) {
                const x = x1 + (y + 0.5 - y1) * (x2 - x1) / (y2 - y1);
                (rows[y] ??= []).push(Math.round(x) + dx);
            }
        }
        rows.forEach((cuts, y) => {
            if (y + dy >= height) return;
            cuts.sort((a, b) => a - b);
            for (let i = 0; i < cuts.length; i += 2) {
                grid[y + dy].fill(color, cuts[i], cuts[i + 1]);
            }
        });
    }

    return {grid, offset, stamp, fill};
}

export const eyes = [
    [
        "..kkkkkkk..",
        "kkkkkkkkkk.",
        ".khkwkkkwwk",
        "..wwkkkhww.",
        "..wwhlalww.",
        "...choblc..",
        "....tnrt..."
    ], [
        "...........",
        "...........",
        "kkkkkkkkkk.",
        ".kkkwkkhwwk",
        "..cwhlhlww.",
        "...choblc..",
        "....nrr...."
    ], [
        "...........",
        "...........",
        "...........",
        "kk.......k.",
        ".kkk...kk..",
        "...kkkk...."
    ], [
        "...........",
        "...........",
        "...kkkkk...",
        ".kkk...kk..",
        "kk.......k."
    ]
];

export const lips = [
    ["n........r", ".jn...nnj.", "...nnn....", "....xx...."],
    ["r........r", ".jnwwwwnj.", "..jkkkkj..", "...rmmr..."],
    ["....rr....", "...njjn...", "...jkkj...", "...jmmj...", "....rr...."],
    ["r........r", ".jwwwwwwj.", "..jkkkkj..", "..jmmmmj..", "...nxxn...", "....rr...."]
];
