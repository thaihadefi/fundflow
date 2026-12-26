import { useId, type InputHTMLAttributes, type ReactNode } from 'react';
import type { Activity, Fund } from '../api/types';
import { money, when, words } from '../format';

export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header className="page-header">
      <h1>{title}</h1>
      {children}
    </header>
  );
}

export function ErrorMessage({ error, onRetry }: { error?: Error; onRetry?: () => void }) {
  if (!error) return null;
  return (
    <p className="error" role="alert">
      {error.message}
      {onRetry && <button type="button" className="button small" onClick={onRetry}>Retry</button>}
    </p>
  );
}

/** Shows an error, a loading line, or the content once the data is there. */
export function Loaded<T>({ result, children }: {
  result: { data?: T; error?: Error; reload: () => void };
  children: (data: T) => ReactNode;
}) {
  if (result.data !== undefined) return children(result.data);
  if (result.error) return <ErrorMessage error={result.error} onRetry={result.reload} />;
  return <p className="muted">Loading…</p>;
}

const TONES: Record<string, string> = {
  OPEN: 'good', APPROVED: 'good', ACCEPTED: 'good',
  PENDING: 'waiting', SUBMITTED: 'waiting', COMPLIANCE_APPROVED: 'waiting', CHANGES_REQUESTED: 'waiting',
  REJECTED: 'bad', VOIDED: 'bad',
};

export function Status({ value }: { value: string }) {
  return <span className={`status ${TONES[value] ?? 'neutral'}`}>{words(value)}</span>;
}

/** Committed money against the hard cap. */
export function CapacityBar({ fund }: { fund: Fund }) {
  const percent = (fund.committedAmount / fund.hardCap) * 100;
  return (
    <div className="capacity">
      <div className="capacity-track" role="meter" aria-label={`${fund.name}: committed amount`}
        aria-valuemin={0} aria-valuemax={fund.hardCap} aria-valuenow={fund.committedAmount}
        aria-valuetext={`${money(fund.committedAmount)} of ${money(fund.hardCap)}`}>
        <div className="capacity-fill" style={{ width: `${percent}%` }} />
      </div>
      <div className="capacity-labels num">
        <span><strong>{money(fund.committedAmount)}</strong> committed</span>
        <span>{money(fund.remaining)} left</span>
        <span>Hard cap {money(fund.hardCap)}</span>
      </div>
    </div>
  );
}

export function Field({ label, note, ...input }: { label: string; note?: ReactNode } & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-describedby={note ? `${id}-note` : undefined} {...input} />
      {note && <div id={`${id}-note`} className="field-note">{note}</div>}
    </div>
  );
}

export function MoneyField(props: { label: string; value: string; onChange: (value: string) => void; note?: ReactNode; max?: number; min?: number }) {
  return (
    <Field label={props.label} note={props.note} type="number" inputMode="decimal" step="0.01" min={props.min ?? 0.01} max={props.max}
      required value={props.value} onChange={(e) => props.onChange(e.target.value)} />
  );
}

export function Timeline({ items }: { items: Activity[] }) {
  return (
    <ol className="timeline">
      {items.map((item) => (
        <li key={item.id}>
          <strong>{words(item.action)}</strong>
          <span className="muted">{words(item.actorRole)}, {item.actorEmail}</span>
          {item.note && <span>{item.note}</span>}
          <time className="muted" dateTime={item.createdAt}>{when(item.createdAt)}</time>
        </li>
      ))}
    </ol>
  );
}
