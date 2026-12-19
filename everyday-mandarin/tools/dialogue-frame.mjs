const pigments = `<defs>
    <linearGradient id="lacquer" x2="0" y2="1">
        <stop stop-color="#10333b" stop-opacity=".96"/>
        <stop offset=".46" stop-color="#0b1c2a" stop-opacity=".95"/>
        <stop offset="1" stop-color="#0b1824" stop-opacity=".98"/>
    </linearGradient>
    <linearGradient id="wire">
        <stop stop-color="#ffce7e"/>
        <stop offset=".18" stop-color="#769e87"/>
        <stop offset=".55" stop-color="#467377"/>
        <stop offset=".87" stop-color="#88ba9c"/>
        <stop offset="1" stop-color="#ffe4a3"/>
    </linearGradient>
    <linearGradient id="moon" x2="0" y2="1">
        <stop stop-color="#6fc8b5"/>
        <stop offset=".52" stop-color="#287579"/>
        <stop offset="1" stop-color="#123340"/>
    </linearGradient>
</defs>`;

const filigree = `<path d="M22 3H9v4H6v5H3v9 M6 7v3h3V7Z" stroke="#f1c885" stroke-width=".66" fill="none"/>
    <path d="M7 3 3 7V3Z" fill="#edb665"/>
`;

const jewel = `<path d="M5 25 7.3 34 5 43 2.7 34Z" fill="#164548" stroke="#d6b16c" stroke-width=".6"/>
    <path d="M5 30 6.2 34 5 38 3.8 34Z" fill="#72edd1"/>`;

const hills = `<g fill="#4aabab">
    <path opacity=".095" d="M3 42 13 47 20 41 32 51 39 48 52 57 59 56 77 65H8L3 60Z"/>
    <path opacity=".14" d="M3 43 17 51 22 48 43 61 53 60 65 65H8L3 60Z"/>
    <path opacity=".24" d="M3 48 16 54 21 54 39 65H8L3 60Z"/>
    <path opacity=".3" d="M3 54 15 61 27 65H8L3 60Z"/>
    <path opacity=".22" fill="none" stroke="#e9b86a" stroke-width=".6" d="M4 48 16 54 21 54 31 60M4 54 15 61"/>
</g>`;

const moonGate = `<circle cx="219" cy="33" r="31" fill="url(#moon)"/>
    <g fill="none" stroke="#ffda8b">
        <circle cx="219" cy="33" r="31" stroke-width=".85"/>
        <circle cx="219" cy="33" r="28.8" stroke-width=".4"/>
        <path stroke-width=".75" d="M199 42H188q-4 0-4 3t4 3h7q2 0 2-1.6t-2-1.6h-6m-7 6h12M247 26h6m-12-3h8q3 0 3-2t-3-2h-4"/>
    </g>
    <path fill="#fff1ba" d="M186 18q0 4 3 4-3 0-3 4 0-4-3-4 3 0 3-4M192 8l1 2-1 2-1-2Z"/>
    <circle cx="183" cy="28" r=".65" fill="#92f5d6"/>`;

export function dialogueFrame(portrait) {
    const w = portrait ? 256 : 192;
    const edge = `M7 1H${w - 7}l6 6V60l-6 6H7l-6-6V7Z`;
    const side = `${hills}${jewel}${filigree}<g transform="translate(0 67) scale(1 -1)">${filigree}</g>`;
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${w * 3}" height="204" viewBox="0 0 ${w} 68">
        ${pigments}
        <path d="${edge}" fill="url(#lacquer)" stroke="#07111c" stroke-width="2"/>
        <path d="${edge}" fill="none" stroke="url(#wire)" stroke-width=".83"/>
        ${side}
        <g transform="translate(${w} 0) scale(-1 1)">${portrait ? hills : side}</g>
        ${portrait ? moonGate : ""}
    </svg>`;
}
