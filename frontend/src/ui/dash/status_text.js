const STATUSES = {
  PLACED: ['Placed', 'active'],
  ACCEPTED: ['Accepted', 'active'],
  PREPARING: ['Preparing', 'active'],
  READY: ['Ready for pickup', 'active'],
  PICKED_UP: ['On its way', 'active'],
  DELIVERED: ['Delivered', 'success'],
  REFUNDED: ['Refunded', 'neutral'],
  CANCELLED: ['Cancelled', 'neutral'],
  REJECTED: ['Rejected', 'danger'],
  OPEN: ['Open', 'success'],
  PAUSED: ['Paused', 'neutral'],
  CLOSED: ['Closed', 'neutral'],
  OFFERED: ['New offer', 'active'],
  IDLE: ['Available', 'success'],
  OFFLINE: ['Off duty', 'neutral'],
  ASSIGNED: ['Heading to pickup', 'active'],
  CARRYING: ['Delivering', 'active']
};

export function statusLabel(status) {
  if (STATUSES[status]) return STATUSES[status][0];
  const text = String(status ?? 'Unknown').replaceAll('_', ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export const statusTone = (status) => STATUSES[status]?.[1] ?? 'neutral';

const ACTIVE = ['PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'PICKED_UP'];
export const isActiveOrder = (order) => ACTIVE.includes(order.status);

// Shorten generated UUIDs for people; keep the complete value in a title attribute.
export const displayId = (id) => /^[0-9a-f]{8}-[0-9a-f-]{27}$/i.test(String(id)) ? String(id).slice(0, 8) : String(id);

const ROLES = {
  CUSTOMER: 'Customer', COURIER: 'Courier', RESTAURANT_STAFF: 'Restaurant staff', PLATFORM_OPERATOR: 'Operator'
};
export const roleLabel = (role) => ROLES[role] ?? statusLabel(role);
