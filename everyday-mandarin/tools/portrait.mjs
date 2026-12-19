const ink = '#220f25', gold = 'url(#gold)', skin = 'url(#skin)', hair = 'url(#hair)', silk = 'url(#silk)';
function gradient(name, colors, direction = 'x1="0" x2="0.35" y2="1"') {
    const stops = colors.split(' ');
    return `<linearGradient id="${name}" ${direction}>${stops.map((color, i) =>
        `<stop offset="${i / (stops.length - 1)}" stop-color="#${color}"/>`).join('')}</linearGradient>`;
}
const defs = `<defs>
    ${gradient('gold', 'fff6ae f39d48 fff8ac cd6530 ffda74')}
    ${gradient('silk', '134555 007b77 0e343f 10635f 071e32')}
    ${gradient('hair', '251531 624263 271832 160e23 36213e 170f21')}
    ${gradient('skin', 'b4585a f9ae86 ffdcb4 ffd5ac feaf87 c55863', 'x1="1" y1=".1" x2="0" y2=".6"')}
    ${gradient('iris', '1d1126 52202e b4502d e99a34 ffd361')}
    ${gradient('petal', 'ffb077 ff4859 c91347 8d153d')}
    <radialGradient id="blush">
        <stop stop-color="#f35456" stop-opacity=".68" offset="0"/>
        <stop stop-color="#f55461" stop-opacity="0" offset="1"/>
    </radialGradient>
    <radialGradient id="gem" cx=".28" cy=".21" r=".8">
        <stop stop-color="#c5fff0" offset="0"/>
        <stop stop-color="#06bc95" offset=".4"/>
        <stop stop-color="#013539" offset=".86"/>
        <stop stop-color="#33efd4" offset="1"/>
    </radialGradient>
</defs>`;
const path = (d, fill, stroke = 'none', w = 1) =>
    `<path d="${d}" fill="${fill}" stroke="${stroke}" stroke-width="${w}"/>`;
const line = (d, stroke, w = 1) => path(d, 'none', stroke, w);
const group = (transform, content) => `<g transform="${transform}">${content}</g>`;
const oval = (cx, cy, rx, ry, fill) => `<ellipse cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}" fill="${fill}"/>`;
const dot = (x, y, radius, color) => oval(x, y, radius, radius, color);
const star = (x, y, size) => group(`translate(${x} ${y}) scale(${size})`,
    path('M0 -1Q.07 -.06 .83 0Q.06 .09 0 1Q-.06 .06 -.83 0Q-.08 -.08 0 -1', '#fffad2'));

function eye(side, eyes) {
    const closed = eyes === 2 || (side === 1 && eyes === 3);
    const half = eyes === 1;
    const brow = path('M-11 -8Q-4 -11.5 3 -11.4Q8 -11.5 12 -9Q8 -13 2 -13Q-4 -13 -10 -10Q-12 -9 -11 -8', '#4b1f32');
    const shadow = oval(0, -3, 16, 7, 'url(#blush)');
    const liner = path('M-10 -3Q0 -11 11 -6Q2 -9 -10 -3', '#ae5251');
    const lid = closed
        ? path('M-10 2Q2 6 14 -1L10 3L13 3Q0 9 -10 2', ink)
        : group(half ? 'translate(0 1.8) scale(1 .54)' : 'scale(1)', [
            path('M-11 2Q-4 -6.5 10 -3L8 1Q-1 8 -11 2', '#fff8ec'),
            path('M-11 2Q-3 -8 10 -3L9 -1Q-1 -3 -11 2', '#ce90a1'),
            oval(-1, .1, 5.2, 4.85, ink),
            oval(-1, .2, 4.7, 4.4, 'url(#iris)'),
            oval(-1, -.45, 2.45, 3.2, '#210f26'),
            dot(-1 - side * 2.5, -.8, 1.28, '#fff'),
            dot(-1 + side * 2.25, 2.15, .78, '#fffacb'),
            path('M-11 2Q-5 -7 6 -5Q10 -5 11 -7L10 -5L15 -7L11 -3L14 -4L8 1Q8 -3 1 -3Q-6 -3 -11 2', ink),
            path('M-4 4Q4 6 9 1Q7 5 -4 4', '#642133'),
            line('M-7 4L-4 4.7', '#fff8cf', .76),
        ].join(''));
    const makeup = path('M-9 5Q-4 9 5 6Q-3 10 -9 5', '#e88f73');
    const offset = eyes === 3 && side === -1 ? -1.6 : 0;
    return group(side === 1 ? 'translate(71 65) rotate(-5)' : 'translate(36 65) scale(-.84 1) rotate(-3)',
        shadow + group(`translate(0 ${offset})`, brow) + liner + lid + makeup);
}

