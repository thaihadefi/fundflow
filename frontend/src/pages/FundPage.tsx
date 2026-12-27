import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { BatchResult, Fund, LedgerEntry, Reconciliation, Subscription } from '../api/types';
import { Icon } from '../components/icons';
import { SubscriptionTable } from '../components/SubscriptionTable';
import { CapacityBar, ConfirmButton, Empty, ErrorMessage, Loaded, ModalButton, PageHeader, Tabs } from '../components/ui';
import { money, when, words } from '../format';
import { useUser } from '../session';

/** The server accepts at most this many in one request. */
const MAX_BATCH = 50;

/** One fund: its capacity, its subscriptions, and the ledger that explains the committed amount. */
export function FundPage() {
  const { id } = useParams();
  const isCompliance = useUser().role === 'COMPLIANCE';
  const [params] = useSearchParams();
  const showLedger = params.get('tab') === 'ledger';
  const fund = useGet<Fund>(`/funds/${id}`);
  const { busy, error, run } = useAction();

  const act = (action: string) => run(async () => {
    try {
      await post(`/funds/${id}/${action}`);
    } finally {
      fund.reload(); // also after a refusal: it usually means someone else changed something
    }
  });

  return (
    <Loaded result={fund}>
      {(f) => (
        <>
          <PageHeader title={f.name} back={{ to: '/funds', label: 'funds' }} status={f.status}>
            {f.mine && <a className="button" href={`/api/v1/funds/${f.id}/subscriptions.csv`} download><Icon name="download" />Export CSV</a>}
            {f.mine && f.status === 'DRAFT' && (
              <button type="button" className="button primary" disabled={busy} onClick={() => act('open')}>Open fund</button>
            )}
            {f.mine && f.status === 'OPEN' && (
              <ConfirmButton label="Close fund" title={`Close ${f.name}?`} disabled={busy} onConfirm={() => act('close')}
                text="Its commitments become final. A closed fund cannot be opened again." />
            )}
          </PageHeader>
          <ErrorMessage error={error} />
          <section className="card card-body">
            <dl className="figures num">
              <div><dt>Committed</dt><dd>{money(f.committedAmount, f.currency)}</dd></div>
              <div><dt>Room left</dt><dd>{money(f.remaining, f.currency)}</dd></div>
              <div><dt>Hard cap</dt><dd>{money(f.hardCap, f.currency)}</dd></div>
              <div><dt>Minimum subscription</dt><dd>{money(f.minTicket, f.currency)}</dd></div>
            </dl>
            <CapacityBar fund={f} amounts="none" />
          </section>
          {/* Another manager sees the fund itself, but not who invests in it. */}
          {(f.mine || isCompliance) && <Details fund={f} showLedger={showLedger} onAccepted={fund.reload} />}
        </>
      )}
    </Loaded>
  );
}

function Details({ fund, showLedger, onAccepted }: { fund: Fund; showLedger: boolean; onAccepted: () => void }) {
  return (
    <>
      <Tabs label="Fund details" items={[
        { to: `/funds/${fund.id}`, label: 'Subscriptions', current: !showLedger },
        { to: `/funds/${fund.id}?tab=ledger`, label: 'Ledger', current: showLedger },
      ]} />
      {showLedger ? <Ledger fund={fund} /> : <Subscriptions fund={fund} onAccepted={onAccepted} />}
    </>
  );
}

function Subscriptions({ fund, onAccepted }: { fund: Fund; onAccepted: () => void }) {
  const subscriptions = useGet<Subscription[]>(`/subscriptions?fundId=${fund.id}`);
  const [selected, setSelected] = useState<string[]>([]);
  const canAccept = fund.mine && fund.status === 'OPEN';

  function reload() {
    setSelected([]);
    subscriptions.reload();
    onAccepted();
  }

  return (
    <Loaded result={subscriptions}>
      {(rows) => (
        <SubscriptionTable rows={rows} empty="No investor has subscribed yet."
          selection={canAccept ? { ids: selected, max: MAX_BATCH, onChange: setSelected } : undefined}>
          {canAccept && selected.length === MAX_BATCH && <span className="muted">{MAX_BATCH} is the most at once</span>}
          {canAccept && selected.length > 0 && (
            <BatchAccept fund={fund} rows={rows.filter((s) => selected.includes(s.id))} onClose={reload} />
          )}
        </SubscriptionTable>
      )}
    </Loaded>
  );
}

