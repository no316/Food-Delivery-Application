import React, { useEffect, useRef, useState } from 'react';
import './confirm_button.css';

// Two-step button for actions that cannot be undone. Focus starts on the safe choice,
// and Escape or the safe choice returns focus to the original button.
export default function ConfirmButton({
  question, confirmLabel, cancelLabel, onConfirm, disabled = false, children, ...buttonProps
}) {
  const [confirming, setConfirming] = useState(false);
  const trigger = useRef(null);
  const safeChoice = useRef(null);
  const restoreFocus = useRef(false);

  useEffect(() => {
    if (confirming) safeChoice.current?.focus();
    else if (restoreFocus.current) trigger.current?.focus();
    restoreFocus.current = false;
  }, [confirming]);

  const close = () => {
    restoreFocus.current = true;
    setConfirming(false);
  };

  if (!confirming) {
    return <button {...buttonProps} ref={trigger} type="button" disabled={disabled}
      onClick={() => setConfirming(true)}>{children}</button>;
  }

  return (
    <div className="confirm-action" role="group" aria-label={question}
      onKeyDown={(event) => { if (event.key === 'Escape') close(); }}>
      <p>{question}</p>
      <div className="confirm-action-buttons">
        <button className="danger-button" type="button" disabled={disabled}
          onClick={() => { close(); onConfirm(); }}>{confirmLabel}</button>
        <button ref={safeChoice} className="secondary-button" type="button" onClick={close}>{cancelLabel}</button>
      </div>
    </div>
  );
}
