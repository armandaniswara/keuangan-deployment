<template>
  <svg viewBox="0 0 620 440" aria-hidden="true" fill="none" class="pointer-events-none">
    <defs>
      <linearGradient id="slate" x1="0" y1="1" x2="1" y2="0">
        <stop stop-color="#405881"/><stop offset="1" stop-color="#182B4D"/>
      </linearGradient>
      <linearGradient id="pearl" x1="0" y1="0" x2=".95" y2=".85">
        <stop stop-color="#F8F9FA"/><stop offset=".46" stop-color="#DCE3EF"/><stop offset="1" stop-color="#9FABC0"/>
      </linearGradient>
      <linearGradient id="chip" x1="0" y1="0" x2="1" y2=".7">
        <stop stop-color="#9FABC0"/><stop offset=".55" stop-color="#F8F9FA"/><stop offset="1" stop-color="#B3BCCD"/>
      </linearGradient>
      <filter id="lift" x="-.35" y="-.4" width="1.75" height="2">
        <feDropShadow dx="3" dy="22" stdDeviation="18" flood-color="#102442" flood-opacity=".34"/>
      </filter>
      <clipPath id="edge"><rect width="344" height="215" rx="20"/></clipPath>
      <path id="spark" fill="#F8F9FA" d="M0-17C2-4 4-2 15 0 4 2 2 4 0 17-2 4-4 2-15 0-4-2-2-4 0-17"/>
    </defs>
    <g transform="translate(214 40) rotate(13)" filter="url(#lift)">
      <rect width="344" height="215" rx="20" fill="url(#slate)" stroke="#9FABC0"/>
      <g clip-path="url(#edge)" stroke="#B3BCCD" stroke-opacity=".26">
        <circle v-for="n in 26" :key="n" cx="166" cy="-36" :r="n * 6"/>
      </g>
      <circle cx="282" cy="38" r="16" fill="#9FABC0"/>
      <circle cx="302" cy="38" r="16" fill="#EBEDF1" fill-opacity=".84"/>
    </g>
    <g transform="translate(67 171) rotate(-14)" filter="url(#lift)">
      <rect width="344" height="215" rx="20" fill="url(#pearl)" stroke="#FFF" stroke-width="1.5"/>
      <g clip-path="url(#edge)" stroke="#F8F9FA" stroke-opacity=".68">
        <ellipse v-for="n in 34" :key="n" :cx="385 - n * 2.8" cy="228" :rx="85 + n * 2" :ry="80 + n * 4.5" transform="rotate(25 315 170)"/>
      </g>
      <g transform="translate(27 30) skewX(-12)" fill="#405881">
        <rect width="7" height="11" y="13" rx="2"/>
        <rect width="7" height="18" x="10" y="6" rx="2"/>
        <rect width="7" height="25" x="20" rx="2"/>
      </g>
      <g transform="translate(27 85)" stroke="#75849B">
        <rect width="44" height="33" rx="6" fill="url(#chip)"/>
        <path d="M0 11h14l4-4V0M0 22h14l4 4v7M44 11H30l-4-4V0M44 22H30l-4 4v7M14 11v11M30 11v11"/>
      </g>
      <path stroke="#405881" stroke-width="2.5" stroke-linecap="round" d="M299 28q4 6 0 12m5-15q6 9 0 18m5-21q8 12 0 24m5-27q10 15 0 30"/>
      <g fill="#405881" transform="translate(31 168)">
        <g v-for="group in 3" :key="group" :transform="'translate(' + (group-1)*60 + ' 0)'">
          <circle v-for="n in 4" :key="n" :cx="(n-1)*11" r="3.5"/>
        </g>
        <text x="180" y="6" font-size="18" font-weight="600" letter-spacing="3">2026</text>
      </g>
    </g>
    <use href="#spark" transform="translate(92 91) scale(.8)"/>
    <use href="#spark" transform="translate(115 67) scale(.4)"/>
    <use href="#spark" transform="translate(499 330)"/>
    <use href="#spark" transform="translate(528 304) scale(.44)"/>
  </svg>
</template>
