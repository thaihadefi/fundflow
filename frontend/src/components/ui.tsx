import { useEffect, useId, useRef, useState, type FormEvent, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type SyntheticEvent } from 'react';
import { Link } from 'react-router';
import type { Activity, Currency, Fund } from '../api/types';
import { money, shortMoney, symbols, when, words } from '../format';
import { Icon } from './icons';

/** The title of a page with its status, a way back to the list, and on the right what can be done here. */
export function PageHeader({ title, back, status, children }: {
  title: string; back?: { to: string; label: string }; status?: string; children?: ReactNode;
}) {
  return (
    <header className="page-header">
      {back && <Link className="icon-button" to={back.to} aria-label={`Back to ${back.label}`}><Icon name="back" /></Link>}
      <div className="title"><h1>{title}</h1>{status && <Status value={status} />}</div>
      {children && <div className="actions">{children}</div>}
    </header>
  );
}

/** Parts of one page. Each has its own address, so the browser's back button and links work. */
export function Tabs({ label, items }: { label: string; items: { to: string; label: string; current: boolean }[] }) {
  return (
    <nav className="tabs" aria-label={label}>
      {items.map((item) => <Link key={item.to} to={item.to} aria-current={item.current ? 'page' : undefined}>{item.label}</Link>)}
    </nav>
  );
}

export function ErrorMessage({ error, onRetry }: { error?: Error; onRetry?: () => void }) {
  if (!error) return null;
  return (
    <p className="error" role="alert">
      {error.message}
      {onRetry && <button type="button" className="button" onClick={onRetry}>Retry</button>}
    </p>
  );
}

/** Shows an error, a grey placeholder, or the content once the data is there. */
export function Loaded<T>({ result, children }: {
  result: { data?: T; error?: Error; reload: () => void };
  children: (data: T) => ReactNode;
}) {
  if (result.data !== undefined) return children(result.data);
  if (result.error) return <ErrorMessage error={result.error} onRetry={result.reload} />;
  return <div className="skeleton" role="status" aria-label="Loading" />;
}

const TONES: Record<string, string> = {
  OPEN: 'good', APPROVED: 'good', ACCEPTED: 'good',
  PENDING: 'active', SUBMITTED: 'active',
  COMPLIANCE_APPROVED: 'waiting', CHANGES_REQUESTED: 'waiting',
  REJECTED: 'bad', VOIDED: 'bad',
};

export function Status({ value }: { value: string }) {
  return <span className={`tag ${TONES[value] ?? ''}`}>{words(value)}</span>;
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="empty" role="status">{children}</p>;
}

/**
 * Committed money against the hard cap. With `adding`, it previews an acceptance: the bar grows,
 * and an amount that does not fit crosses the cap line in red. Only a preview; the server decides.
 */
export function CapacityBar({ fund, adding = 0, amounts = 'full' }: { fund: Fund; adding?: number; amounts?: 'full' | 'short' | 'none' }) {
  const format = amounts === 'short' ? shortMoney : money;
  const text = (amount: number) => format(amount, fund.currency);
  const total = fund.committedAmount + adding;
  const over = Math.round((total - fund.hardCap) * 100) / 100; // whole cents, because 0.1 + 0.2 is not exactly 0.3
  const scale = Math.max(total, fund.hardCap);
  const percent = (amount: number) => `${(amount / scale) * 100}%`;
  return (
    <div className="capacity">
      <div className="capacity-track" role="meter" aria-label={`${fund.name}: committed amount`}
        aria-valuemin={0} aria-valuemax={fund.hardCap} aria-valuenow={fund.committedAmount}
        aria-valuetext={`${money(fund.committedAmount, fund.currency)} of ${money(fund.hardCap, fund.currency)}`}>
        <div className="capacity-fill" style={{ width: percent(fund.committedAmount) }} />
        <div className="capacity-adding" style={{ left: percent(fund.committedAmount), width: percent(Math.min(adding, fund.remaining)) }} />
        {over > 0 && <div className="capacity-over" style={{ width: percent(over) }} />}
        <div className="capacity-cap" style={{ left: percent(fund.hardCap) }} />
      </div>
      {amounts !== 'none' && <div className="capacity-labels num" aria-live={adding ? 'polite' : undefined}>
        <span><strong>{text(total)}</strong> {adding > 0 ? 'if accepted, of' : 'of'} {text(fund.hardCap)}</span>
        {over > 0
          ? <span className="over">{text(over)} over the hard cap</span>
          : <span>{over === 0 ? 'Full' : `${text(-over)} left`}</span>}
      </div>}
    </div>
  );
}

