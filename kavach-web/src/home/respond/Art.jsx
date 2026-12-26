import { Shield } from '../brand.jsx';

/* Card artwork: coins, screenshots and a letter. Every drawing is 420 x 320 and is cropped by the card. */

/**
 * One coin. `k` is how far it is tipped towards you: 1 is face on, 0.34 is lying down.
 * `depth` is its thickness.
 */
function Token({ x, y, r, k = 1, depth = r * 0.24, rot = 0, tone, className = 'hop', vars }) {
  const ry = r * k;
  const mark = r * 1.08;
  return (
    <g transform={`translate(${x} ${y})`}>
      <g className={className} style={vars}>
        <g transform={`rotate(${rot})`} className={`token ${tone}`}>
          <path className="side" d={`M${-r} 0V${depth}A${r} ${ry} 0 0 0 ${r} ${depth}V0Z`} />
          <ellipse className="face" rx={r} ry={ry} />
          <g transform={`scale(1 ${k})`}>
            <circle className="well" r={r * 0.78} />
            <Shield size={mark} x={mark * -0.4} y={mark * -0.5} />
          </g>
        </g>
      </g>
    </g>
  );
}

function Art({ children }) {
  return (
    <svg className="art" viewBox="0 0 420 320" preserveAspectRatio="xMidYMax slice" aria-hidden="true">
      {children}
    </svg>
  );
}

export function MoneyArt() {
  return (
    <Art>
      <Token x={326} y={204} r={94} rot={17} tone="ink" vars={{ '--h': '54px', '--spin': '-14deg', '--d': '.1s' }} />
      <Token x={126} y={180} r={130} rot={-13} tone="sky" vars={{ '--h': '40px', '--spin': '10deg', '--d': '0s' }} />
      <Token x={244} y={284} r={74} k={0.42} rot={-5} tone="deep" vars={{ '--h': '70px', '--spin': '8deg', '--d': '.2s' }} />
    </Art>
  );
}

function Card({ x, y, w, h, rot, tone, vars, children }) {
  return (
    <g transform={`translate(${x} ${y})`}>
      <g className="hop" style={vars}>
        <g transform={`rotate(${rot})`} className={tone}>
          <rect className="side" x={-w / 2} y={-h / 2 + 12} width={w} height={h} rx="26" />
          <rect className="face" x={-w / 2} y={-h / 2} width={w} height={h} rx="26" />
          {children}
        </g>
      </g>
    </g>
  );
}

/** Three screenshots: a chat, a receipt, a picture of the caller. */
export function ProofArt() {
  return (
    <Art>
      <Card x={318} y={196} w={168} h={250} rot={11} tone="deep" vars={{ '--h': '46px', '--spin': '6deg', '--d': '.16s' }}>
        <circle cy="-50" r="34" className="well" />
        <path d="M-46 46a46 46 0 0 1 92 0Z" className="well" />
      </Card>
      <Card x={100} y={204} w={168} h={250} rot={-12} tone="ink" vars={{ '--h': '40px', '--spin': '-6deg', '--d': '.08s' }}>
        {[-84, -52, -20, 12, 44].map((y, i) => <rect key={y} x="-60" y={y} width={[74, 120, 100, 120, 60][i]} height="13" rx="6.500" className="line" />)}
      </Card>
      <Card x={210} y={190} w={184} h={270} rot={-1} tone="paper" vars={{ '--h': '30px', '--spin': '3deg', '--d': '0s' }}>
        <rect x="-70" y="-108" width="108" height="50" rx="20" className="well" />
        <rect x="-26" y="-46" width="96" height="50" rx="20" className="bubble" />
        <rect x="-70" y="16" width="122" height="50" rx="20" className="well" />
      </Card>
    </Art>
  );
}

/** The complaint on its way. */
export function SendArt() {
  return (
    <Art>
      <Card x={210} y={204} w={320} h={210} rot={-7} tone="sky" vars={{ '--h': '58px', '--spin': '5deg', '--d': '0s' }}>
        <path d="M-146-88 0 22 146-88" className="fold" />
        <Shield size={92} x="-37" y="-30" />
      </Card>
    </Art>
  );
}
