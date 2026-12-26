import { useState } from 'react';
import { Link } from 'react-router';
import { useGet } from '../api/hooks';
import type { Role, Subscription, SubscriptionStatus } from '../api/types';
import { Loaded, PageHeader, Status } from '../components/ui';
import { money, when } from '../format';
import { useUser } from '../session';

/** The status in which each reviewer has something to do. */
const TO_DO: Partial<Record<Role, SubscriptionStatus>> = { COMPLIANCE: 'SUBMITTED', FUND_MANAGER: 'COMPLIANCE_APPROVED' };

export function SubscriptionsPage() {
  const user = useUser();
  const toDo = TO_DO[user.role];
  const [onlyToDo, setOnlyToDo] = useState(toDo !== undefined);
  const subscriptions = useGet<Subscription[]>('/subscriptions');

  return (
    <>
      <PageHeader title="Subscriptions">
        {toDo && (
          <label className="check">
            <input type="checkbox" checked={onlyToDo} onChange={(e) => setOnlyToDo(e.target.checked)} />
            Only waiting for me
          </label>
        )}
      </PageHeader>
      <Loaded result={subscriptions}>
        {(all) => {
          const shown = onlyToDo ? all.filter((s) => s.status === toDo) : all;
          if (shown.length === 0) {
            return <p className="empty">{onlyToDo ? 'Nothing is waiting for you.' : 'No subscriptions yet.'}</p>;
          }
          return (
            <div className="card table-wrap">
              <table>
                <thead>
                  <tr><th>Fund</th><th>Investor</th><th>Status</th><th className="right">Requested</th><th className="right">Accepted</th><th className="right">Sent</th></tr>
                </thead>
                <tbody>
                  {shown.map((s) => (
                    <tr key={s.id}>
                      <td><Link to={`/subscriptions/${s.id}`}>{s.fundName}</Link></td>
                      <td>{s.investorName}</td>
                      <td><Status value={s.status} /></td>
                      <td className="right num">{money(s.requestedAmount)}</td>
                      <td className="right num">{s.acceptedAmount === null ? '–' : money(s.acceptedAmount)}</td>
                      <td className="right num">{when(s.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          );
        }}
      </Loaded>
    </>
  );
}
