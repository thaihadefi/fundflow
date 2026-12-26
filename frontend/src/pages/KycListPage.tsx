import { useState } from 'react';
import { Link } from 'react-router';
import { useGet } from '../api/hooks';
import type { InvestorSummary, KycStatus } from '../api/types';
import { Loaded, PageHeader } from '../components/ui';
import { words } from '../format';

const STATUSES: KycStatus[] = ['PENDING', 'CHANGES_REQUESTED', 'APPROVED', 'REJECTED'];

export function KycListPage() {
  const [status, setStatus] = useState<KycStatus>('PENDING');
  const investors = useGet<InvestorSummary[]>(`/investors?status=${status}`);

  return (
    <>
      <PageHeader title="KYC reviews">
        <label className="check">
          Status
          <select value={status} onChange={(e) => setStatus(e.target.value as KycStatus)}>
            {STATUSES.map((value) => <option key={value} value={value}>{words(value)}</option>)}
          </select>
        </label>
      </PageHeader>
      <Loaded result={investors}>
        {(list) => list.length === 0 ? <p className="empty">No profiles with this status.</p> : (
          <div className="card table-wrap">
            <table>
              <thead><tr><th>Investor</th><th>Type</th><th>Country</th></tr></thead>
              <tbody>
                {list.map((investor) => (
                  <tr key={investor.id}>
                    <td><Link to={`/kyc/${investor.id}`}>{investor.legalName}</Link></td>
                    <td>{words(investor.investorType)}</td>
                    <td>{investor.country}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Loaded>
    </>
  );
}