type FieldProps = {
  label: string;
  note?: ReactNode;
  before?: ReactNode;
  after?: ReactNode;
} & InputHTMLAttributes<HTMLInputElement>;

/** The browser still checks each field, but we show its message under the field instead of in a pop-up. */
function useFieldCheck() {
  const [message, setMessage] = useState('');
  function onInvalid(event: FormEvent<HTMLInputElement | HTMLSelectElement>) {
    event.preventDefault(); // no pop-up
    const field = event.currentTarget;
    setMessage(field.validationMessage);
    if (field.form?.querySelector('input:invalid, select:invalid') === field) field.focus();
  }
  return { message, onInvalid, onInput: () => setMessage('') };
}

export function Field({ label, note, before, after, ...input }: FieldProps) {
  const id = useId();
  const { message, ...check } = useFieldCheck();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="input">
        {before}
        <input id={id} aria-describedby={`${id}-note`} aria-invalid={message !== ''} {...check} {...input} />
        {after}
      </div>
      <div id={`${id}-note`} className="field-note">
        {note}
        {message && <p className="field-error">{message}</p>}
      </div>
    </div>
  );
}

export function SelectField({ label, note, children, ...select }: { label: string; note?: ReactNode } & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId();
  const { message, ...check } = useFieldCheck();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="input"><select id={id} aria-describedby={`${id}-note`} aria-invalid={message !== ''} {...check} {...select}>{children}</select></div>
      <div id={`${id}-note`} className="field-note">
        {note}
        {message && <p className="field-error">{message}</p>}
      </div>
    </div>
  );
}

/** The server takes at most 13 digits before the decimal point. */
const MAX_AMOUNT = 9_999_999_999_999;

/** Repeats the amount in short form, because it is easy to miss a zero in 80000000. */
export function MoneyField(props: { currency: Currency; label: string; value: string; onChange: (value: string) => void; note?: ReactNode; max?: number; min?: number }) {
  const step = props.currency === 'VND' ? 1 : 0.01;
  return (
    <Field label={props.label} note={props.note} type="number" inputMode={step === 1 ? 'numeric' : 'decimal'} step={step} min={props.min ?? step} max={props.max ?? MAX_AMOUNT}
      required value={props.value} onChange={(e) => props.onChange(e.target.value)}
      before={<span className="before">{symbols[props.currency]}</span>}
      after={Number(props.value) >= 1000 && <span className="after">{shortMoney(Number(props.value), props.currency)}</span>} />
  );
}

export function PasswordField(props: { label: string; value: string; onChange: (value: string) => void; isNew?: boolean }) {
  const [visible, setVisible] = useState(false);
  return (
    <Field label={props.label} type={visible ? 'text' : 'password'} required maxLength={72}
      minLength={props.isNew ? 8 : undefined} note={props.isNew ? 'At least 8 characters' : undefined}
      autoComplete={props.isNew ? 'new-password' : 'current-password'}
      value={props.value} onChange={(e) => props.onChange(e.target.value)}
      after={
        <button type="button" className="icon-button" aria-label={visible ? 'Hide password' : 'Show password'} onClick={() => setVisible(!visible)}>
          <Icon name={visible ? 'eyeOff' : 'eye'} />
        </button>
      } />
  );
}

/**
 * A button that opens a modal. The content is created on opening, so an old answer never stays behind.
 * While `busy`, it cannot be closed: a request that was sent is not cancelled by hiding it.
 */
