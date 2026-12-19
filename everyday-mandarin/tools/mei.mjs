import {canvas, eyes, lips} from "./pixels.mjs";

export const palette = {
    k: "251c2c", h: "402538", l: "683744", a: "975049", b: "d17759",
    n: "813e43", r: "b75f53", t: "e58a6e", p: "ffb889", s: "ffdbab", i: "fff0c8",
    w: "fff8de", c: "dabbad", u: "956a68", j: "533045", o: "da944c", y: "ffdc74",
    q: "22716a", f: "84423d", g: "ca7037", v: "ffb95d", z: "79c7a6",
    m: "a33641", x: "ff8860"
};

const jacket = [
    "........................kkkkkkkkkkkkkkkk",
    "........................krrrrrrrrrrrrrrk",
    "........................krrrrrrrrrrrrrrk",
    "........................krrrrrrrrrrrrrrk",
    "........................krrrrrrrrrrrrrrk",
    "........................krrrrrrrrrrrrrrk",
    "........................krrrrrrrrrrrrrrk",
    ".......................kkrrrrrrrrrrrrrrk",
    ".......................krtrrrrrrrrrrrrrk",
    ".......................krrtrrrrrrrrrrrrk",
    ".......................kkrtttrrrrrrrrrtkk",
    "......................kkkrttttrrrrrrrttkkk",
    ".....................kcckrrtttttrrrrtttkkkk",
    ".....................kcwckrttttttrrttttkckk",
    "....................kkcwwckrtttttttttttccckkk",
    "...................kkkccwwcktptttttttpkwwcckkk",
    "...................kggccwwwcktptttppptcwwwckgkk",
    "................kkkvvgkcwwwwckkppppppkcwwwckgvkk",
    "..............kkkkkvvgkcwwwwwwckppppkcwwwwcggvvkkkk",
    "...........kkkkfvkvvvvgkcwwwwwwckpppkcwwwwcgvvvvkkfkkk",
    ".........kkkfvvvkvvvvvgkkcwwwwwwckpkcwwwwckgvvvvvkkvvfkk",
    "........kkvvvvvkggvvvvvkkcccwwwwwckkcwwwwckgvvvvkkvvvvvfk",
    ".......kkvvvvvvvkkgggvkgkkcccwwwckucukcwwckvvggkkggvvvvvfk",
    "......kkvvvvgggggkkggkykkukcccwckwwcuwkcccggggggkgggggggvfk",
    ".....kkvvvggggggkggvkiyykkckccckwwwcuwwkckgggggggkgggggggvk",
    ".....kvvgvvggggggkggvkokgkccwckwwwwcuwwwckggggggkfggggggggk",
    "....kfvggggvggggggkggvkvgkkccwcwwwwcuwwcckggggggkffgggggggfk",
    "....kvggggggggggggkgggvvggkccccwwwwcuwwcckgggggkfffgggggggfk",
    "....kggggggggggggggkgggvvgkcccccwwwoicccckgggggkfffggggggggk",
    "....kggggggggggggggkgggvvgkkcccwwwwoycccckggggkfffgggkgggggk",
    "...kfgggggfgggggggggkgggvvgkcccwwwwuccwckgggggkfffgggkgggggk",
    "...kgggggggggggkgggggkgggvgkwcwwwwwuccwckgggggkfffgggggggggfk",
    "...kgggggggfgggkgggggkggggggwcwwwccuucwckggggkfffgggkgggfggfk",
    "...kfggggggffggkggggggkgggggwwcccccuuucckggggkfffgggkkggffggk",
    "...kfffggfgffgfkggggggkgggggkkcccccuuuckggggkffffgggkkgffffgk",
    "...kfffffffgfkfkgggggggkgggggkkccccuuuckggggkfffgggkkggfffffk",
    "..kffffffffgfkkkkggggggfkggggkkccccoiuckgggkffffgggkkggffffffk",
    "..kffffffffffkkkkggggggfkggggkkccccoyukggggkffffgggkkgfffffffk",
    "..kffffffffffkkkkggggggffkggggkkcccucukgggkffffgggkkgffffffffk",
    "..kffffffffffkkkkggggggffkggggkkcccucukgggkffffgggkkgffffffffk"
];

