import { useState } from 'react';
import { PLANS } from '../../../shared/plus.js';
import { endPlus, usePlus } from '../../plus.js';
import Card from './Card.jsx';
import Checkout from './Checkout.jsx';

export default function App() {
  const plus = usePlus();
  const [chosen, setChosen] = useState('plus');
  const [paying, setPaying] = useState(false);
  const plan = plus && !paying ? plus.plan : chosen;
  const { name, price, line, gets } = PLANS[plan];

  return (
    <section id="plus" aria-labelledby="plus-title">
      <div className="intro">
        <h2 id="plus-title">Safety stays free</h2>
        <p>Every warning, for everyone, always. Kavach Plus only adds comfort.</p>
      </div>
      <div className="stage">
        <Card plan={name} member={plus?.plan === plan ? plus.number : null} />
        <div className="offer">
          <div className="pick" role="radiogroup" aria-label="Plan">
            {Object.entries(PLANS).map(([id, one]) => (
              <button key={id} type="button" role="radio" aria-checked={plan === id} disabled={Boolean(plus)} onClick={() => setChosen(id)}>{one.name}</button>
            ))}
          </div>
          <p className="price">Rs {price}<span> a month, planned price</span></p>
          <p className="line">{line}</p>
          <ul>{gets.map(([what, ready]) => <li key={what}><span>{what}</span><small className={ready ? 'ready' : ''}>{ready ? 'In the demo' : 'Planned'}</small></li>)}</ul>
          {plus
            ? <div className="buttons"><a className="buy" href="/dashboard">Open my report</a><button type="button" className="quiet" onClick={endPlus}>End demo</button></div>
            : <button type="button" className="buy" onClick={() => setPaying(true)}>Try the demo checkout</button>}
          <p className="small">A demo for the hackathon. No money moves and nothing is charged.</p>
        </div>
      </div>
      {paying && <Checkout plan={chosen} onClose={() => setPaying(false)} />}
    </section>
  );
}