function lips(mouth) {
    const lip = [
        'M-9 0Q-5 -.4 -2 -1.5L0 -.9Q2 -2 5 -1.1L10 -2Q5 3 2 3.5Q-2 4 -9 0',
        'M-9 0Q-3 -2 0 -1Q3 -3 9 -1Q4 5 0 4Q-4 4 -9 0',
        'M-5 0Q-3 -3 0 -2Q3 -3 5 -1Q5 6 1 6Q-4 6 -5 0',
        'M-9 -1Q-4 -3 0 -2Q4 -4 10 -2Q5 6 1 6Q-4 6 -9 -1',
    ];
    const opening = [
        'M-9 0Q0 1.8 10 -2Q1 3.5 -9 0',
        'M-8 0Q1 -.6 8 -1Q0 4 -8 0',
        'M-3.5 0Q0 -2.2 3.5 0Q4 5 -1 4Q-3.5 4 -3.5 0',
        'M-8 -1L8 -1Q2 10 -8 -1',
    ];
    return group('translate(53 87) rotate(-3)',
        path(lip[mouth], '#d62646') + path(opening[mouth], '#591330') +
        (mouth === 3 ? path('M-6 -1H7L5 .7H-4Z', '#fff8cd') + path('M-2 3Q1 1 4 2Q2 6 -2 3', '#ff8190') : '') +
        line(`M-2 ${[2.3, 3, 5, 5][mouth]}l2 .1`, '#ffb693', .8));
}

function flower(x, y, scale) {
    const petals = Array.from({length: 6}, (_, i) => group(`rotate(${i * 60})`,
        path('M0 1C-11 -5 -5 -16 0 -12C5 -16 10 -5 0 1', 'url(#petal)', '#ffbc66', .7) +
        path('M-2 -2L-3 -7L0 -3L2 -8L1 0', '#901138'))).join('');
    return group(`translate(${x} ${y}) scale(${scale})`,
        petals + group('rotate(30) scale(.64)', petals) + dot(0, 0, 3.5, gold) + dot(-.8, -.3, 1.7, '#fff0bd'));
}

function pendant(x, y, angle, scale) {
    return group(`translate(${x} ${y}) rotate(${angle}) scale(${scale})`,
        line('M0 2V18', ink, 2.7) + line('M0 2V18', '#ffdf75', 1.35) +
        dot(0, 0, 3.6, '#712542') + dot(0, 0, 3, gold) + dot(0, 5, 1.8, '#fffda7') +
        dot(0, 10, 2, '#ff8255') + path('M0 15C-15 33 14 33 0 15', 'url(#gem)', '#ffca64', 1.3) +
        line('M-1 20L-2 23', '#dbfffd', 1.2));
}

