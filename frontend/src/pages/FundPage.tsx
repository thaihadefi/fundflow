import { Link, useParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Fund, LedgerEntry, Reconciliation } from '../api/types';
import { CapacityBar, ErrorMessage, Loaded, PageHeader, Status } from '../components/ui';
import { money, when, words } from '../format';

export function FundPage() {
  const { id } = useParams();
  const fund = useGet<Fund>(`/funds/${id}`);
  const ledger = useGet<LedgerEntry[]>(`/funds/${id}/ledger`);
  const reconciliation = useGet<Reconciliation>(`/funds/${id}/reconciliation`);
  const { busy, error, run } = useAction();

  const act = (action: string) => run(async () => {
    await post(`/funds/${id}/${action}`);
    fund.reload();
  });

  return (
    <Loaded result={fund}>
      {(f) => (
        <>
          <PageHeader title={f.name}>
            <Status value={f.status} />
            {f.mine && f.status === 'DRAFT' && (
              <button type="button" className="button primary" disabled={busy} onClick={() => act('open')}>Open fund</button>
            )}
            {f.mine && f.status === 'OPEN' && (
              <button type="button" className="button danger" disabled={busy}
                onClick={() => confirm(`Close ${f.name}? Its commitments become final and it cannot be reopened.`) && act('close')}>
                Close fund
              </button>
            )}
          </PageHeader>
          <ErrorMessage error={error} />
          <section className="card"><CapacityBar fund={f} /></section>
          <section className="card">
            <div className="card-title">
              <h2>Ledger</h2>
              {reconciliation.data && (
                <span className={`status ${reconciliation.data.matches ? 'good' : 'bad'}`}>
                  {reconciliation.data.matches ? 'Matches committed amount' : `Ledger total is ${money(reconciliation.data.ledgerTotal)}`}
                </span>
              )}
            </div>
            <Loaded result={ledger}>
              {(entries) => entries.length === 0 ? <p className="empty">Nothing committed yet.</p> : (
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Time</th><th>Entry</th><th>By</th><th className="right">Amount</th><th className="right">Committed after</th></tr></thead>
                    <tbody>
                      {entries.map((entry) => (
                        <tr key={entry.id}>
                          <td>{when(entry.createdAt)}</td>
                          <td><Link to={`/subscriptions/${entry.subscriptionId}`}>{words(entry.type)}</Link></td>
                          <td>{entry.actorEmail}</td>
                          <td className="right num">{money(entry.amount)}</td>
                          <td className="right num">{money(entry.committedAfter)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Loaded>
          </section>
        </>
      )}
    </Loaded>
  );
}