/** Accepts several subscriptions for their full amounts. Each one is decided on its own, so some can be refused. */
function BatchAccept({ fund, rows, onClose }: { fund: Fund; rows: Subscription[]; onClose: () => void }) {
  const [results, setResults] = useState<BatchResult[]>();
  const { busy, error, run } = useAction();
  // First come, first served, when the room left is not enough for all.
  const oldestFirst = [...rows].sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  const total = rows.reduce((sum, s) => sum + s.requestedAmount, 0);
  const title = `Accept ${rows.length} ${rows.length === 1 ? 'subscription' : 'subscriptions'}`;

  const accept = () => run(async () => {
    setResults(await post<BatchResult[]>('/subscriptions/batch-accept', { items: oldestFirst.map(({ id, version }) => ({ id, version })) }));
  });

  return (
    <ModalButton label={title} className="button primary" busy={busy} onClose={onClose}>
      {(close) => (
        <div className="modal-body">
          {!results && <p>Each is accepted for its full amount, oldest first. One that no longer fits under the hard cap stays waiting, and the others continue.</p>}
          <ul className="results">
            {oldestFirst.map((s) => {
              const result = results?.find((r) => r.id === s.id);
              const refused = result && result.outcome !== 'ACCEPTED';
              return (
                <li key={s.id}>
                  <span>
                    {s.investorName} <span className="muted num">{money(s.requestedAmount, s.currency)}</span>
                    {refused && <span className="field-error small block">{result.message}</span>}
                  </span>
                  {result && <span className={`tag ${refused ? 'bad' : 'good'}`}>{refused ? 'Not accepted' : 'Accepted'}</span>}
                </li>
              );
            })}
          </ul>
          {!results && <CapacityBar fund={fund} adding={total} />}
          <ErrorMessage error={error} />
          <div className="actions">
            {results ? <button type="button" className="button primary" autoFocus onClick={close}>Done</button> : (
              <>
                <button type="button" className="button" disabled={busy} onClick={close}>Cancel</button>
                <button type="button" className="button primary" disabled={busy} onClick={accept}>{title}</button>
              </>
            )}
          </div>
        </div>
      )}
    </ModalButton>
  );
}

function Ledger({ fund }: { fund: Fund }) {
  const ledger = useGet<LedgerEntry[]>(`/funds/${fund.id}/ledger`);
  const reconciliation = useGet<Reconciliation>(`/funds/${fund.id}/reconciliation`);
  const check = reconciliation.data;

  return (
    <section className="card">
      <div className="card-head">
        <span className="muted">Entries are never changed or removed. A voided acceptance adds a reversal.</span>
        {check && <span className={`tag ${check.matches ? 'good' : 'bad'}`}>{check.matches ? 'Matches committed amount' : `Ledger total is ${money(check.ledgerTotal, fund.currency)}`}</span>}
      </div>
      <ErrorMessage error={reconciliation.error} onRetry={reconciliation.reload} />
      <Loaded result={ledger}>
        {(entries) => entries.length === 0 ? <Empty>Nothing committed yet. Every acceptance will be listed here.</Empty> : (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Entry</th><th className="wide-only">By</th><th>Time</th><th className="right">Amount</th><th className="right">Committed after</th></tr></thead>
              <tbody>
                {entries.map((entry) => (
                  <tr key={entry.id}>
                    <td><Link className="name" to={`/subscriptions/${entry.subscriptionId}`}>{words(entry.type)}</Link></td>
                    <td className="wide-only muted">{entry.actorEmail}</td>
                    <td className="num muted">{when(entry.createdAt)}</td>
                    <td className="right num">{money(entry.amount, fund.currency)}</td>
                    <td className="right num">{money(entry.committedAfter, fund.currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Loaded>
    </section>
  );
}