export function portrait(phase, eye, mouth) {
    const {grid, offset, stamp, fill} = canvas();
    const angle = 2 * Math.PI * phase;
    const breath = Math.min(0, Math.round(-Math.sin(angle)));
    stamp(0, 41 + breath, jacket);

    offset(Math.round(Math.sin(angle - 0.8) * 0.65), Math.round(-Math.sin(angle - 0.28)));
    const swish = Math.round(Math.sin(angle - 1.6));

    fill("k", 5 + swish,48, 7,39, 6,24, 8,16, 12,10, 20,5, 28,3, 37,4, 41,6, 45,6, 51,11, 55,20, 54,40, 56 + swish,48, 53,47, 54,51, 47,55, 39,55, 24,51, 17,54, 11,53, 7,48);
    fill("h", 6 + swish,47, 10,34, 20,39, 21,49, 17,53, 12,53, 8,46);
    fill("l", 8,34, 12,40, 12,48, 16,52, 10,49, 9,46, 7,47);
    fill("l", 50,24, 54,26, 53,41, 55 + swish,46, 52,44, 53,49, 47,53, 51,46);
    fill("h", 46,45, 50,36, 49,49, 45,53);

    fill("k", 12,35, 18,17, 38,10, 47,15, 51,26, 51,39, 49,44, 43,50, 38,53, 33,53, 20,46);
    fill("t", 13,33, 17,17, 39,11, 48,17, 50,28, 50,40, 48,44, 42,50, 38,52, 33,52, 20,45);
    fill("p", 18,29, 39,12, 49,22, 50,38, 48,43, 41,50, 35,51, 23,44, 20,40);
    fill("s", 21,29, 40,13, 48,25, 49,39, 47,44, 40,50, 35,50, 26,44, 24,39);
    fill("p", 17,30, 21,26, 31,23, 39,15, 47,25, 41,13, 31,15);
    stamp(12, 31, [".kkkk.", "kppptk", "kssttp", "ktrrpt", "ktprtt", ".trptt", ".tpttp", "..tppt", "...ttr"]);
    stamp(19, 36, ["..ppppp...", "pppttttppp", "pttxpxttpp", "ptxtxttpp.", "..ppppp..."]);
    stamp(43, 36, [".pppppt", "ptttttp", "txtxttp", "ttxttp.", "ppppp.."]);
    stamp(36, 34, [".p...", ".p...", ".p...", ".pi..", "..tp.", ".rt.."]);
    stamp(32, 43, lips[mouth]);
    stamp(35, 49, ["ppp"]);

    fill("k", 25,49, 28,49, 34,52, 32,53, 25,51);
    fill("r", 28,51, 33,53, 39,53, 39,55, 32,54);

    fill("k", 8,34, 6,27, 8,17, 13,10, 26,4, 41,7, 45,7, 50,12, 54,27, 49,25, 40,15, 35,21, 28,24, 31,21, 21,26, 18,31, 18,37, 15,31, 11,32);
    fill("h", 8,32, 7,24, 9,16, 14,10, 21,6, 28,4, 37,5, 41,7, 45,7, 50,12, 53,21, 51,23, 45,18, 40,13, 36,19, 32,21, 34,18, 27,22, 20,25, 17,31, 14,29, 10,31);
    fill("l", 8,26, 9,17, 15,10, 23,6, 31,5, 38,6, 33,7, 25,11, 34,8, 39,8, 34,10, 29,16, 18,23, 21,18, 14,25, 11,30, 13,23);
    fill("l", 19,25, 26,19, 35,12, 38,8, 36,14, 30,19);
    fill("l", 41,9, 45,8, 50,13, 53,20, 48,15, 50,19, 45,15);
    fill("a", 9,20, 13,13, 21,9, 16,14, 28,9, 24,13, 29,11, 25,15, 20,17, 21,14, 14,20, 15,17);
    fill("a", 42,10, 46,10, 49,14, 46,13, 47,15);
    stamp(14, 12, ["...bb..b", "..baa...", "bb...b.."]);
    stamp(10, 21, ["....jj..", "..jjyyj.", "jjywwj..", "jyyjj.j.", ".jj.jyj.", "..jyyj..", ".jywj...", "..jj...."]);
    stamp(14, 39, [".jj.", "jwyj", ".oj.", ".y.."]);
    const swing = Math.round(Math.sin(2 * angle - 0.5) * 0.75);
    stamp(14 + swing, 43, [".yj.", "jzqj", "jqqj", ".kj."]);

    const lift = eye === 3 ? -1 : 0;
    stamp(22, 23 + lift, ["..llllll...", ".hhllllll..", "l......lll."]);
    stamp(39, 23, ["...lllll.", ".llhhhhhl", "ll......."]);
    stamp(22, 29, eyes[eye]);
    stamp(39, 29, eyes[eye === 3 ? 0 : eye]);
    stamp(14, 26, [
        "......kkkkkkkkkkkk........kkkkkkkkkkk..",
        "....kkkklllllllhhkkk....kkkhlllllllhkk.",
        "...kkyo............kkkkkk...........ykk",
        ".kkhho..............kjjk.............kk",
        "khh.h...............k..k.............k.",
        "....l...............l..l.............a.",
        "....l...............l..l.............a.",
        "....l..............l....l...........a..",
        ".....l.............a....l...........a..",
        ".....l............l......l.........a...",
        "......l..........l........l.......a....",
        ".......lo......ol..........lo...ol.....",
        ".........llllll..............lll......."
    ]);

    return grid.map(row => row.reverse());
}
