import { useState } from 'react';
import './warn.css';
import { sendReports } from './lib.js';

/** Reports a checked link to everyone on Kavach, after showing exactly what is sent. */
export default function Warn({ subjects }) {
  const [step, setStep] = useState('idle'); // idle, asking, sending, done
  const [error, setError] = useState('');
  if (!subjects?.length) return null;
  if (step === 'done') return <p className="warn-others" role="status"><b>Reported. Thank you.</b> Others are warned once enough people report the same thing.</p>;
  if (step === 'idle') return <p className="warn-others"><button type="button" onClick={() => setStep('asking')}>Report to other Kavach users</button></p>;

  const send = async () => {
    setStep('sending');
    setError('');
    try {
      await sendReports(subjects);
      setStep('done');
    } catch (problem) {
      setError(problem.message);
      setStep('asking');
    }
  };
  return (
    <div className="warn-others">
      <p><b>Is this a scam?</b> {subjects.map((s) => s.value.replaceAll('.', '[.]')).join(', ')}</p>
      <p>Kavach sends a scrambled code of this address. Not your message and not your name.</p>
      {error && <p role="alert">{error}</p>}
      <p>
        <button type="button" disabled={step === 'sending'} onClick={send}>{step === 'sending' ? 'Sending' : 'Yes, report it'}</button>{' '}
        <button type="button" className="plain" onClick={() => setStep('idle')}>Cancel</button>
      </p>
    </div>
  );
}
