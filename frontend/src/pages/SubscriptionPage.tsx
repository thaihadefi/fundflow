import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, Fund, Subscription, SubscriptionStatus } from '../api/types';
import { CapacityBar, ConfirmButton, ErrorMessage, History, Loaded, ModalButton, MoneyField, PageHeader, ReasonButton } from '../components/ui';
import { money, when } from '../format';
import { useUser } from '../session';

/** Who moves next. A status that is missing here is an end. */
const NEXT: Partial<Record<SubscriptionStatus, string>> = {
  SUBMITTED: 'Compliance checks the request',
  CHANGES_REQUESTED: 'The investor updates the request',
  COMPLIANCE_APPROVED: 'The fund manager decides',
};

/** One subscription, for all three roles. */
export function SubscriptionPage() {
  const { id } = useParams();
  const subscription = useGet<Subscription>(`/subscriptions/${id}`);
  const activity = useGet<Activity[]>(`/subscriptions/${id}/activity`);
  const fund = useGet<Fund>(subscription.data ? `/funds/${subscription.data.fundId}` : null);
  const isInvestor = useUser().role === 'INVESTOR';
  const { busy, error, run } = useAction();

  const act = (action: string, body?: object) => run(async () => {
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
          <PageHeader title={isInvestor ? s.fundName : s.investorName} back={{ to: '/subscriptions', label: 'subscriptions' }} status={s.status}>
            {/* A new version is a new decision, so nothing typed for the old one stays. */}
            <Actions key={s.version} subscription={s} fund={fund.data} busy={busy} act={act} />
          </PageHeader>
          <ErrorMessage error={error} />
          {s.status === 'CHANGES_REQUESTED' && <p className="notice waiting">Changes requested: {s.reason}</p>}
          <div className="split">
            <section className="card">
              <h2>Request</h2>
              <dl className="rows">
                <div><dt>Fund</dt><dd>{isInvestor ? s.fundName : <Link to={`/funds/${s.fundId}`}>{s.fundName}</Link>}</dd></div>
                {!isInvestor && <div><dt>Investor</dt><dd>{s.investorName}</dd></div>}
                <div><dt>Requested</dt><dd className="num">{money(s.requestedAmount, s.currency)}</dd></div>
                {s.acceptedAmount !== null && (
                  <div><dt>{s.status === 'VOIDED' ? 'Accepted, then voided' : 'Accepted'}</dt><dd className="num">{money(s.acceptedAmount, s.currency)}</dd></div>
                )}
                <div><dt>Sent</dt><dd>{when(s.createdAt)}</dd></div>
                {NEXT[s.status] && <div><dt>Next step</dt><dd>{NEXT[s.status]}</dd></div>}
                {s.reason && s.status !== 'CHANGES_REQUESTED' && <div><dt>Reason</dt><dd>{s.reason}</dd></div>}
                {fund.data && <div><dt>Fund capacity</dt><dd className="wide"><CapacityBar fund={fund.data} /></dd></div>}
              </dl>
            </section>
            <div className="stack">
              <History result={activity} />
              <Link className="small" to="/help#statuses">What does each status mean?</Link>
            </div>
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
  act: (action: string, body?: object) => void;
}

/** What the current user may do now, if anything. The server checks the role and the status again. */
function Actions({ subscription: s, fund, busy, act }: ActionsProps) {
  const { role } = useUser();
  // Tells the server which state of the request this decision is about.
  const { version } = s;
  const fundIsOpen = fund?.status === 'OPEN'; // a closed fund takes no new or changed money

  if (role === 'INVESTOR') {
    return (
      <>
        {NEXT[s.status] && (
          <ConfirmButton label="Withdraw" title="Withdraw this request?" disabled={busy} onConfirm={() => act('cancel')}
            text={`Your request for ${money(s.requestedAmount, s.currency)} in ${s.fundName} will be cancelled. To take part later, you need to send a new one.`} />
        )}
        {s.status === 'CHANGES_REQUESTED' && fundIsOpen && (
          <AmountButton currency={s.currency} label="Update request" submitLabel="Send again" busy={busy} amount={s.requestedAmount} min={fund?.minTicket}
            text="Compliance checks the request again after you send it." onSubmit={(amount) => act('resubmit', { version, amount })} />
        )}
      </>
    );
  }
  if (s.status === 'CHANGES_REQUESTED') {
    return fundIsOpen && <button type="button" className="button" disabled={busy} onClick={() => act('remind')}>Send reminder</button>;
  }
  if (role === 'COMPLIANCE' && s.status === 'SUBMITTED') {
    return (
      <>
        <RefuseButtons busy={busy} fundIsOpen={fundIsOpen} version={version} act={act} />
        <button type="button" className="button primary" disabled={busy} onClick={() => act('approve', { version })}>Approve</button>
      </>
    );
  }
  if (role === 'FUND_MANAGER' && s.status === 'COMPLIANCE_APPROVED') {
    return (
      <>
        <RefuseButtons busy={busy} fundIsOpen={fundIsOpen} version={version} act={act} />
        {fundIsOpen && <AmountButton currency={s.currency} label="Accept" busy={busy} amount={s.requestedAmount} max={s.requestedAmount} previewIn={fund}
          text={`${s.investorName} requested ${money(s.requestedAmount, s.currency)}. You may accept less.`}
          onSubmit={(amount) => act('accept', { version, amount })} />}
      </>
    );
  }
  if (role === 'FUND_MANAGER' && s.status === 'ACCEPTED' && fundIsOpen) {
    return (
      <ReasonButton label="Void acceptance" title="Void this acceptance?" danger disabled={busy} onSubmit={(reason) => act('void', { reason })}
        text="The capacity becomes free again, and the ledger keeps both entries. This is possible until the fund closes." />
    );
  }
  return null;
}

function RefuseButtons({ busy, fundIsOpen, version, act }: { busy: boolean; fundIsOpen: boolean; version: number; act: ActionsProps['act'] }) {
  return (
    <>
      <ReasonButton label="Reject" title="Reject this request?" danger disabled={busy} onSubmit={(reason) => act('reject', { version, reason })}
        text="A rejection is final. If the investor can fix the problem, request changes instead." />
      {fundIsOpen && <ReasonButton label="Request changes" title="Request changes" disabled={busy} onSubmit={(reason) => act('request-changes', { version, reason })}
        text="The investor receives your reason by email and can send the request again." />}
    </>
  );
}

/** Asks for an amount. With `previewIn`, the bar shows what accepting it would do to that fund. */
function AmountButton({ currency, label, submitLabel = label, text, amount: initial, min, max, previewIn, busy, onSubmit }: {
  currency: Fund['currency']; label: string; submitLabel?: string; text: string; amount: number; min?: number; max?: number; previewIn?: Fund;
  busy: boolean; onSubmit: (amount: number) => void;
}) {
  const [amount, setAmount] = useState(String(initial));

  function submit(event: FormEvent, close: () => void) {
    event.preventDefault();
    close();
    onSubmit(Number(amount));
  }

  return (
    <ModalButton label={label} title={`${label}${previewIn ? ' subscription' : ''}`} className="button primary" disabled={busy}>
      {(close) => (
        <form className="modal-body" onSubmit={(e) => submit(e, close)}>
          <p>{text}</p>
          <MoneyField currency={currency} label="Amount" min={min} max={max} value={amount} onChange={setAmount} />
          {previewIn && <CapacityBar fund={previewIn} adding={Number(amount)} />}
          <div className="actions">
            <button type="button" className="button" onClick={close}>Cancel</button>
            <button className="button primary">{submitLabel}</button>
          </div>
        </form>
      )}
    </ModalButton>
  );
}
