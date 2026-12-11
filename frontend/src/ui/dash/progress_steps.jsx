import React from 'react';
import Icon from './icons';
import './progress_steps.css';

const ORDER_STEPS = ['Placed', 'Preparing', 'Ready', 'On its way', 'Delivered'];
const ORDER_POSITION = { PLACED: 0, ACCEPTED: 1, PREPARING: 1, READY: 2, PICKED_UP: 3, DELIVERED: 4 };

export function ProgressSteps({ label, steps, current }) {
  return (
    <ol className="progress-steps" aria-label={label}>
      {steps.map((step, index) => (
        <li key={step} className={index < current ? 'is-done' : index === current ? 'is-current' : ''}
          aria-current={index === current ? 'step' : undefined}>
          <span className="progress-dot">{index < current && <Icon name="check" size={12} />}</span>
          <span className="progress-label">{step}</span>
        </li>
      ))}
    </ol>
  );
}

export function OrderProgress({ status }) {
  return <ProgressSteps label="Order progress" steps={ORDER_STEPS} current={ORDER_POSITION[status] ?? 0} />;
}
