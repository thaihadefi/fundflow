import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useGet } from '../api/hooks';
import type { InvestorSummary, KycStatus } from '../api/types';
import { Empty, Loaded, PageHeader, SearchBox, Status, Tabs } from '../components/ui';
import { country, words } from '../format';

/** A draft is not here: it stays private until the investor sends it. */
const STATUSES: KycStatus[] = ['PENDING', 'CHANGES_REQUESTED', 'APPROVED', 'REJECTED'];

/** Compliance's work list. */
export function KycListPage() {
  const [params] = useSearchParams();
  const [search, setSearch] = useState('');
  const status = STATUSES.find((value) => value === params.get('status')) ?? 'PENDING';
  const investors = useGet<InvestorSummary[]>(`/investors?status=${status}`);

  return (
    <>
      <PageHeader title="KYC reviews" />
      <Tabs label="Status" items={STATUSES.map((value) => ({ to: `/kyc?status=${value}`, label: words(value), current: value === status }))} />
      <div className="toolbar"><SearchBox label="Search investor" value={search} onChange={setSearch} /></div>
      <Loaded result={investors}>
        {(all) => {
          const shown = all.filter((investor) => investor.legalName?.toLowerCase().includes(search.trim().toLowerCase()));
          return (
            <div className="card">
              {shown.length === 0 ? <Empty>{all.length === 0 ? 'No profiles with this status.' : 'No investor matches the search.'}</Empty> : (
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Investor</th><th>Status</th><th>Country</th><th><span className="sr-only">Next action</span></th></tr></thead>
                    <tbody>
                      {shown.map((investor) => (
                        <tr key={investor.id}>
                          <td>
                            <Link className="name" to={`/kyc/${investor.id}`}>{investor.legalName}</Link>
                            <span className="under">{words(investor.investorType)}</span>
                          </td>
                          <td><Status value={investor.kycStatus} /></td>
                          <td>{investor.country && country(investor.country)}</td>
                          <td className="right">{status === 'PENDING' && <Link className="button" to={`/kyc/${investor.id}`}>Review</Link>}</td>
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
