import { GUARD } from '../brand.jsx';

/* Still drawings for the three smaller cards, each in a 360 x 240 box. */

function Scene({ children }) {
  return <svg className="art" viewBox="0 0 360 240" aria-hidden="true" focusable="false">{children}</svg>;
}

/** A result sent to family, and the answer. */
export function FamilyArt() {
  return (
    <Scene>
      <rect x="92" y="14" width="256" height="92" rx="26" className="f-sky" />
      <text x="116" y="52" className="bold" fontSize="21">Is this real?</text>
      <text x="116" y="82" fontSize="18">Kavach says: be careful</text>
      <circle cx="38" cy="164" r="26" className="f-soft" />
      <circle cx="38" cy="156" r="9" className="f-ink" />
      <path d="M22 180a16 16 0 0 1 32 0Z" className="f-ink" />
      <rect x="78" y="130" width="126" height="68" rx="26" className="f-coral" />
      <text x="141" y="172" className="bold" fontSize="24" textAnchor="middle">Stop</text>
      <rect x="216" y="130" width="96" height="68" rx="26" className="f-mist" />
      <text x="264" y="172" className="bold" fontSize="24" textAnchor="middle">Go</text>
    </Scene>
  );
}

const DOTS = [[78, 20], [94, 36], [78, 52], [20, 78], [36, 94], [52, 78], [78, 78], [110, 78], [94, 94], [126, 94], [78, 110], [110, 110], [126, 126], [94, 126]];

/** A payment QR, and who it really pays. */
export function QrArt() {
  return (
    <Scene>
      <g transform="translate(12 22)">
        <rect width="162" height="162" rx="24" className="f-paper" />
        {[[20, 20], [100, 20], [20, 100]].map(([x, y]) => (
          <g key={`${x} ${y}`} transform={`translate(${x} ${y})`}>
            <rect x="4" y="4" width="34" height="34" rx="8" className="s-ink" />
            <rect x="14" y="14" width="14" height="14" rx="3" className="f-ink" />
          </g>
        ))}
        {DOTS.map(([x, y]) => <rect key={`${x} ${y}`} x={x} y={y} width="13" height="13" rx="3" className="f-ink" />)}
      </g>
      <g transform="translate(140 98)">
        <rect width="208" height="126" rx="26" className="f-ink" />
        <text x="24" y="38" className="t-quiet" fontSize="17">This QR pays</text>
        <text x="24" y="68" className="t-paper bold" fontSize="23">Tea shop</text>
        <text x="24" y="102" className="t-sky bold" fontSize="27">Rs 120</text>
      </g>
    </Scene>
  );
}

/** The guard at the edge of the screen, with its panel out. */
export function PanelArt() {
  return (
    <Scene>
      <rect x="12" y="14" width="264" height="210" rx="30" className="f-paper" />
      <rect x="32" y="34" width="224" height="58" rx="22" className="f-ink" />
      <text x="144" y="70" className="t-paper bold" fontSize="20" textAnchor="middle">Is this a scam?</text>
      {['Call family', 'I was scammed'].map((label, i) => (
        <g key={label} transform={`translate(32 ${102 + i * 54})`}>
          <rect width="224" height="46" rx="20" className={i === 0 ? 'f-sky' : 'f-mist'} />
          <text x="112" y="29" className="bold" fontSize="18" textAnchor="middle">{label}</text>
        </g>
      ))}
      <g transform="translate(270 78) scale(.84)">
        <path d={GUARD} className="f-ink guard" />
        <rect x="31" y="36" width="9" height="19" rx="4.500" className="f-sky" />
        <rect x="60" y="36" width="9" height="19" rx="4.500" className="f-sky" />
      </g>
    </Scene>
  );
}
