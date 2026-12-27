import { APP_FILE, Guard, Shield } from '../brand.jsx';
import ShieldField from './ShieldField.jsx';

export default function App({ auth }) {
  return (
    <section className="final" aria-labelledby="cta-title">
      <ShieldField />
      <div className="content">
        <p className="note">Free for everyone.<br />Set it up for your parents too.</p>
        <h2 id="cta-title">
          <span>Think before you tap. </span>
          <span>Put your <Guard mood="hop" /> shield up.</span>
        </h2>
        <button type="button" className="cta-button" onClick={() => (auth.signedIn ? auth.dashboard() : auth.signup())}>
          <Shield size={26} />
          {auth.signedIn ? 'Open dashboard' : 'Create an account'}
        </button>
        <a className="plans" href={APP_FILE} download>Download the Android app</a>
        <a className="plans" href="/try">Try it without an account</a>
      </div>
    </section>
  );
}
