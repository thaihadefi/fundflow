import { useState, type FormEvent } from 'react';
import { useParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, Investor } from '../api/types';
import { ErrorMessage, Field, Loaded, PageHeader, Status, Timeline } from '../components/ui';
import { ProfileFacts } from './ProfilePage';

export function KycReviewPage() {
  const { id } = useParams();
  const investor = useGet<Investor>(`/investors/${id}`);
  const activity = useGet<Activity[]>(`/investors/${id}/activity`);

  function reload() {
    investor.reload();
    activity.reload();
  }

  return (
    <Loaded result={investor}>
      {(profile) => (
        <>
          <PageHeader title={profile.legalName}><Status value={profile.kycStatus} /></PageHeader>
          <div className="split">
            <div className="stack">
              <ProfileFacts profile={profile} />
              {/* A new version is a new review: the ticks and comments start again. */}
              {profile.kycStatus === 'PENDING' && <Review key={profile.version} profile={profile} onDone={reload} />}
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

function Review({ profile, onDone }: { profile: Investor; onDone: () => void }) {
  const [confirmed, setConfirmed] = useState<string[]>([]);
  const [comments, setComments] = useState<Record<string, string>>({});
  const [reason, setReason] = useState('');
  const { busy, error, run } = useAction();

  const fields = [
    { key: 'legalName', label: 'Legal name' },
    { key: 'investorType', label: 'Investor type' },
    { key: 'country', label: 'Country' },
    ...profile.fields,
  ];
  const written = Object.entries(comments)
    .filter(([, message]) => message.trim() !== '')
    .map(([field, message]) => ({ field, message }));

  // The version tells the server which answers this decision is about.
  const decide = (action: string, body: object) => run(async () => {
    await post(`/investors/${profile.id}/${action}`, { version: profile.version, ...body });
    onDone();
  });

  function toggle(code: string) {
    setConfirmed(confirmed.includes(code) ? confirmed.filter((c) => c !== code) : [...confirmed, code]);
  }

  function reject(event: FormEvent) {
    event.preventDefault();
    decide('reject', { reason });
  }

  return (
    <>
      <ErrorMessage error={error} onRetry={onDone} />
      <section className="card">
        <h2>Checklist</h2>
        {profile.checklist.map((item) => (
          <label key={item.code} className="check">
            <input type="checkbox" checked={confirmed.includes(item.code)} onChange={() => toggle(item.code)} />
            {item.label}
          </label>
        ))}
        <button type="button" className="button primary" disabled={busy || confirmed.length < profile.checklist.length}
          onClick={() => decide('approve', { confirmedChecklist: confirmed })}>
          Approve
        </button>
      </section>
      <details className="card">
        <summary>Request changes</summary>
        <div className="panel">
          <p className="muted">Comment only on the fields that need fixing.</p>
          {fields.map((field) => (
            <Field key={field.key} label={field.label} maxLength={500} value={comments[field.key] ?? ''}
              onChange={(e) => setComments({ ...comments, [field.key]: e.target.value })} />
          ))}
          <button type="button" className="button" disabled={busy || written.length === 0}
            onClick={() => decide('request-changes', { comments: written })}>
            Send back to investor
          </button>
        </div>
      </details>
      <details className="card">
        <summary>Reject</summary>
        <div className="panel">
          <p className="muted">A rejection is final. If something can be fixed, request changes instead.</p>
          <form className="inline-form" onSubmit={reject}>
            <Field label="Reason, shown to the investor" required maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
            <button className="button danger" disabled={busy}>Reject profile</button>
          </form>
        </div>
      </details>
    </>
  );
}
