import { useRef, useState, type FormEvent, type RefObject } from 'react';
import { Link } from 'react-router';
import { ApiError, newIdempotencyKey, post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import { currencies, type Currency, type Fund, type FundStatus, type Investor, type Subscription } from '../api/types';
import { CapacityBar, Empty, ErrorMessage, Field, Loaded, ModalButton, MoneyField, PageHeader, SearchBox, SelectField, Status, StatusFilter } from '../components/ui';
import { money } from '../format';
import { useUser } from '../session';

const STATUSES: FundStatus[] = ['DRAFT', 'OPEN', 'CLOSED'];

/**
 * The request being sent to each fund, by fund id. The key belongs to one intention: pressing the button
 * again after a timeout reuses it, so the server recognises the retry. A different amount is a new
 * intention and gets a new key.
 */
type Attempts = Record<string, { amount: number; key: string } | undefined>;

export function FundsPage() {
  const { role } = useUser();
  const isInvestor = role === 'INVESTOR';
  const funds = useGet<Fund[]>('/funds');
  const profile = useGet<Investor>(isInvestor ? '/investors/me' : null);
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState<FundStatus | ''>('');
  const [sent, setSent] = useState<Subscription>();
  // Kept here and not in the row, because a search can hide the row before the retry.
  const attempts = useRef<Attempts>({});
  const canSubscribe = profile.data?.kycStatus === 'APPROVED';
  const noProfileYet = profile.error instanceof ApiError && profile.error.status === 404;

  return (
    <>
      <PageHeader title="Funds">{role === 'FUND_MANAGER' && <CreateFund onCreated={funds.reload} />}</PageHeader>
      {!noProfileYet && <ErrorMessage error={profile.error} onRetry={profile.reload} />}
      {isInvestor && (profile.data || noProfileYet) && !canSubscribe && (
        <p className="notice">Compliance must approve your profile before you can subscribe. <Link to="/profile">Go to my profile</Link></p>
      )}
      {sent && (
        <p className="notice" role="status">
          Your request for {money(sent.requestedAmount, sent.currency)} in {sent.fundName} was sent. <Link to={`/subscriptions/${sent.id}`}>Track it</Link>
        </p>
      )}
      <div className="toolbar">
        <SearchBox label="Search fund" value={search} onChange={setSearch} />
        <StatusFilter options={isInvestor ? STATUSES.slice(1) : STATUSES} value={status} onChange={setStatus} />
      </div>
      <Loaded result={funds}>
        {(all) => {
          const shown = all.filter((f) => (status === '' || f.status === status) && f.name.toLowerCase().includes(search.trim().toLowerCase()));
          return (
            <div className="card">
              {shown.length === 0 ? <Empty>{all.length === 0 ? 'No funds yet.' : 'No fund matches the search and filter.'}</Empty> : (
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>Fund</th><th>Status</th><th className="right wide-only">Minimum</th><th>Committed</th>
                        {isInvestor && <th><span className="sr-only">Subscribe</span></th>}
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((fund) => (
                        <tr key={fund.id}>
                          <td>{isInvestor ? <span className="name">{fund.name}</span> : <Link className="name" to={`/funds/${fund.id}`}>{fund.name}</Link>}</td>
                          <td><Status value={fund.status} /></td>
                          <td className="right num wide-only">{money(fund.minTicket, fund.currency)}</td>
                          <td className="bar-cell"><CapacityBar fund={fund} amounts="short" /></td>
                          {isInvestor && <td className="right">{canSubscribe && fund.status === 'OPEN' && <Subscribe fund={fund} attempts={attempts} onSent={setSent} />}</td>}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              <p className="table-foot">{shown.length === all.length ? `${all.length} in total` : `${shown.length} of ${all.length}`}</p>
            </div>
          );
        }}
      </Loaded>
    </>
  );
}

function CreateFund({ onCreated }: { onCreated: () => void }) {
  const [name, setName] = useState('');
  const [currency, setCurrency] = useState<Currency>('USD');
  const [hardCap, setHardCap] = useState('');
  const [minTicket, setMinTicket] = useState('');
  const { busy, error, run } = useAction();

  function submit(event: FormEvent, close: () => void) {
    event.preventDefault();
    run(async () => {
      await post('/funds', { name, currency, hardCap: Number(hardCap), minTicket: Number(minTicket) });
      close();
      setName('');
      setHardCap('');
      setCurrency('USD');
      setMinTicket('');
      onCreated();
    });
  }

  return (
    <ModalButton label="New fund" className="button primary" busy={busy}>
      {(close) => (
        <form className="modal-body" onSubmit={(e) => submit(e, close)}>
          <p>The fund starts as a draft that only you can see. The currency and amounts cannot be changed later.</p>
          <Field label="Name" required maxLength={200} value={name} onChange={(e) => setName(e.target.value)} />
          <SelectField label="Currency" value={currency} onChange={(e) => setCurrency(e.target.value as Currency)}>
            {currencies.map(code => <option key={code}>{code}</option>)}
          </SelectField>
          <div className="columns">
            <MoneyField currency={currency} label="Hard cap" value={hardCap} onChange={setHardCap} />
            <MoneyField currency={currency} label="Minimum subscription" value={minTicket} onChange={setMinTicket} />
          </div>
          <ErrorMessage error={error} />
          <div className="actions">
            <button type="button" className="button" disabled={busy} onClick={close}>Cancel</button>
            <button className="button primary" disabled={busy}>Create draft</button>
          </div>
        </form>
      )}
    </ModalButton>
  );
}

function Subscribe({ fund, attempts, onSent }: { fund: Fund; attempts: RefObject<Attempts>; onSent: (subscription: Subscription) => void }) {
  const [amount, setAmount] = useState('');
  const { busy, error, run } = useAction();

  function submit(event: FormEvent, close: () => void) {
    event.preventDefault();
    const value = Number(amount);
    const last = attempts.current[fund.id];
    const attempt = last?.amount === value ? last : { amount: value, key: newIdempotencyKey() };
    attempts.current[fund.id] = attempt;
    run(async () => {
      const result = await post<{ subscription: Subscription }>(
        '/subscriptions', { fundId: fund.id, amount: value }, { 'Idempotency-Key': attempt.key });
      attempts.current[fund.id] = undefined;
      setAmount('');
      close();
      onSent(result.subscription);
    });
  }

  return (
    <ModalButton label="Subscribe" title={`Subscribe to ${fund.name}`} busy={busy}>
      {(close) => (
        <form className="modal-body" onSubmit={(e) => submit(e, close)}>
          <p>Compliance checks your request first. Then the fund manager accepts all of it, part of it, or refuses it.</p>
          <MoneyField currency={fund.currency} label="Amount" min={fund.minTicket} note={`At least ${money(fund.minTicket, fund.currency)}`} value={amount} onChange={setAmount} />
          <ErrorMessage error={error} />
          <div className="actions">
            <button type="button" className="button" disabled={busy} onClick={close}>Cancel</button>
            <button className="button primary" disabled={busy}>Send request</button>
          </div>
        </form>
      )}
    </ModalButton>
  );
}
