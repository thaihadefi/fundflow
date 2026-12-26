import type { ReactNode } from 'react';

const PATHS = {
  back: <path d="M13 8H3M7 4L3 8l4 4" />,
  close: <path d="M4 4l8 8M12 4l-8 8" />,
  search: <><circle cx="7" cy="7" r="4" /><path d="M10 10l3.5 3.5" /></>,
  file: <path d="M4 2h5l3 3v9H4zM9 2v3h3" />,
  download: <path d="M8 2v8M5 7l3 3 3-3M3 13h10" />,
  eye: <><path d="M1.5 8C3 5 5.3 3.5 8 3.5S13 5 14.5 8C13 11 10.7 12.5 8 12.5S3 11 1.5 8z" /><circle cx="8" cy="8" r="2" /></>,
  eyeOff: <><path d="M1.5 8C3 5 5.3 3.5 8 3.5S13 5 14.5 8C13 11 10.7 12.5 8 12.5S3 11 1.5 8z" /><path d="M3 13L13 3" /></>,
} satisfies Record<string, ReactNode>;

export function Icon({ name }: { name: keyof typeof PATHS }) {
  return (
    <svg className="icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {PATHS[name]}
    </svg>
  );
}

/** Two letters f that share one crossbar, for Fund and Flow. The same drawing is the tab icon in index.html. */
export function Brand() {
  return (
    <span className="brand">
      <svg viewBox="0 0 26 26" fill="none" stroke="currentColor" strokeWidth="3.6" aria-hidden="true">
        <path d="M7 25V8.5C7 5 8.8 3 12.5 3M17 25V8.5C17 5 18.8 3 22.5 3M2 12.5h21" />
      </svg>
      FundFlow
    </span>
  );
}
