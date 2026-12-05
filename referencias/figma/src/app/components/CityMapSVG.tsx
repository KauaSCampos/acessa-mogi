import { establishments, getScoreColor } from '../data/mockData';

interface CityMapSVGProps {
  selectedId: string | null;
  onSelect: (id: string) => void;
  filterCategory: string;
}

function PinMarker({
  x, y, score, label, isSelected, onClick,
}: {
  x: number; y: number; score: number; label: string; isSelected: boolean; onClick: () => void;
}) {
  const color = getScoreColor(score);
  const scale = isSelected ? 1.25 : 1;
  return (
    <g
      transform={`translate(${x},${y}) scale(${scale})`}
      onClick={onClick}
      style={{ cursor: 'pointer', transformOrigin: `${x}px ${y}px` }}
      role="button"
      aria-label={`${label}, score ${score}`}
    >
      {isSelected && (
        <circle cx="0" cy="-10" r="22" fill={color} opacity="0.18" />
      )}
      {/* Pin body */}
      <path
        d="M0,-30 C-11,-30 -19,-22 -19,-12 C-19,2 0,14 0,14 C0,14 19,2 19,-12 C19,-22 11,-30 0,-30Z"
        fill={color}
        stroke="#FFFFFF"
        strokeWidth="2.5"
        filter={isSelected ? 'drop-shadow(0 3px 6px rgba(0,0,0,0.35))' : 'drop-shadow(0 2px 4px rgba(0,0,0,0.25))'}
      />
      {/* Score text */}
      <text
        x="0"
        y="-8"
        textAnchor="middle"
        fill="#FFFFFF"
        fontSize="9"
        fontWeight="bold"
        fontFamily="Roboto, sans-serif"
        style={{ pointerEvents: 'none' }}
      >
        {score}
      </text>
    </g>
  );
}

function UserLocationMarker({ x, y }: { x: number; y: number }) {
  return (
    <g transform={`translate(${x},${y})`}>
      <circle cx="0" cy="0" r="18" fill="#1A73E8" opacity="0.15">
        <animate attributeName="r" values="14;22;14" dur="2s" repeatCount="indefinite" />
        <animate attributeName="opacity" values="0.2;0.05;0.2" dur="2s" repeatCount="indefinite" />
      </circle>
      <circle cx="0" cy="0" r="10" fill="#1A73E8" opacity="0.3" />
      <circle cx="0" cy="0" r="7" fill="#1A73E8" stroke="#FFFFFF" strokeWidth="2.5" />
    </g>
  );
}