function dress(lift) {
    const trim = 'M15 162Q24 142 44 130Q39 126 36 122M99 118C71 134 90 139 52 156L47 161';
    return group(`translate(0 ${lift})`,
        path('M2 168L5 144Q8 130 21 128L48 119L79 112L110 124Q120 129 121 141L126 168', skin, ink, 2.2) +
        path('M38 124L54 134L49 133Q39 127 26 128M62 134Q75 125 96 125L72 132L65 137', '#cc6760') +
        line('M26 130Q35 129 42 132M81 134L93 129M108 126Q117 130 118 139', '#fff3c0', 1.6) +
        path('M11 168Q17 141 41 130L34 122L46 117L61 138L95 114L103 119Q108 132 93 141L107 168', silk, ink, 2) +
        path('M39 124L60 128L90 117L84 133Q76 145 56 153Q44 145 43 132Z', skin) +
        path('M38 129Q49 130 54 135Q43 131 38 129M65 134Q75 128 86 127Q80 127 65 134', '#dd8d73') +
        path('M45 138Q55 142 56 152Q56 142 68 137Q58 143 56 154Q54 144 45 138', '#c17164') +
        path('M69 154Q91 123 99 124L89 138L94 136L84 152L101 160', '#079187') +
        path('M23 160L38 141L35 151L51 146L40 160', '#12968a') +
        line(trim, '#612436', 5) + line(trim, gold, 3.1) +
        line('M9 164Q15 143 37 130M102 122Q104 136 89 144L98 162', '#ffb34e', 1.4) +
        path('M63 155Q78 140 87 144Q80 150 70 150Q84 149 81 153Q78 158 63 155', gold) +
        line('M59 161Q76 149 80 159', '#ffed91') + flower(86, 148, .48) +
        path('M45 89Q52 108 43 118L48 125L66 129L86 112Q80 106 86 82', skin) +
        path('M46 97L84 84Q66 103 58 112Q53 120 55 124L47 119', '#ac4653') +
        path('M41 109L54 117Q70 115 86 103L90 116Q74 128 57 132L41 120Z', silk, ink, 1.7) +
        line('M42 110L54 117Q70 115 85 104M41 119L57 132Q73 129 90 115', gold, 1.9) +
        path('M55 115L63 123L56 133L49 124Z', 'url(#gem)', gold, 1.8) +
        star(53, 121, 3) + line('M57 134L58 137', gold, 1.5) + dot(58, 140, 3, gold) + dot(57, 139, 1.2, '#fff9bd'));
}

function face(eyes, mouth) {
    return path('M24 49Q22 57 25 66L25 76Q27 85 43 98Q53 107 58 104Q81 96 87 80Q98 78 94 63L86 60L71 28L37 29Z', skin, ink, 1.65) +
        path('M24 57Q45 57 56 40Q73 51 84 54Q89 76 74 93Q87 88 90 70L82 39L52 28Q24 29 24 57', '#c66760') +
        path('M87 71C91 62 96 68 88 77Q93 70 87 73', '#a84850') +
        path('M41 94Q54 104 70 96Q57 105 53 104Q48 102 41 94', '#ed9374') +
        oval(36, 76, 11, 6, 'url(#blush)') + oval(73, 75, 15, 7, 'url(#blush)') +
        eye(-1, eyes) + eye(1, eyes) +
        path('M50 70Q50 76 47 77Q51 81 55 78Q51 79 49 76', '#ce6858') +
        path('M49.8 72L49.3 76L51 76Z', '#fff8d8') +
        line('M47.7 77L48.6 77.5', '#85313b', .8) +
        line('M51.5 79L52.5 78.9', '#9d4e49', .9) +
        dot(78, 74, .94, '#5e2534') +
        line('M69 74L72 73M32 74L34 74', '#ffefc8', .97) +
        line('M51 93.5q2 1 4 .3', '#e59072', .85) +
        lips(mouth);
}

function coiffure(swing) {
    return path('M24 66Q10 51 22 33Q26 15 50 15Q69 6 85 19Q108 35 93 66L87 69Q86 54 68 47L56 35Q45 54 22 54Z', hair, ink, 1.8) +
        path('M56 35Q55 48 28 54Q46 48 52 35Q39 50 17 51Q36 43 39 36Q21 47 20 46Q20 21 51 19Q62 12 74 16Q57 16 54 22Q74 17 86 31Q68 23 62 25Q82 35 92 33Q86 39 69 33Q78 42 94 44Q94 54 88 58Q68 52 57 31', '#24152e') +
        path('M22 39Q27 24 43 22L37 26Q50 22 53 25Q39 24 29 40L30 35L24 42L26 35Z', '#684260') +
        path('M25 35L30 28L29 32L39 26L35 30L31 34L33 30Z', '#a66969') +
        path('M54 23Q68 9 86 27Q71 21 71 23L64 22Q68 24 69 26Q60 22 54 23', '#774863') +
        path('M76 22Q89 21 94 39L88 31L89 36L83 32Q88 32 76 22', '#9a5962') +
        path('M56 29Q54 45 39 54Q54 48 59 35Q71 54 86 56Q69 48 59 28Z', '#34182c') +
        line('M17 49Q14 39 26 24Q34 16 47 17M53 15Q74 5 88 24', '#ffbc77', 1.5) +
        line('M24 33Q32 17 52 20M60 26Q73 47 98 41M64 28Q78 38 93 37M30 45Q45 39 54 27', '#a56265', .8) +
        path('M53 29C44 37 25 66 8 64C24 68 45 47 53 29', '#361a31') +
        group(`rotate(${swing} 22 48)`,
            path('M20 46C34 77 9 81 20 102Q24 109 26 101Q21 106 21 96C23 86 32 68 23 46', hair) +
            line('M23 51C33 80 7 95 21 108', '#9e5266', .8)) +
        group(`rotate(${swing} 80 50)`,
            path('M79 45Q93 54 85 76C78 89 100 96 86 110Q94 100 84 89C72 73 91 63 79 45', hair) +
            line('M84 55C93 72 69 76 88 98', '#894f63', .82));
}

