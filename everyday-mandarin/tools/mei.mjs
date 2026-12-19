const ink = '#301220', copper = '#863627', gold = 'url(#gold)', skin = 'url(#skin)';
const bob = 'url(#bob)', coat = 'url(#cream)', silk = 'url(#silk)', jade = 'url(#jade)';
const path = (d, fill, stroke = 'none', w = 1) =>
    `<path d="${d}" fill="${fill}" stroke="${stroke}" stroke-width="${w}"/>`;
const line = (d, color, w) => path(d, 'none', color, w);
const oval = (cx, cy, rx, ry, fill) => `<ellipse cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}" fill="${fill}"/>`;
const bead = (x, y, r, color) => oval(x, y, r, r, color);
const group = (transform, parts) => `<g transform="${transform}">${parts}</g>`;
const spark = (x, y, r) => group(`translate(${x} ${y}) scale(${r})`,
    path('M0 -1Q.1 0 .84 0Q.06 .03 0 1Q-.05 .05 -.84 0Q-.07 -.05 0 -1', '#fff9d1'));

function gradient(id, colors, direction = 'x1="0" x2=".18" y2="1"') {
    const stops = colors.split(' ');
    return `<linearGradient id="${id}" ${direction}>${stops.map((color, i) =>
        `<stop offset="${i / (stops.length - 1)}" stop-color="#${color}"/>`).join('')}</linearGradient>`;
}

const defs = `<defs>
    ${gradient('gold', 'fff9c1 fdc56c fffdb3 af562c ffbf60')}
    ${gradient('bob', '4e1920 9b4231 bd6042 75242a 421225 271424 6f2531')}
    ${gradient('skin', 'b34f51 f7ad80 ffd5a0 ffe1b9 f9b087 ca5a5a', 'x1="1" y1=".1" x2="0" y2=".65"')}
    ${gradient('silk', '9c1531 ff5058 c9153a 620f2f')}
    ${gradient('cream', 'fffde5 ffe7b7 f7b990 c57062 ffb895')}
    ${gradient('jade', '151525 123748 038683 72efcb dbffad')}
    <radialGradient id="blush">
        <stop stop-color="#ff565a" stop-opacity=".68" offset="0"/>
        <stop stop-color="#ff4758" stop-opacity="0" offset="1"/>
    </radialGradient>
</defs>`;

function eye(left, expression) {
    const blink = expression === 2 || (!left && expression === 3);
    const side = left ? -1 : 1;
    const lash = blink
        ? path('M-10 2Q1 6 10 .2L14 -2L11 1L14 .6Q3 9 -10 2', ink)
        : group(expression === 1 ? 'translate(0 1.8) scale(1 .52)' : 'scale(1)',
            path('M-11 1Q-6 -6 10 -4Q8 6 -4 4Z', '#fff9eb') +
            path('M-11 1Q-6 -7 10 -4L10 -1Q2 -4 -11 1', '#d2a3a7') +
            oval(-.6 - side * .6, -.15, 5.2, 4.7, ink) + oval(-.6 - side * .6, 0, 4.65, 4.3, jade) +
            oval(-.75 - side * .6, -.6, 2.6, 3.2, '#141322') +
            bead(-.7 - side * 2.75, -.55, 1.4, 'white') + bead(-.6 + side * 1.5, 2, .85, '#beffdc') +
            path('M-11 1Q-5 -6.7 4 -5.3Q10 -4 12 -7L11 -5L15 -7.3L12 -3L15 -4L8 .7Q8 -2.7 3 -2.7Q-5 -3.2 -11 1', ink) +
            path('M-4 4Q6 6 9 0Q7 6 -4 4', '#772131'));
    const browLift = expression === 3 && left ? -1.5 : 0;
    return group(left ? 'translate(38 64) scale(-.86 .91)' : 'translate(74 64) rotate(-4) scale(1 .94)',
        oval(0, -3, 15, 7, 'url(#blush)') +
        group(`translate(0 ${browLift})`,
            path('M-10 -12C-12 -14 -3 -16.7 4 -15Q8 -14 12 -11Q8 -12.5 3 -13Q-2 -14 -10 -12', '#61212a')) +
        path('M-9 -4Q3 -10 10 -6Q3 -8 -9 -4', '#a94b42') + lash +
        line('M-6 5Q-4 6 -2 6', '#fff3c9', .82));
}

