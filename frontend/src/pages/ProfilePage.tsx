import { useState, type FormEvent } from 'react';
import { ApiError, put } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, FormField, Investor, InvestorType } from '../api/types';
import { ErrorMessage, Field, Loaded, PageHeader, Status, Timeline } from '../components/ui';
import { words } from '../format';

const countries = new Intl.DisplayNames('en', { type: 'region' });

export function ProfilePage() {
  const profile = useGet<Investor>('/investors/me');
  const activity = useGet<Activity[]>(profile.data ? `/investors/${profile.data.id}/activity` : null);
  const noProfileYet = profile.error instanceof ApiError && profile.error.status === 404;

  function saved() {
    profile.reload();
    activity.reload();
  }

  if (noProfileYet) {
    return (
      <>
        <PageHeader title="My profile" />
        <p className="notice">Fill in your profile once. After Compliance approves it, you can use it for every fund.</p>
        <ProfileForm onSaved={saved} />
      </>
    );
  }
  return (
    <Loaded result={profile}>
      {(p) => (
        <>
          <PageHeader title="My profile"><Status value={p.kycStatus} /></PageHeader>
          {p.kycStatus === 'PENDING' && <p className="notice">Compliance is reviewing your profile.</p>}
          {p.kycStatus === 'CHANGES_REQUESTED' && <p className="notice">Compliance left comments below. Fix those fields and send the profile again.</p>}
          {p.kycStatus === 'REJECTED' && <p className="error">Rejected: {p.rejectReason}</p>}
          <div className="split">
            {p.kycStatus === 'CHANGES_REQUESTED' ? <ProfileForm key={p.version} profile={p} onSaved={saved} /> : <ProfileFacts profile={p} />}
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

export function ProfileFacts({ profile }: { profile: Investor }) {
  return (
    <section className="card">
      <dl className="facts">
        <div><dt>Legal name</dt><dd>{profile.legalName}</dd></div>
        <div><dt>Investor type</dt><dd>{words(profile.investorType)}</dd></div>
        <div><dt>Country</dt><dd>{countries.of(profile.country)}</dd></div>
        {profile.fields.map((field) => (
          <div key={field.key}><dt>{field.label}</dt><dd>{profile.details[field.key]}</dd></div>
        ))}
      </dl>
    </section>
  );
}

function ProfileForm({ profile, onSaved }: { profile?: Investor; onSaved: () => void }) {
  const [legalName, setLegalName] = useState(profile?.legalName ?? '');
  const [country, setCountry] = useState(profile?.country ?? '');
  const [investorType, setInvestorType] = useState<InvestorType>(profile?.investorType ?? 'INDIVIDUAL');
  const [details, setDetails] = useState(profile?.details ?? {});
  // The questions come from the server, so a new investor type needs no change here.
  const form = useGet<FormField[]>(`/investors/form?type=${investorType}`);
  const { busy, error, run } = useAction();

  const commentsOn = (field: string) => {
    const comments = profile?.openComments.filter((comment) => comment.field === field) ?? [];
    return comments.length > 0 && <strong className="comment">Compliance: {comments.map((c) => c.message).join(' ')}</strong>;
  };

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!form.data) return;
    const answers = Object.fromEntries(form.data.map((field) => [field.key, details[field.key] ?? '']));
    run(async () => {
      await put('/investors/me', { legalName, country: country.toUpperCase(), investorType, details: answers });
      onSaved();
    });
  }

  return (
    <form className="card" onSubmit={submit}>
      <fieldset className="choices">
        <legend>Investor type</legend>
        {(['INDIVIDUAL', 'INSTITUTION'] as const).map((type) => (
          <label key={type} className="check">
            <input type="radio" name="investorType" checked={investorType === type} onChange={() => setInvestorType(type)} />
            {words(type)}
          </label>
        ))}
        {commentsOn('investorType')}
      </fieldset>
      <Field label="Legal name" required maxLength={200} value={legalName} onChange={(e) => setLegalName(e.target.value)} note={commentsOn('legalName')} />
      <Field label="Country code" required pattern="[A-Za-z]{2}" title="Two letters, for example VN" maxLength={2} value={country}
        onChange={(e) => setCountry(e.target.value)} note={commentsOn('country') || 'Two letters, for example VN or SG'} />
      <Loaded result={form}>
        {(fields) => fields.map((field) => (
          <Field key={field.key} label={field.label} type={field.kind === 'DATE' ? 'date' : 'text'} required maxLength={500}
            value={details[field.key] ?? ''} onChange={(e) => setDetails({ ...details, [field.key]: e.target.value })}
            note={commentsOn(field.key)} />
        ))}
      </Loaded>
      <ErrorMessage error={error} />
      <button className="button primary" disabled={busy || !form.data}>Send for review</button>
    </form>
  );
}