export function CityMapSVG({ selectedId, onSelect, filterCategory }: CityMapSVGProps) {
  const visible = filterCategory === 'all'
    ? establishments
    : establishments.filter((e) => e.category === filterCategory);

  return (
    <svg
      viewBox="0 0 390 310"
      xmlns="http://www.w3.org/2000/svg"
      style={{ width: '100%', height: '100%', display: 'block' }}
      role="img"
      aria-label="Mapa interativo de Mogi das Cruzes com pontos de acessibilidade"
    >
      {/* Base land */}
      <rect width="390" height="310" fill="#E8EAE6" />

      {/* Building blocks — NW */}
      <rect x="0" y="0" width="98" height="78" fill="#D4D0CB" rx="2" />
      <rect x="5" y="5" width="40" height="35" fill="#CBC8C3" rx="1" />
      <rect x="50" y="5" width="43" height="35" fill="#D0CCC7" rx="1" />
      <rect x="5" y="45" width="88" height="28" fill="#CDCAC5" rx="1" />

      {/* Building blocks — NE */}
      <rect x="108" y="0" width="86" height="78" fill="#CBCAC5" rx="2" />
      <rect x="113" y="5" width="35" height="35" fill="#D0CCC7" rx="1" />
      <rect x="153" y="5" width="36" height="35" fill="#C8C5C0" rx="1" />
      <rect x="113" y="45" width="76" height="28" fill="#CCC9C4" rx="1" />

      {/* Building blocks — NNE */}
      <rect x="210" y="0" width="82" height="38" fill="#D4D0CB" rx="2" />
      <rect x="215" y="5" width="72" height="28" fill="#CECBC6" rx="1" />

      {/* Building blocks — NNE2 */}
      <rect x="210" y="44" width="82" height="30" fill="#CCC9C4" rx="2" />

      {/* Building blocks — far NE */}
      <rect x="302" y="0" width="88" height="78" fill="#D0CCC7" rx="2" />
      <rect x="307" y="5" width="38" height="35" fill="#CBCAC5" rx="1" />
      <rect x="350" y="5" width="35" height="35" fill="#D0CCC7" rx="1" />
      <rect x="307" y="45" width="78" height="28" fill="#CEC9C4" rx="1" />

      {/* Park — west */}
      <rect x="0" y="145" width="82" height="58" fill="#C8D8B4" rx="4" />
      <rect x="8" y="152" width="20" height="20" fill="#B8CC9F" rx="3" />
      <rect x="32" y="152" width="20" height="20" fill="#B8CC9F" rx="3" />
      <rect x="56" y="152" width="20" height="20" fill="#B8CC9F" rx="3" />
      <rect x="20" y="175" width="20" height="20" fill="#B8CC9F" rx="3" />
      <rect x="44" y="175" width="20" height="20" fill="#B8CC9F" rx="3" />
      <text x="41" y="214" fill="#5D8A4F" fontSize="9" textAnchor="middle" fontFamily="Roboto, sans-serif" fontWeight="500">Pq. das Paineiras</text>

      {/* Park label background */}
      <rect x="8" y="206" width="66" height="14" fill="#C8D8B4" rx="2" />
      <text x="41" y="217" fill="#3D6B33" fontSize="8" textAnchor="middle" fontFamily="Roboto, sans-serif" fontWeight="600">Parque</text>

      {/* Blocks — center-right */}
      <rect x="210" y="145" width="82" height="56" fill="#D4D0CB" rx="2" />
      <rect x="215" y="150" width="36" height="46" fill="#CFCBC6" rx="1" />
      <rect x="256" y="150" width="31" height="46" fill="#CBCAC5" rx="1" />

      {/* Blocks — far right */}
      <rect x="302" y="145" width="88" height="56" fill="#CBCAC5" rx="2" />
      <rect x="307" y="150" width="78" height="46" fill="#CEC9C4" rx="1" />

      {/* Blocks — center bottom left */}
      <rect x="108" y="217" width="86" height="58" fill="#CFCCC7" rx="2" />
      <rect x="113" y="222" width="76" height="48" fill="#CBCAC5" rx="1" />

      {/* Blocks — center bottom right */}
      <rect x="210" y="217" width="82" height="58" fill="#D0CCC7" rx="2" />
      <rect x="302" y="217" width="88" height="58" fill="#CBCAC5" rx="2" />

      {/* River at bottom */}
      <path d="M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268" stroke="#ACD4E4" strokeWidth="32" fill="none" strokeLinecap="round" />
      <path d="M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268" stroke="#B8DDE8" strokeWidth="26" fill="none" strokeLinecap="round" />
      <path d="M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268" stroke="#C4E5ED" strokeWidth="18" fill="none" strokeLinecap="round" />
      <text x="195" y="288" fill="#5B9EB5" fontSize="9" textAnchor="middle" fontFamily="Roboto, sans-serif" fontWeight="500">Rio Tietê</text>

      {/* ── ROADS ── */}
      {/* Main horizontal avenue (Av. Cândido Xavier) */}
      <rect x="0" y="129" width="390" height="14" fill="#FFFFFF" />
      <rect x="0" y="133" width="390" height="2" fill="#E8E8E8" />
      <text x="195" y="140" fill="#9AA0A6" fontSize="7.5" textAnchor="middle" fontFamily="Roboto, sans-serif">
        Av. Cândido Xavier de Almeida e Souza
      </text>

      {/* Secondary horizontal — top */}
      <rect x="0" y="80" width="390" height="8" fill="#F0EFED" />

      {/* Secondary horizontal — bottom */}
      <rect x="0" y="207" width="390" height="8" fill="#F0EFED" />

      {/* Main vertical road */}
      <rect x="196" y="0" width="14" height="310" fill="#FFFFFF" />
      <rect x="200" y="0" width="2" height="310" fill="#E8E8E8" />

      {/* Secondary vertical — left */}
      <rect x="100" y="0" width="8" height="310" fill="#F0EFED" />

      {/* Secondary vertical — right */}
      <rect x="296" y="0" width="8" height="310" fill="#F0EFED" />

      {/* Road intersection marks */}
      <circle cx="203" cy="136" r="5" fill="#E8E8E8" />
      <circle cx="104" cy="136" r="4" fill="#EEEEED" />
      <circle cx="300" cy="136" r="4" fill="#EEEEED" />

      {/* Road labels */}
      <text x="50" y="77" fill="#9AA0A6" fontSize="7" textAnchor="middle" fontFamily="Roboto, sans-serif">R. Voluntários da Pátria</text>
      <text x="50" y="218" fill="#9AA0A6" fontSize="7" textAnchor="middle" fontFamily="Roboto, sans-serif">R. José Bonifácio</text>
      <text x="105" y="125" fill="#9AA0A6" fontSize="7" textAnchor="middle" fontFamily="Roboto, sans-serif" transform="rotate(-90,105,110)">R. Ten. Marcelino</text>

      {/* Establishment markers */}
      {visible.map((est) => (
        <PinMarker
          key={est.id}
          x={est.mapPos.x}
          y={est.mapPos.y}
          score={est.score}
          label={est.name}
          isSelected={selectedId === est.id}
          onClick={() => onSelect(est.id)}
        />
      ))}

      {/* User location */}
      <UserLocationMarker x={203} y={136} />

      {/* Scale indicator */}
      <rect x="14" y="290" width="50" height="2" fill="#9AA0A6" />
      <rect x="14" y="288" width="2" height="6" fill="#9AA0A6" />
      <rect x="62" y="288" width="2" height="6" fill="#9AA0A6" />
      <text x="38" y="302" fill="#9AA0A6" fontSize="7.5" textAnchor="middle" fontFamily="Roboto, sans-serif">200 m</text>
    </svg>
  );
}