function updo() {
    return path('M60 25Q62 2 88 3C119 3 114 34 100 42L85 52Z', hair, ink, 2.2) +
        path('M63 20Q80 -5 102 11Q90 8 82 12L90 10L78 15L86 14L74 21', '#72475c') +
        line('M70 18Q95 -7 107 22M84 24Q107 9 107 29', '#a25d66') +
        line('M65 15Q73 1 94 5Q110 9 109 25', '#ffbf77', 1.6) +
        line('M73 40L118 15M79 43L121 27', ink, 4) +
        line('M73 40L118 15M79 43L121 27', gold, 2.5) +
        dot(118, 15, 3.2, gold) + dot(121, 27, 3.8, gold) + dot(121, 27, 2.5, 'url(#gem)');
}

function backHair(wave) {
    return group(`rotate(${wave} 64 66)`,
        path('M24 57Q14 67 21 82Q25 88 14 99Q8 107 15 118Q12 111 19 107Q16 118 20 121L8 138L108 145Q127 134 114 117Q129 121 119 100C105 82 124 48 94 37L78 59Z', hair, ink, 2.4) +
        path('M28 80Q36 97 25 107Q38 101 35 93Q44 116 23 126Q13 112 28 100Q18 99 28 80', '#26142f') +
        path('M100 58C116 64 98 89 117 107Q109 105 106 94Q104 117 116 124C93 124 111 87 100 58', '#71435b') +
        line('M102 57C127 82 99 82 120 104Q126 116 119 118M105 100Q106 108 116 115Q127 125 116 133', '#f0a166', 1.3) +
        line('M112 69C119 84 104 88 123 103Q130 113 122 118M14 99Q1 114 12 126', '#351628', 1.4));
}

export function portrait(phase, eyes, mouth) {
    const t = phase * Math.PI * 2;
    const breath = Math.sin(t);
    const sway = Math.sin(t - .8);
    const earrings = Math.sin(t * 2 - .45);
    const head = group(`translate(${sway} ${breath * 1.8}) rotate(${-3 + 2.6 * sway} 62 90)`,
        updo() + pendant(23, 80, 5 + earrings * 6, .75) +
        face(eyes, mouth) + coiffure(4 * Math.sin(t - 1.5)) +
        pendant(90, 79, -8 + earrings * 6, 1.07) +
        path('M101 35Q121 32 120 47Q111 46 107 40Q111 49 103 59Q96 51 101 35', 'url(#gem)', gold, 1.3) +
        pendant(107, 46, -4 + 8 * Math.sin(t * 2 - 1), .92) +
        pendant(114, 44, -3 + 6 * Math.sin(t * 2 - 1.5), .7) +
        flower(97, 37, 1.15) + flower(105, 23, .6) +
        star(96, 36, 3 + 2 * breath) + star(89, 79, 2 + 1.8 * sway) +
        star(118, 15, 2.5 + 2.3 * earrings));
    return defs + `<g transform="translate(2 5) scale(.955 .975)" stroke-linecap="round" stroke-linejoin="round">` +
        backHair(1.7 * Math.cos(t)) + dress(1.5 * breath) + head + '</g>';
}
