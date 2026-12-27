import { useEffect, useRef } from 'react';
import { Icon } from './dashboard/ui.jsx';
import { Guard } from './home/brand.jsx';

// A sign-in link that belongs to the Kavach app was opened in a browser. One tap takes it
// there.
export default function OpenApp({ link, onClose }) {
  const dialog = useRef(null);
  useEffect(() => {
    const el = dialog.current;
    el.showModal();
    return () => el.close();
  }, []);

  return (
    <dialog ref={dialog} className="kv-dialog" aria-labelledby="open-app" onCancel={(event) => { event.preventDefault(); onClose(); }}>
      <div className="kv-dialog__body">
        <button type="button" className="icon-button kv-dialog__close" aria-label="Close" onClick={onClose}><Icon name="close" /></button>
        <span className="kv-dialog__guard"><Guard mood="hop" /></span>
        <h2 id="open-app">Back to the app</h2>
        <p className="muted">Finish logging in in the Kavach app on this phone.</p>
        <a className="button wide open-app" href={link}>Open Kavach</a>
      </div>
    </dialog>
  );
}