function glasses(glint) {
    const rim = 'M19 54Q31 51 49 55C54 56 52 67 48 71Q44 76 31 74Q23 73 21 62ZM60 56Q72 50 95 52L92 62Q90 75 78 75C63 76 59 70 59 59Z';
    return path(rim, '#fff3cb16', '#8e3f36', 1.65) +
        line('M22 64Q23 77 41 74M61 67Q64 78 84 73', gold, 1.1) +
        path('M18 53Q33 49 50 54Q56 56 61 54Q76 49 96 51L104 55L96 56L93 59L91 64L91 57Q88 51 67 55Q59 56 60 64L58 59Q55 56 52 59L51 64Q51 56 46 56Q33 52 25 55L22 57V64L20 58L18 57Z', '#40162a') +
        line('M52 56Q55 55 58 56M90 53H94M20 55H22', '#ffda8b', 1.2) +
        path('M23 58L27 56L24 63Z M62 59L68 56L62 65Z M83 71L90 61Q89 71 83 71', '#fffde688') +
        spark(88, 52, 1.9 + glint);
}

function lips(mouth) {
    const lipstick = [
        'M-10 -1Q-6 -1 -2 -1.6L0 -1Q3 -2 6 -1L10 -2Q1 8.5 -10 -1',
        'M-9 -.5Q-5 -2 -2 -1.7L0 -1Q5 -2 9 -1Q-1 9 -9 -.5',
        'M-5 0Q-4 -3 0 -2Q4 -3 5 -.8Q5 6 0 6Q-5 6 -5 0',
        'M-9 -1Q-3 -3 0 -2Q4 -3 10 -2Q1 14 -9 -1',
    ];
    const inside = [
        'M-10 -1Q.5 1.3 10 -2Q1 4 -10 -1',
        'M-8 -.6L8 -1Q0 5 -8 -.6',
        'M-3.5 0Q0 -2.6 3.5 0C3 6 -4 6 -3.5 0',
        'M-8 -1L8 -1Q1 10 -8 -1',
    ];
    return group('translate(56 88) rotate(-4)',
        path(lipstick[mouth], '#d51c42') + path(inside[mouth], '#5c1230') +
        (mouth === 3 ? path('M-6.5 -1L6.5 -1L4 .6H-4Z', '#fff9e0') + oval(.4, 3, 2.3, .9, '#ff7987') : '') +
        line(`M-2 ${[2, 3, 5, 5][mouth]}h2.5`, '#ffbba4', .87));
}

function face(eyes, mouth, glint) {
    return path('M25 42Q22 52 25 68L26 77C28 88 47 103 54 105C59 107 73 100 82 92Q88 87 91 80Q102 79 101 66Q101 59 94 61L82 26L42 25Z', skin, ink, 1.8) +
        path('M24 56Q40 51 48 35Q64 48 86 52L92 61Q91 86 79 93Q92 86 96 61L77 27L35 25Z', '#d47a60') +
        path('M93 70Q98 62 99 68Q97 73 94 75L96 71Z', '#a7494b') +
        path('M38 92Q54 108 77 94Q63 105 55 105Q48 103 38 92', '#ef996e') +
        oval(37, 76, 14, 7, 'url(#blush)') + oval(78, 76, 16, 8, 'url(#blush)') +
        eye(true, eyes) + eye(false, eyes) +
        path('M52 67Q52 72 49 77Q51 80 56 78Q51 78 53 73', '#cc6a55') +
        line('M51 74L50 76', '#fffce1', 1) +
        line('M53 79L54 79M72 76L74 76M32 76L34 76', '#ffedcd', .84) +
        bead(78, 80, 1, '#803339') + lips(mouth) + glasses(glint);
}

