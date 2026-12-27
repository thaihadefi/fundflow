import { useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import type { Role, Subscription, SubscriptionStatus } from '../api/types';
import { money, when } from '../format';
import { useUser } from '../session';
import { Empty, SearchBox, Status, StatusFilter } from './ui';

const STATUSES: SubscriptionStatus[] =
  ['SUBMITTED', 'CHANGES_REQUESTED', 'COMPLIANCE_APPROVED', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'VOIDED'];

/** The status in which each role has the next move, and what that move is. */
export const NEXT_MOVE: Record<Role, { status: SubscriptionStatus; label: string }> = {
  INVESTOR: { status: 'CHANGES_REQUESTED', label: 'Update' },
  COMPLIANCE: { status: 'SUBMITTED', label: 'Review' },
  FUND_MANAGER: { status: 'COMPLIANCE_APPROVED', label: 'Decide' },
};

/** Which rows are ticked, for an action on several at once. Only rows waiting for the user can be ticked. */
interface Selection { ids: string[]; max: number; onChange: (ids: string[]) => void }

/** Subscriptions with a search box and a status filter. `children` are extra buttons next to them. */
export function SubscriptionTable({ rows, empty, showFund, selection, children }: {
  rows: Subscription[]; empty: string; showFund?: boolean; selection?: Selection; children?: ReactNode;
}) {
  const { role } = useUser();
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState<SubscriptionStatus | ''>('');
  const next = NEXT_MOVE[role];
  const isInvestor = role === 'INVESTOR';
  const text = search.trim().toLowerCase();
  const shown = rows.filter((s) => (status === '' || s.status === status)
    && `${s.investorName} ${s.fundName}`.toLowerCase().includes(text));

  const canTick = shown.filter((s) => s.status === next.status).slice(0, selection?.max).map((s) => s.id);
  const allTicked = canTick.length > 0 && canTick.every((id) => selection?.ids.includes(id));

  /** Rows that are no longer visible must not stay selected. */
  function changeFilter(change: () => void) {
    change();
    selection?.onChange([]);
  }

  function toggle(id: string) {
    if (!selection) return;
    selection.onChange(selection.ids.includes(id) ? selection.ids.filter((other) => other !== id) : [...selection.ids, id]);
  }

  return (
    <>
      <div className="toolbar">
        <SearchBox label={isInvestor ? 'Search fund' : showFund ? 'Search investor or fund' : 'Search investor'} value={search} onChange={(value) => changeFilter(() => setSearch(value))} />
        <StatusFilter options={STATUSES} value={status} onChange={(value) => changeFilter(() => setStatus(value))} />
        {children && <div className="actions">{children}</div>}
      </div>
      <div className="card">
        {shown.length === 0 ? <Empty>{rows.length === 0 ? empty : 'No subscription matches the search and filter.'}</Empty> : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  {selection && (
                    <th className="tick"><input type="checkbox" aria-label="Select all that can be accepted" disabled={canTick.length === 0}
                      checked={allTicked} onChange={() => selection.onChange(allTicked ? [] : canTick)} /></th>
                  )}
                  <th>{isInvestor ? 'Fund' : 'Investor'}</th><th>Status</th>
                  <th className="right">Requested</th><th className="right wide-only">Accepted</th><th className="wide-only">Sent</th>
                  <th><span className="sr-only">Next action</span></th>
                </tr>
              </thead>
              <tbody>
                {shown.map((s) => (
                  <tr key={s.id}>
                    {selection && (
                      <td className="tick">{s.status === next.status && (
                        <input type="checkbox" aria-label={`Select ${s.investorName}, ${money(s.requestedAmount, s.currency)}`}
                          checked={selection.ids.includes(s.id)} onChange={() => toggle(s.id)}
                          disabled={!selection.ids.includes(s.id) && selection.ids.length >= selection.max} />
                      )}</td>
                    )}
                    <td>
                      <Link className="name" to={`/subscriptions/${s.id}`}>{isInvestor ? s.fundName : s.investorName}</Link>
                      {showFund && !isInvestor && <span className="under">{s.fundName}</span>}
                    </td>
                    <td><Status value={s.status} /></td>
                    <td className="right num">{money(s.requestedAmount, s.currency)}</td>
                    <td className="right num wide-only">{s.acceptedAmount === null ? <span className="muted">–</span> : money(s.acceptedAmount, s.currency)}</td>
                    <td className="num muted wide-only">{when(s.createdAt)}</td>
                    <td className="right">{s.status === next.status && <Link className="button" to={`/subscriptions/${s.id}`}>{next.label}</Link>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <p className="table-foot">{shown.length === rows.length ? `${rows.length} in total` : `${shown.length} of ${rows.length}`}</p>
      </div>
    </>
  );
}