export function ModalButton({ label, title = label, className = 'button', disabled, busy = false, onClose, children }: {
  label: string; title?: string; className?: string; disabled?: boolean; busy?: boolean; onClose?: () => void;
  children: (close: () => void) => ReactNode;
}) {
  // The browser's own <dialog> keeps the focus inside and closes on Escape.
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = useState(false);
  const titleId = useId();

  function close() {
    dialog.current?.close(); // gives the focus back to the button
    setOpen(false);
    onClose?.();
  }

  /** Escape, or the back gesture on a phone, asks to close. */
  function onCancel(event: SyntheticEvent) {
    event.preventDefault();
    if (!busy) close();
  }

  /** Chrome closes a dialog on the second Escape without asking. While busy it is opened again. */
  function onClosed() {
    if (busy) dialog.current?.showModal();
    else setOpen(false);
  }

  useEffect(() => {
    if (!open) return;
    dialog.current?.showModal();
    // Start at the first field, or at the safe button when there is none, instead of at the X.
    dialog.current?.querySelector<HTMLElement>('.modal-body :is(input, button)')?.focus();
  }, [open]);

  return (
    <>
      <button type="button" className={className} disabled={disabled} onClick={() => setOpen(true)}>{label}</button>
      {open && (
        <dialog ref={dialog} className="modal" aria-labelledby={titleId} onCancel={onCancel} onClose={onClosed}>
          <header>
            <h2 id={titleId}>{title}</h2>
            <button type="button" className="icon-button" aria-label="Close" disabled={busy} onClick={close}><Icon name="close" /></button>
          </header>
          {children(close)}
        </dialog>
      )}
    </>
  );
}

/** Asks before something that cannot be undone. The safe answer has the focus. */
export function ConfirmButton({ label, title, text, disabled, onConfirm }: {
  label: string; title: string; text: string; disabled?: boolean; onConfirm: () => void;
}) {
  return (
    <ModalButton label={label} title={title} disabled={disabled}>
      {(close) => (
        <div className="modal-body">
          <p>{text}</p>
          <div className="actions">
            <button type="button" className="button" onClick={close}>Go back</button>
            <button type="button" className="button danger" onClick={() => { close(); onConfirm(); }}>{label}</button>
          </div>
        </div>
      )}
    </ModalButton>
  );
}

/** Asks for the reason of a decision. The investor will read it. */
export function ReasonButton({ label, title, text, danger, disabled, onSubmit }: {
  label: string; title: string; text: string; danger?: boolean; disabled?: boolean; onSubmit: (reason: string) => void;
}) {
  const [reason, setReason] = useState('');
  return (
    <ModalButton label={label} title={title} disabled={disabled}>
      {(close) => (
        <form className="modal-body" onSubmit={(e) => { e.preventDefault(); close(); onSubmit(reason); }}>
          <p>{text}</p>
          <Field label="Reason, shown to the investor" required maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          <div className="actions">
            <button type="button" className="button" onClick={close}>Cancel</button>
            <button className={`button ${danger ? 'danger' : 'primary'}`}>{label}</button>
          </div>
        </form>
      )}
    </ModalButton>
  );
}

export function SearchBox({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return (
    <div className="input">
      <Icon name="search" />
      <input type="search" aria-label={label} placeholder={label} value={value} onChange={(e) => onChange(e.target.value)} />
    </div>
  );
}

/** Chooses which status a list shows; an empty value means all of them. */
export function StatusFilter<T extends string>({ options, value, onChange }: { options: readonly T[]; value: T | ''; onChange: (value: T | '') => void }) {
  return (
    <div className="input">
      <select aria-label="Status" value={value} onChange={(e) => onChange(e.target.value as T | '')}>
        <option value="">All statuses</option>
        {options.map((option) => <option key={option} value={option}>{words(option)}</option>)}
      </select>
    </div>
  );
}

export function History({ result }: { result: { data?: Activity[]; error?: Error; reload: () => void } }) {
  return (
    <section className="card">
      <h2>History</h2>
      <Loaded result={result}>
        {(items) => (
          <ol className="timeline">
            {items.map((item) => (
              <li key={item.id}>
                <div><strong>{words(item.action)}</strong><time className="muted" dateTime={item.createdAt}>{when(item.createdAt)}</time></div>
                <span className="muted">{words(item.actorRole)}, {item.actorEmail}</span>
                {item.note && <span>“{item.note}”</span>}
              </li>
            ))}
          </ol>
        )}
      </Loaded>
    </section>
  );
}
