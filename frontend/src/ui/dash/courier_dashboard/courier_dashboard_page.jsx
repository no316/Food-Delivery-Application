import React, { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../../../api';
import { formatPrice } from '../menu_page/menu_format';
import { useCommandLog } from '../output_console/command_log';
import { ReviewSummary } from '../reviews';
import { ProgressSteps } from '../progress_steps';
import StatusPill from '../status_pill';
import { displayId } from '../status_text';
import './courier_dashboard_page.css';

function availableActions(dashboard) {
  const status = dashboard?.assignment?.assignment.status;
  const orderStatus = dashboard?.assignment?.order.status;
  return {
    duty: Boolean(dashboard) && (dashboard.onDuty ? dashboard.state === 'IDLE' : dashboard.state === 'OFFLINE'),
    accept: dashboard?.onDuty && dashboard.state === 'IDLE' && status === 'OFFERED' && orderStatus === 'READY',
    decline: dashboard?.onDuty && dashboard.state === 'IDLE' && status === 'OFFERED',
    pickup: dashboard?.onDuty && dashboard.state === 'ASSIGNED' && status === 'ACCEPTED' && orderStatus === 'READY',
    deliver: dashboard?.onDuty && dashboard.state === 'CARRYING' && status === 'PICKED_UP' && orderStatus === 'PICKED_UP'
  };
}

const DELIVERY_STEPS = ['Accept', 'Pick up', 'Deliver'];
const DELIVERY_POSITION = { OFFERED: 0, ACCEPTED: 1, PICKED_UP: 2 };

function DeliveryCard({ assignment, onAction, busy, allowed, restaurantName }) {
  const { order } = assignment;
  const status = assignment.assignment.status;

  return (
    <article className="courier-delivery-card">
      <div className="courier-delivery-heading">
        <div>
          <h3>{restaurantName ?? `Restaurant ${displayId(order.restaurantId)}`}</h3>
          <p className="muted" title={order.id}>Order #{displayId(order.id)}</p>
        </div>
        <StatusPill status={status} />
      </div>
      <ProgressSteps label="Delivery progress" steps={DELIVERY_STEPS} current={DELIVERY_POSITION[status] ?? 0} />
      <ul>
        {order.orderLines.map((line, index) => (
          <li key={`${line.menuItemId}-${index}`}>
            {line.quantity} × {line.menuItemName || line.menuItemId} · {formatPrice(line.unitPrice)} each
          </li>
        ))}
      </ul>
      <div className="courier-delivery-actions">
        {status === 'OFFERED' && <>
          <button className="primary-button" type="button" disabled={busy || !allowed.accept}
            onClick={() => onAction('accept', order.id)}>Accept offer</button>
          <button className="secondary-button" type="button" disabled={busy || !allowed.decline}
            onClick={() => onAction('decline', order.id)}>Decline offer</button>
        </>}
        {status === 'ACCEPTED' && <button className="primary-button" type="button" disabled={busy || !allowed.pickup}
          onClick={() => onAction('pickup', order.id)}>Confirm pickup</button>}
        {status === 'PICKED_UP' && <button className="primary-button" type="button" disabled={busy || !allowed.deliver}
          onClick={() => onAction('deliver', order.id)}>Confirm delivery</button>}
      </div>
    </article>
  );
}

export default function CourierDashboard({ user, onSessionExpired }) {
  const { record } = useCommandLog();
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [unavailable, setUnavailable] = useState(false);
  const [restaurants, setRestaurants] = useState([]);
  const requestBusy = useRef(false);
  const readVersion = useRef(0);
  const actionBusy = useRef(false);
  const readFailure = useRef(null);
  const mounted = useRef(false);

  const refresh = useCallback(async (source = 'background') => {
    const background = source === 'background';
    if (background && requestBusy.current) return;
    if (actionBusy.current && !['after-success', 'reconcile'].includes(source)) return;
    const version = ++readVersion.current;
    const isCurrent = () => mounted.current && version === readVersion.current;
    requestBusy.current = true;
    // Background polling must not disable the controls every few seconds.
    if (!background) setLoading(true);
    try {
      const current = await api.courierDashboard();
      if (isCurrent()) {
        setDashboard(current);
        // Keep a rejected command's message on screen until the courier acts again.
        if (!background || readFailure.current) setError('');
        setUnavailable(false);
        readFailure.current = null;
        if (source === 'manual') record({ action: 'Refresh courier status', outcome: 'success', message: 'Courier status refreshed.' });
      }
    } catch (loadError) {
      if (isCurrent()) {
        const message = source === 'after-success'
          ? `The delivery command succeeded, but courier status could not refresh: ${loadError.message}`
          : loadError.message;
        setError(message);
        setUnavailable(true);
        const failure = `${loadError.status ?? ''}:${loadError.message}`;
        if (source !== 'background' || readFailure.current !== failure) {
          record({ action: 'Refresh courier status', outcome: 'error', message, httpStatus: loadError.status });
        }
        readFailure.current = failure;
        if (loadError.status === 401) onSessionExpired?.(source === 'after-success'
          ? 'The delivery command succeeded, but courier status could not refresh. Your session expired. Please log in again.'
          : 'Your session expired. Please log in again.');
      }
    } finally {
      if (version === readVersion.current) {
        requestBusy.current = false;
        if (mounted.current) setLoading(false);
      }
    }
  }, [onSessionExpired, record]);

  useEffect(() => {
    mounted.current = true;
    refresh();
    const timer = window.setInterval(refresh, 4000);
    return () => {
      mounted.current = false;
      window.clearInterval(timer);
    };
  }, [refresh]);

  // Names only help the courier find the pickup; deliveries work without them.
  useEffect(() => {
    let active = true;
    api.restaurants().then((items) => { if (active) setRestaurants(items); }).catch(() => {});
    return () => { active = false; };
  }, []);

  const allowed = availableActions(dashboard);
  const controlsBusy = busy || loading || unavailable;

  const runAction = async (action, orderId) => {
    if (controlsBusy || actionBusy.current || !allowed[action]) return;
    if (action !== 'duty' && dashboard.assignment?.order.id !== orderId) return;
    actionBusy.current = true;
    // Discard a background read that started before this command.
    readVersion.current += 1;
    requestBusy.current = false;
    setBusy(true);
    setError('');
    const actions = {
      duty: () => api.setCourierDuty(!dashboard.onDuty),
      accept: () => api.acceptDelivery(orderId),
      decline: () => api.declineDelivery(orderId),
      pickup: () => api.pickUpDelivery(orderId),
      deliver: () => api.deliverOrder(orderId)
    };
    const labels = {
      duty: dashboard.onDuty ? 'Go off duty' : 'Go on duty',
      accept: 'Accept delivery offer',
      decline: 'Decline delivery offer',
      pickup: 'Confirm pickup',
      deliver: 'Confirm delivery'
    };
    try {
      await actions[action]();
      if (!mounted.current) return;
      record({ action: labels[action], outcome: 'success', orderId, message: 'Delivery status updated.' });
      await refresh('after-success');
    } catch (commandError) {
      record({ action: labels[action], outcome: 'error', orderId, httpStatus: commandError.status, message: commandError.message });
      if (!mounted.current) return;
      if ([404, 409].includes(commandError.status)) await refresh('reconcile');
      if (!mounted.current) return;
      setError(commandError.message);
      if (commandError.status === 401) onSessionExpired?.('Your session expired. Please log in again.');
    } finally {
      actionBusy.current = false;
      if (mounted.current) setBusy(false);
    }
  };

  return (
    <main className="courier-dashboard">
      <div className="section-heading">
        <div>
          <h2>Courier dashboard</h2>
          <p className="muted">Offers are available only while you are on duty and idle.</p>
        </div>
        <button className={dashboard?.onDuty ? 'secondary-button' : 'primary-button'} type="button"
          disabled={controlsBusy || !allowed.duty} onClick={() => runAction('duty')}>
          {dashboard?.onDuty ? 'Go off duty' : 'Go on duty'}
        </button>
      </div>
      {loading && !dashboard && <p role="status">Loading courier status...</p>}
      {error && <p role="alert">{error}</p>}
      {dashboard && (
        <>
          <p className="courier-state" role="status">
            <span>Your status</span> <StatusPill status={dashboard.state} />
          </p>
          {dashboard.assignment ? (
            <DeliveryCard assignment={dashboard.assignment} onAction={runAction} busy={controlsBusy} allowed={allowed}
              restaurantName={restaurants.find((item) => item.id === dashboard.assignment.order.restaurantId)?.name} />
          ) : (
            <section className="courier-empty-state">
              <h3>No active delivery</h3>
              <p>{dashboard.onDuty ? 'You are waiting for an offer.' : 'Go on duty to receive delivery offers.'}</p>
            </section>
          )}
          <button className="link-button" type="button" disabled={busy || loading} onClick={() => refresh('manual')}>
            Refresh status
          </button>
        </>
      )}
      <ReviewSummary target="COURIER" targetId={user?.id} onSessionExpired={onSessionExpired} />
    </main>
  );
}
