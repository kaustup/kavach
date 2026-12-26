import { GUARD } from '../brand.jsx';
import './art.css';

/* Card artwork. Every scene is drawn in the card's own 428 x 573 box, so it scales with the card.
   Loops are paused at a good-looking frame and run while the card is hovered or focused. */

function Scene({ children }) {
  return (
    <svg className="art" viewBox="0 0 428 573" preserveAspectRatio="xMidYMid slice" aria-hidden="true" focusable="false">
      {children}
    </svg>
  );
}

/** The guard with its check drawn, centred on x, y. */
function Badge({ x, y, size, className = '', tone = 'ink', mark = 'on-ink' }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${size / 84})`}>
      <g className={className}>
        <path d={GUARD} transform="translate(-50 -50)" className={`${tone} rounded`} />
        <path d="M-20 0-6 14 20-14" className={`check ${mark}`} />
      </g>
    </g>
  );
}

function Cross({ x, y, size, className = '' }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${size / 84})`}>
      <g className={className}>
        <circle r="42" className="coral" />
        <path d="M-14-14 14 14M14-14-14 14" className="check on-light" />
      </g>
    </g>
  );
}

/** A fake KYC text, caught. */
export function ScanArt() {
  return (
    <Scene>
      <rect x="44" y="196" width="460" height="460" rx="34" className="paper" />
      <circle cx="98" cy="250" r="26" className="soft" />
      <rect x="138" y="232" width="150" height="14" rx="7" className="ink" />
      <rect x="138" y="256" width="92" height="12" rx="6" className="soft" />
      <path d="M100 300h360v196H128a28 28 0 0 1-28-28Z" className="mist" />
      <text x="126" y="346" className="t-ink" fontSize="25">Your KYC has expired.</text>
      <text x="126" y="380" className="t-ink" fontSize="25">Update it today or your</text>
      <text x="126" y="414" className="t-ink" fontSize="25">account is blocked:</text>
      <rect x="116" y="432" width="226" height="42" rx="12" className="coral" />
      <text x="130" y="461" className="t-ink t-bold" fontSize="25">wallet-kyc.top</text>
      <Cross x={342} y={430} size={60} className="loop pop pick-a" />
    </Scene>
  );
}

/** An unknown caller, with reports. */
export function CallArt() {
  return (
    <Scene>
      {[232, 186].map((r) => <circle key={r} cx="214" cy="424" r={r} className="slot" />)}
      <g transform="translate(214 424)">
        <g className="loop ring-phone">
          <rect x="-104" y="-204" width="208" height="420" rx="40" className="paper" />
          <rect x="-34" y="-186" width="68" height="16" rx="8" className="ink" />
          <circle cy="-92" r="44" className="sky" />
          <circle cy="-104" r="15" className="ink" />
          <path d="M-26-66a26 26 0 0 1 52 0Z" className="ink" />
          <text y="-12" className="t-ink t-bold" fontSize="28" textAnchor="middle">Unknown</text>
          <text y="20" className="t-ink" fontSize="19" textAnchor="middle">+977 98••••••••</text>
          <circle cx="-46" cy="92" r="30" className="coral" />
          <circle cx="46" cy="92" r="30" className="deep" />
          <path d="M-58 92h24M34 92h24" className="check on-light" />
        </g>
      </g>
      <g transform="translate(290 262) rotate(8)">
        <g className="loop pop pick-b">
          <rect x="-96" y="-28" width="192" height="56" rx="28" className="butter" />
          <text y="8" className="t-ink t-bold" fontSize="24" textAnchor="middle">Reported 3×</text>
        </g>
      </g>
    </Scene>
  );
}

/** A complaint, written up. */
export function ReportArt() {
  return (
    <Scene>
      <g transform="rotate(5 214 420)"><rect x="82" y="206" width="288" height="460" rx="28" className="sky" /></g>
      <g transform="rotate(-3 214 420)">
        <rect x="66" y="204" width="288" height="460" rx="28" className="ink" />
        <text x="98" y="262" className="t-paper t-bold" fontSize="34">Complaint</text>
        {[[98, 300, 210], [98, 330, 176], [98, 382, 224], [98, 412, 204], [98, 442, 224], [98, 472, 130]].map(([x, y, w], i) => (
          <rect key={i} x={x} y={y} width={w} height="13" rx="6.500" className="lamp" />
        ))}
        <rect x="98" y="512" width="150" height="40" rx="20" className="sky" />
        <text x="173" y="539" className="t-ink t-bold" fontSize="20" textAnchor="middle">Ready to send</text>
      </g>
      <Badge x={344} y={486} size={112} tone="deep" mark="on-light" className="loop dial-badge" />
    </Scene>
  );
}

const habits = ['Password not leaked', 'Two-step login on', 'SMS access checked'];

/** The safety checklist ticking itself off. */
export function SafetyArt() {
  return (
    <Scene>
      <g transform="translate(252 420)">
        <g className="loop rotor">
          {[0, 120, 240].map((a) => <rect key={a} x="-46" y="-232" width="92" height="232" rx="46" transform={`rotate(${a})`} className="deep" />)}
          <circle r="76" className="deep" />
        </g>
      </g>
      <g transform="rotate(-5 214 400)">
        {habits.map((habit, i) => (
          <g key={habit} transform={`translate(38 ${246 + i * 100})`}>
            <rect width="460" height="84" rx="26" className="paper" />
            <circle cx="46" cy="42" r="25" className="mist" />
            <g transform="translate(46 42)">
              <g className={`loop pop pick-${'abc'[i]}`}>
                <circle r="25" className="sky" />
                <path d="M-10 1-3 8 11-7" className="check thin on-light" />
              </g>
            </g>
            <text x="88" y="52" className="t-ink t-bold" fontSize="28">{habit}</text>
          </g>
        ))}
      </g>
    </Scene>
  );
}

const scams = ['Your KYC expired', 'You won a prize', 'Send me the OTP', 'Easy money at home'];

/** The kinds of scam the checker knows, on a reel. */
export function KnownArt() {
  return (
    <Scene>
      <clipPath id="features-reel"><path d="M24 330 a18 18 0 0 1 18-18 H440 V380 H42 a18 18 0 0 1-18-18Z" /></clipPath>
      <rect x="48" y="196" width="460" height="460" rx="28" className="ink" />
      <g className="t-quiet" fontSize="28">
        <text x="76" y="250">“Parcel is on hold”</text>
        <text x="76" y="292">“Pay a small fee”</text>
        <text x="76" y="424">“Install this app”</text>
        <text x="76" y="466">“This is the police”</text>
        <text x="76" y="508">“I need money now”</text>
      </g>
      <g clipPath="url(#features-reel)">
        <rect x="24" y="312" width="420" height="68" className="sky" />
        <g className="loop reel">
          {[...scams, scams[0]].map((scam, i) => <text key={i} x="46" y={356 + i * 68} className="t-ink t-bold" fontSize="32">“{scam}”</text>)}
        </g>
      </g>
    </Scene>
  );
}
