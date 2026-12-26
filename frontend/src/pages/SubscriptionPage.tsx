import { useState, type FormEvent } from 'react';
import { useParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, Fund, Subscription } from '../api/types';
import { CapacityBar, ErrorMessage, Field, Loaded, MoneyField, PageHeader, Status, Timeline } from '../components/ui';
import { money } from '../format';
import { useUser } from '../session';

export function SubscriptionPage() {
  const { id } = useParams();
  const subscription = useGet<Subscription>(`/subscriptions/${id}`);
  const activity = useGet<Activity[]>(`/subscriptions/${id}/activity`);
  const fund = useGet<Fund>(subscription.data ? `/funds/${subscription.data.fundId}` : null);
  const { busy, error, run } = useAction();

  const act = (action: string, body?: unknown) => run(async () => {
    try {
      await post(`/subscriptions/${id}/${action}`, body);
    } finally {
      // Also after a refusal: it usually means someone else changed something.
      subscription.reload();
      activity.reload();
      fund.reload();
    }
  });

  return (
    <Loaded result={subscription}>
      {(s) => (
        <>
          <PageHeader title={`${s.investorName} in ${s.fundName}`}><Status value={s.status} /></PageHeader>
          <div className="split">
            <div className="stack">
              <section className="card">
                <dl className="facts num">
                  <div><dt>Requested</dt><dd>{money(s.requestedAmount)}</dd></div>
                  <div><dt>{s.status === 'VOIDED' ? 'Accepted, then voided' : 'Accepted'}</dt><dd>{s.acceptedAmount === null ? '–' : money(s.acceptedAmount)}</dd></div>
                </dl>
                {s.reason && <p>Reason: {s.reason}</p>}
                {fund.data && <CapacityBar fund={fund.data} />}
              </section>
              <Actions key={s.status} subscription={s} fund={fund.data} busy={busy} act={act} />
              <ErrorMessage error={error} />
            </div>
            <section className="card">
              <h2>History</h2>
              <Loaded result={activity}>{(items) => <Timeline items={items} />}</Loaded>
            </section>
          </div>
        </>
      )}
    </Loaded>
  );
}

interface ActionsProps {
  subscription: Subscription;
  fund?: Fund;
  busy: boolean;
  act: (action: string, body?: unknown) => void;
}

/** What the current user may do next, if anything. */
function Actions({ subscription: s, fund, busy, act }: ActionsProps) {
  const { role } = useUser();
  const waiting = s.status === 'SUBMITTED' || s.status === 'COMPLIANCE_APPROVED';

  if (role === 'INVESTOR' && waiting) {
    return (
      <section className="card">
        <p>Your request has not been accepted yet, so you can still withdraw it.</p>
        <button type="button" className="button danger" disabled={busy}
          onClick={() => confirm('Cancel this subscription? This cannot be undone.') && act('cancel')}>
          Cancel subscription
        </button>
      </section>
    );
  }
  if (role === 'COMPLIANCE' && s.status === 'SUBMITTED') {
    return (
      <section className="card">
        <h2>Compliance decision</h2>
        <button type="button" className="button primary" disabled={busy} onClick={() => act('approve')}>Approve</button>
        <ReasonForm verb="Reject" busy={busy} onSubmit={(reason) => act('reject', { reason })} />
      </section>
    );
  }
  if (role === 'FUND_MANAGER' && s.status === 'COMPLIANCE_APPROVED') {
    return (
      <section className="card">
        <h2>Your decision</h2>
        <AcceptForm subscription={s} busy={busy} onAccept={(amount) => act('accept', { amount })} />
        <ReasonForm verb="Reject" busy={busy} onSubmit={(reason) => act('reject', { reason })} />
      </section>
    );
  }
  if (role === 'FUND_MANAGER' && s.status === 'ACCEPTED' && fund?.status === 'OPEN') {
    return (
      <section className="card">
        <h2>Accepted by mistake?</h2>
        <p className="muted">Voiding gives the capacity back. The ledger keeps both entries. This is possible until the fund closes.</p>
        <ReasonForm verb="Void acceptance" busy={busy} onSubmit={(reason) => act('void', { reason })} />
      </section>
    );
  }
  return null;
}

function AcceptForm({ subscription, busy, onAccept }: { subscription: Subscription; busy: boolean; onAccept: (amount: number) => void }) {
  const [amount, setAmount] = useState(String(subscription.requestedAmount));

  function submit(event: FormEvent) {
    event.preventDefault();
    onAccept(Number(amount));
  }

  return (
    <form className="inline-form" onSubmit={submit}>
      <MoneyField label="Amount to accept (USD)" note="You may accept less than requested." max={subscription.requestedAmount}
        value={amount} onChange={setAmount} />
      <button className="button primary" disabled={busy}>Accept</button>
    </form>
  );
}

function ReasonForm({ verb, busy, onSubmit }: { verb: string; busy: boolean; onSubmit: (reason: string) => void }) {
  const [reason, setReason] = useState('');

  function submit(event: FormEvent) {
    event.preventDefault();
    onSubmit(reason);
  }

  return (
    <form className="inline-form" onSubmit={submit}>
      <Field label="Reason, shown to the investor" required maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
      <button className="button danger" disabled={busy}>{verb}</button>
    </form>
  );
}
