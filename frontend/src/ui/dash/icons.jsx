import React from 'react';

// One outline icon family: 24px grid, 1.75 stroke, inherits the text color. Always decorative.
const paths = {
  moon: <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z" />,
  store: <><path d="M4 10v9a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-9" /><path d="M3 8l2-4h14l2 4a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0Z" /><path d="M10 20v-5h4v5" /></>,
  map: <><path d="M9 4 3 6.5v13L9 17l6 3 6-2.500v-13L15 7 9 4Z" /><path d="M9 4v13M15 7v13" /></>,
  receipt: <><path d="M6 3h12v18l-3-2-3 2-3-2-3 2V3Z" /><path d="M9.500 8h5M9.500 12h5" /></>,
  bike: <><circle cx="6" cy="16.500" r="3.500" /><circle cx="18" cy="16.500" r="3.500" /><path d="M6 16.500 9.500 9h5l3.500 7.500M9.500 9 12 16.500 14.500 9M14.500 9V6H17M8 9h3" /></>,
  bag: <><path d="M5 8h14l1 12H4L5 8Z" /><path d="M9 10V7a3 3 0 0 1 6 0v3" /></>,
  back: <path d="m14.500 5-7 7 7 7" />,
  check: <path d="m5 12.500 4.500 4.500L19 7.500" />
};

export default function Icon({ name, size = 20 }) {
  return (
    <svg className="icon" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      {paths[name]}
    </svg>
  );
}
