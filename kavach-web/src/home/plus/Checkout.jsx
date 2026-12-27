import { useEffect, useRef, useState } from 'react';
import { checkPage, PLANS, WAYS } from '../../../shared/plus.js';
import { Icon, Verdict } from '../../dashboard/ui.jsx';
import { startPlus } from '../../plus.js';

// The demo checkout. Kavach looks at the page and the receiver before the button works, the way
// it should be everywhere.
export default function Checkout({ plan, onClose }) {
  const dialog = useRef(null);
  const [way, setWay] = useState(WAYS[0]);
  const [fake, setFake] = useState(false);
  const [step, setStep] = useState('ask'); // then 'wait' and 'done'
  const [receipt, setReceipt] = useState(null);
  const { name, price } = PLANS[plan];
  const page = checkPage(fake ? 'fake' : 'real');
  const bad = page.verdict === 'danger';

  useEffect(() => {
    const el = dialog.current;
    el.showModal();
    return () => el.close();
  }, []);
  useEffect(() => {
    if (step !== 'wait') return undefined;
    const timer = setTimeout(() => { setReceipt(startPlus(plan)); setStep('done'); }, 1700);
    return () => clearTimeout(timer);
  }, [step, plan]);

  return (
    <dialog ref={dialog} className="kv-dialog pay" aria-labelledby="pay-title" onCancel={(event) => { event.preventDefault(); onClose(); }} onPointerDown={(event) => event.target === dialog.current && onClose()}>
      <div className="kv-dialog__body">
        <button type="button" className="icon-button kv-dialog__close" aria-label="Close" onClick={onClose}><Icon name="close" /></button>
        <p className="pay__demo">Demo. No real money.</p>

        {step === 'ask' && (
          <>
            <h2 id="pay-title">Rs {price}</h2>
            <p className="muted">Kavach {name}, one month</p>

            <div className={`pay__check ${bad ? 'bad' : ''}`} role="status">
              <Verdict verdict={page.verdict} size={44} />
              <div>
                <strong>{bad ? 'Fake payment page' : 'No red flags'}</strong>
                <span>{page.host}</span>
                <span>{bad ? 'Not Khalti. Do not pay here.' : 'Paid to Kavach (demo)'}</span>
              </div>
            </div>
            <label className="pay__switch"><input type="checkbox" checked={fake} onChange={(event) => setFake(event.target.checked)} /> Show me a fake page</label>

            <fieldset className="pay__ways" disabled={bad}>
              <legend>Pay with a demo</legend>
              {WAYS.map((one) => <label key={one}><input type="radio" name="way" checked={way === one} onChange={() => setWay(one)} /><span>{one}</span></label>)}
            </fieldset>

            <button type="button" className="button wide" disabled={bad} onClick={() => setStep('wait')}>{bad ? 'Blocked by Kavach' : `Pay Rs ${price} (demo)`}</button>
            <p className="pay__note">We never ask for a card number, PIN or OTP.</p>
          </>
        )}

        {step === 'wait' && (
          <div className="pay__wait" role="status">
            <svg viewBox="0 0 100 100" aria-hidden="true"><circle cx="50" cy="50" r="42" /><circle cx="50" cy="50" r="42" className="run" /></svg>
            <h2 id="pay-title">Checking</h2>
            <p className="muted">Demo {way.toLowerCase()}, nothing is charged</p>
          </div>
        )}

        {step === 'done' && (
          <div className="pay__done" role="status">
            <Verdict verdict="clear" size={64} />
            <h2 id="pay-title">Plus demo is on</h2>
            <dl>
              <div><dt>Receipt</dt><dd>{receipt.number}</dd></div>
              <div><dt>Plan</dt><dd>{name}, Rs {price}</dd></div>
              <div><dt>Paid with</dt><dd>Demo {way.toLowerCase()}</dd></div>
              <div><dt>Charged</dt><dd>Rs 0</dd></div>
            </dl>
            <button type="button" className="button wide" onClick={onClose}>Done</button>
          </div>
        )}
      </div>
    </dialog>
  );
}
