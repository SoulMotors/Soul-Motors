// Placeholder local para piezas sin imagen o con URL que falla al cargar.
// Es un SVG embebido (data-URI), así no depende de la red ni de ningún asset externo.
export const PLACEHOLDER_PIEZA =
  'data:image/svg+xml;utf8,' +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="160" height="160" viewBox="0 0 160 160">
      <rect width="160" height="160" rx="12" fill="#2a2a2a"/>
      <g fill="none" stroke="#E67E22" stroke-width="5" stroke-linecap="round" stroke-linejoin="round">
        <rect x="44" y="50" width="72" height="56" rx="8"/>
        <circle cx="66" cy="70" r="7"/>
        <path d="M48 98l20-18 14 12 16-16 14 14"/>
      </g>
      <text x="80" y="134" text-anchor="middle" font-family="sans-serif" font-size="13" fill="#9a9a9a">Sin imagen</text>
    </svg>`
  )

// Handler reutilizable para <img @error>: cae al placeholder una sola vez.
export function usarPlaceholderSiFalla(evento) {
  const img = evento?.target
  if (img && img.src !== PLACEHOLDER_PIEZA) {
    img.src = PLACEHOLDER_PIEZA
  }
}
