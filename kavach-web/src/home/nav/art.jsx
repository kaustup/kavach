/* Small tiles for the features menu. Each one moves when its row is hovered or focused. */

function Tile({ kind, children }) {
  return (
    <svg className={`art art-${kind}`} width="48" height="48" viewBox="0 0 48 48" aria-hidden="true">
      <rect className="art-tile" width="48" height="48" rx="15" />
      {children}
    </svg>
  );
}

export function MessageArt() {
  return (
    <Tile kind="message">
      <g className="art-move">
        <path className="art-box" d="M17 12h14a6 6 0 0 1 6 6v7a6 6 0 0 1-6 6h-7l-7 6v-6a6 6 0 0 1-6-6v-7a6 6 0 0 1 6-6Z" />
        <path className="art-line" d="m18.500 21.500 4 4 7-8" />
      </g>
    </Tile>
  );
}

export function PhoneArt() {
  return (
    <Tile kind="phone">
      <g className="art-move">
        <rect className="art-box" x="15" y="9" width="18" height="30" rx="6" />
        <path className="art-line" d="M21.500 33.500h5" />
      </g>
    </Tile>
  );
}

export function ReportArt() {
  return (
    <Tile kind="report">
      <g className="art-move">
        <rect className="art-box" x="13" y="10" width="22" height="28" rx="6" />
        <path className="art-line" d="M19 19h10M19 25h10M19 31h5" />
      </g>
    </Tile>
  );
}

export function SafetyArt() {
  return (
    <Tile kind="safety">
      <g className="art-move">
        <path className="art-box" d="M24 10c3.500 2.600 7.300 3.800 11.500 3.800V24c0 7.200-4.600 12.300-11.500 14.500C17.100 36.300 12.500 31.200 12.500 24V13.800c4.200 0 8-1.200 11.500-3.800Z" />
        <path className="art-line" d="m18.500 23.500 4 4 7-8" />
      </g>
    </Tile>
  );
}
