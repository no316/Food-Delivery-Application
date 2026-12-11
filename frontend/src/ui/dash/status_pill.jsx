import React from 'react';
import { statusLabel, statusTone } from './status_text';

export default function StatusPill({ status }) {
  return <span className={`status-pill tone-${statusTone(status)}`}>{statusLabel(status)}</span>;
}