function plum(x, y, size) {
    const petals = Array.from({length: 5}, (_, i) => group(`rotate(${i * 72})`,
        path('M0 0C-9 -6 -3 -12 0 -9C4 -12 8 -5 0 0', coat, '#b35131', .74) +
        path('M0 0L-1 -5L0 -3L1 -5Z', '#ef7351'))).join('');
    return group(`translate(${x} ${y}) scale(${size})`,
        petals + bead(0, 0, 2.45, silk) + bead(-.4, -.4, 1.15, '#fff3a2'));
}

function jacket(lift) {
    return group(`translate(0 ${lift})`,
        path('M4 165L7 143Q8 130 23 126L44 118L48 89H84L86 111Q91 118 109 121Q120 124 123 143L125 165', skin, ink, 2.2) +
        path('M47 95L83 86L83 94Q64 103 57 112L47 109Z', '#a84245') +
        path('M45 107Q56 116 85 102L87 114L99 123L85 165H20L30 126L43 116Z', silk, ink, 1.6) +
        path('M46 111Q51 114 56 113L56 122L62 112L78 108L66 118L81 115L70 122L51 127Z', '#761332') +
        path('M38 131Q54 140 70 132Q47 147 32 139M42 146Q59 154 73 145Q64 159 38 151', '#b91d3c') +
        line('M45 107Q49 111 56 112L57 118L60 112Q68 112 85 103M57 118Q77 122 82 137', gold, 1.5) +
        line('M52 119Q48 116 50 115Q52 114 55 118Q63 115 64 118Q64 121 60 119L55 118L52 119', '#ffdf86', 1.3) +
        bead(57, 118, 2.45, '#742439') + bead(57, 118, 1.8, gold) +
        path('M4 165L7 139Q9 129 25 125L43 116Q32 132 29 165M64 165L87 113Q97 118 107 120Q119 122 121 135L125 165', coat, ink, 2.1) +
        path('M9 138Q15 125 35 125L32 130L23 133L26 136L13 145L20 137Z M97 120Q118 119 120 135L111 129L116 135Q108 130 103 131L93 128', '#fffce7') +
        path('M24 165L26 148L17 159L21 151L9 163M103 134Q109 148 105 165H116L110 149L119 157L112 144', '#a94e57') +
        path('M39 117L45 112L34 148L34 165L19 140L28 134L23 131ZM60 166L87 109L103 122L94 128L102 134Z', coat, '#752839', 1.65) +
        path('M87 111L99 121L92 128L101 134L71 155L81 144L93 133L88 128L93 121Z M42 117L28 130L32 133L23 140L31 152L29 141L36 134L33 131Z', '#fffae0') +
        line('M63 164L95 134L90 128M29 135L23 140L33 163', '#cf7d5e', 1) +
        path('M83 146Q89 133 102 132Q95 139 83 146M91 141Q100 138 102 142Q99 147 91 141', jade, '#7b362f', .8) +
        plum(87, 141, .7) + bead(94, 146, 2.5, gold));
}

function backHair(wave) {
    return group(`rotate(${wave} 64 59)`,
        path('M15 49Q8 74 9 92L6 104L13 98Q11 107 20 112L16 104Q23 115 39 113L37 109Q56 116 75 110Q98 117 115 102L106 104Q118 95 117 81L113 89C122 76 117 49 103 31L53 20Z', bob, ink, 2.45) +
        path('M22 51L42 52L80 49L111 69L102 93L108 92L93 108L84 107L86 110L35 107L36 111Q19 107 20 83', '#291324') +
        line('M9 98Q13 88 15 74M17 104Q26 114 36 112M88 112Q97 112 108 106M110 100L114 94', '#ffbb73', 1.15));
}

