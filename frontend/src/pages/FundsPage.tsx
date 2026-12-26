import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { newIdempotencyKey, post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Fund, Investor, Subscription } from '../api/types';
import { CapacityBar, ErrorMessage, Field, Loaded, MoneyField, PageHeader, Status } from '../components/ui';
import { money } from '../format';
import { useUser } from '../session';

export function FundsPage() {
  const user = useUser();
  const funds = useGet<Fund[]>('/funds');
  const profile = useGet<Investor>(user.role === 'INVESTOR' ? '/investors/me' : null);
  const [creating, setCreating] = useState(false);
  const canSubscribe = profile.data?.kycStatus === 'APPROVED';

  return (
    <>
      <PageHeader title="Funds">
        {user.role === 'FUND_MANAGER' && !creating && (
          <button type="button" className="button primary" onClick={() => setCreating(true)}>New fund</button>
        )}
      </PageHeader>
      {creating && <CreateFund onDone={() => { setCreating(false); funds.reload(); }} onCancel={() => setCreating(false)} />}
      {user.role === 'INVESTOR' && (profile.data || profile.error) && !canSubscribe && (
        <p className="notice">Compliance must approve your profile before you can subscribe. <Link to="/profile">Go to my profile</Link></p>
      )}
      <Loaded result={funds}>
        {(list) => list.length === 0 ? <p className="empty">No funds yet.</p> : (
          <div className="stack">
            {list.map((fund) => (
              <article key={fund.id} className="card">
                <div className="card-title">
                  <h2>{user.role === 'INVESTOR' ? fund.name : <Link to={`/funds/${fund.id}`}>{fund.name}</Link>}</h2>
                  <Status value={fund.status} />
                </div>
                <CapacityBar fund={fund} />
                <p className="muted num">Minimum subscription {money(fund.minTicket)}</p>
                {canSubscribe && fund.status === 'OPEN' && <Subscribe fund={fund} />}
              </article>
            ))}
          </div>
        )}
      </Loaded>
    </>
  );
}

function CreateFund({ onDone, onCancel }: { onDone: () => void; onCancel: () => void }) {
  const [name, setName] = useState('');
  const [hardCap, setHardCap] = useState('');
  const [minTicket, setMinTicket] = useState('');
  const { busy, error, run } = useAction();

  function submit(event: FormEvent) {
    event.preventDefault();
    run(async () => {
      await post('/funds', { name, hardCap: Number(hardCap), minTicket: Number(minTicket) });
      onDone();
    });
  }

  return (
    <form className="card" onSubmit={submit}>
      <h2>New fund</h2>
      <Field label="Name" required maxLength={200} value={name} onChange={(e) => setName(e.target.value)} />
      <div className="columns">
        <MoneyField label="Hard cap (USD)" value={hardCap} onChange={setHardCap} />
        <MoneyField label="Minimum subscription (USD)" value={minTicket} onChange={setMinTicket} />
      </div>
      <p className="muted">The fund starts as a draft that only you can see. The amounts cannot be changed later.</p>
      <ErrorMessage error={error} />
      <div className="actions">
        <button className="button primary" disabled={busy}>Create draft</button>
        <button type="button" className="button" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  );
}

function Subscribe({ fund }: { fund: Fund }) {
  const [amount, setAmount] = useState('');
  const [submitted, setSubmitted] = useState<Subscription>();
  // The key belongs to one intention: pressing the button again after a timeout reuses it, so the
  // server recognises the retry. A different amount is a new intention and gets a new key.
  const attempt = useRef<{ amount: string; key: string }>(undefined);
  const { busy, error, run } = useAction();

  function submit(event: FormEvent) {
    event.preventDefault();
    if (attempt.current?.amount !== amount) attempt.current = { amount, key: newIdempotencyKey() };
    const { key } = attempt.current;
    run(async () => {
      const result = await post<{ subscription: Subscription }>(
        '/subscriptions', { fundId: fund.id, amount: Number(amount) }, { 'Idempotency-Key': key });
      attempt.current = undefined;
      setAmount('');
      setSubmitted(result.subscription);
    });
  }

  return (
    <form className="inline-form" onSubmit={submit}>
      <MoneyField label="Amount (USD)" min={fund.minTicket} value={amount} onChange={setAmount} />
      <button className="button primary" disabled={busy}>Subscribe</button>
      <ErrorMessage error={error} />
      {submitted && (
        <p role="status">Request for {money(submitted.requestedAmount)} sent. <Link to={`/subscriptions/${submitted.id}`}>Track it</Link></p>
      )}
    </form>
  );
}