function fringe(wave) {
    return path('M13 76C5 43 23 7 51 9C67 -1 101 10 110 35Q121 60 109 78L101 66L94 58C69 48 53 40 48 28Q43 48 23 55L24 75Z', bob, ink, 2.2) +
        path('M45 24Q58 47 93 55Q83 51 68 39Q85 49 103 48Q72 38 59 23Q68 41 80 44Q63 41 45 24M42 31Q39 49 23 52L25 44Q32 42 42 31', copper) +
        path('M51 12C62 3 98 9 107 35Q98 25 93 26L98 31L91 27L79 25L84 28L69 25L61 21L66 27Q53 23 51 12M46 12Q18 19 18 42Q28 29 45 28L39 26L45 23Z', '#6a2124') +
        path('M22 33Q26 21 41 18L36 22L46 19L39 26L30 28L34 24ZM59 18Q71 12 86 19L80 19L85 24L76 21L77 24L68 20L70 23Z', '#dd7950') +
        path('M29 27L39 22L34 26L37 25L31 29M62 18L71 16L69 18L75 20L67 19Z', '#ffb976') +
        line('M14 54Q19 12 51 10Q75 -1 99 23M65 11Q46 12 46 28', '#ffca84', 1.45) +
        line('M28 34Q31 20 43 15M48 26Q47 9 33 12M58 25Q73 39 91 42M51 20Q63 33 80 34', '#e88f5a', .72) +
        path('M54 23C48 40 33 48 16 53Q38 52 54 23M49 22C45 42 69 44 75 50Q64 40 60 40Q71 43 88 45Q60 37 49 22', '#4b1b25') +
        group(`rotate(${wave} 22 49)`,
            path('M25 35C23 51 17 64 23 83Q25 95 39 107Q18 104 18 92L17 102C10 84 9 53 25 35', bob, ink, 1.6) +
            path('M20 50Q15 70 19 82L16 79Q18 92 25 97Q9 85 16 54', '#a74434') +
            line('M12 86Q7 44 37 34M21 57Q15 91 35 102', '#ffae65', 1.1) +
            path('M22 47Q19 66 27 81Q20 76 22 47', '#5a1d27')) +
        group(`rotate(${-wave} 97 48)`,
            path('M81 22Q112 31 115 60Q119 92 100 104L105 95Q98 107 82 111C95 98 101 80 98 63Q96 51 79 46Q95 50 101 58Q100 39 81 22', bob, ink, 1.6) +
            path('M90 29Q113 44 108 68L104 50L104 56L100 44L101 48L95 40ZM107 68Q107 96 87 108L99 97L96 98Q105 82 107 68', '#df7750') +
            line('M102 39Q127 79 102 101M97 46Q110 72 98 88', '#ffb869', 1) +
            path('M89 46C111 77 80 85 83 104C78 87 102 76 89 46', '#561c24') +
            line('M92 49Q101 71 87 87', '#d96345', .82));
}

function jewelry(angle, glint) {
    return group(`rotate(${angle} 95 79)`,
        bead(95, 79, 3.6, '#773333') + bead(95, 79, 2.85, gold) +
        line('M95 81V86', gold, 1.5) + path('M95 84L101 91L95 101L89 91Z', jade, gold, 1.7) +
        line('M92 90L94 88', '#ffffca', 1.2) + spark(92, 89, glint));
}

export function portrait(phase, eyes, mouth) {
    const t = phase * Math.PI * 2;
    const breath = Math.sin(t);
    const sway = Math.sin(t - .95);
    const angle = `translate(${sway} ${breath * 1.3}) rotate(${-2 + sway * 2.1} 60 83)`;
    return defs + group(angle, backHair(Math.sin(t - 1.8) * 1.4)) +
        jacket(.9 * breath) +
        group(angle,
            face(eyes, mouth, Math.cos(t)) + fringe(2.5 * Math.sin(t - 1.75)) +
            jewelry(5 + 9 * Math.sin(t * 2 - .7), 1.7 + 1.3 * Math.cos(t * 2)) +
            line('M89 31L106 45M87 36L100 46', ink, 4) + line('M89 31L106 45M87 36L100 46', gold, 2.1) +
            plum(99, 38, .77) + spark(98, 36, 2.3 + breath));
}
