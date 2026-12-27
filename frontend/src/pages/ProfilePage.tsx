import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { ApiError, put, upload } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, FormField, Investor, InvestorType, KycDocument } from '../api/types';
import { DocumentLink, ProfileAnswers } from '../components/ProfileAnswers';
import { ErrorMessage, Field, History, Loaded, PageHeader, SelectField } from '../components/ui';
import { allCountries, words } from '../format';

/** The investor's own profile: a form while it may be edited, otherwise the saved answers. */
export function ProfilePage() {
  const profile = useGet<Investor>('/investors/me');
  const activity = useGet<Activity[]>(profile.data ? `/investors/${profile.data.id}/activity` : null);
  const noProfileYet = profile.error instanceof ApiError && profile.error.status === 404;

  function reload() {
    profile.reload();
    activity.reload();
  }

  const p = profile.data;
  if (!p && !noProfileYet) return <Loaded result={profile}>{() => null}</Loaded>;
  const canEdit = !p || p.kycStatus === 'DRAFT' || p.kycStatus === 'CHANGES_REQUESTED';
  return (
    <>
      <PageHeader title="My profile" status={p?.kycStatus} />
      {(!p || p.kycStatus === 'DRAFT') && <p className="notice">Fill in your profile once. After Compliance approves it, you can use it for every fund. <Link to="/help#documents">Which documents do I need?</Link></p>}
      {p?.kycStatus === 'PENDING' && <p className="notice">Compliance is reviewing your profile. You will get an email when there is an answer.</p>}
      {p?.kycStatus === 'CHANGES_REQUESTED' && <p className="notice waiting">Compliance left comments below. Fix those points and send the profile again. Compliance can already see what you save here, but decides only after you send it.</p>}
      {p?.kycStatus === 'REJECTED' && <p className="error">Rejected: {p.rejectReason}</p>}
      <div className="split">
        <div className="stack">{canEdit ? <ProfileForm profile={p} onSaved={reload} /> : <ProfileAnswers profile={p} />}</div>
        {p && p.kycStatus !== 'DRAFT' && <History result={activity} />}
      </div>
    </>
  );
}

function ProfileForm({ profile: opened, onSaved }: { profile?: Investor; onSaved: () => void }) {
  // The profile these inputs belong to: as it was opened, then as this form saved it. It does not follow later
  // reloads, because a version from another tab would let the old inputs here overwrite the newer answers.
  const [profile, setProfile] = useState(opened);
  const [legalName, setLegalName] = useState(profile?.legalName ?? '');
  const [country, setCountry] = useState(profile?.country ?? '');
  const [investorType, setInvestorType] = useState<InvestorType>(profile?.investorType ?? 'INDIVIDUAL');
  const [details, setDetails] = useState(profile?.details ?? {});
  const [draftSaved, setDraftSaved] = useState(false);
  const edits = useRef(0); // so that typing while a draft is being saved does not end in "Draft saved"
  // The questions and documents come from the server, so a new investor type needs no change here.
  const questions = useGet<FormField[]>(`/investors/form?type=${investorType}`);
  const documentTypes = useGet<Pick<KycDocument, 'type' | 'label'>[]>(`/investors/documents?type=${investorType}`);
  const { busy, error, run } = useAction();

  const fields = questions.data ?? [];
  const documents = (documentTypes.data ?? []).map(({ type, label }) =>
    profile?.documents.find((document) => document.type === type) ?? { type, label, fileName: null, size: null, uploadedAt: null });
  const answers = Object.fromEntries(fields.map((field) => [field.key, details[field.key] ?? '']));
  const parts = [legalName, country, ...Object.values(answers), ...documents.map((document) => document.fileName)];
  const filled = parts.filter(Boolean).length;

  const save = async (path: string) =>
    setProfile(await put<Investor>(path, { legalName, country, investorType, details: answers, version: profile?.version }));

  const saveDraft = () => run(async () => {
    setDraftSaved(false);
    const before = edits.current;
    await save('/investors/me/draft');
    setDraftSaved(edits.current === before);
    onSaved();
  });

  /** A file belongs to a saved profile, so the answers typed so far are saved first. */
  const addFile = (type: string, file: File) => run(async () => {
    setDraftSaved(false);
    await save('/investors/me/draft');
    try {
      const { documents } = await upload<Investor>(`/investors/me/documents/${type}`, file);
      // Only the documents: the version must stay the one that belongs to the answers in this form.
      setProfile((saved) => saved && { ...saved, documents });
    } finally {
      onSaved(); // the draft was saved even if the file was refused
    }
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    run(async () => {
      await save('/investors/me');
      onSaved();
    });
  }

  const commentOn = (key: string) => {
    const comments = profile?.openComments.filter((comment) => comment.field === key) ?? [];
    return comments.length > 0 && <span className="comment">Compliance: {comments.map((c) => c.message).join(' ')}</span>;
  };
  const loading = !questions.data || !documentTypes.data;

  return (
    <form className="stack" onSubmit={submit} onInput={() => { edits.current++; setDraftSaved(false); }}>
      <section className="card">
        <h2>Answers</h2>
        <div className="card-body">
          <fieldset className="choices">
            <legend>Investor type</legend>
            {(['INDIVIDUAL', 'INSTITUTION'] as const).map((type) => (
              <label key={type} className="check">
                <input type="radio" name="investorType" checked={investorType === type} onChange={() => setInvestorType(type)} />
                {words(type)}
              </label>
            ))}
            {commentOn('investorType')}
          </fieldset>
          <div className="columns">
            <Field label="Legal name" required maxLength={200} value={legalName} onChange={(e) => setLegalName(e.target.value)} note={commentOn('legalName')} />
            <SelectField label="Country" required value={country} onChange={(e) => setCountry(e.target.value)} note={commentOn('country')}>
              <option value="" disabled>Choose a country</option>
              {allCountries.map(({ code, name }) => <option key={code} value={code}>{name}</option>)}
            </SelectField>
            {fields.map((field) => (
              <Field key={field.key} label={field.label} type={field.kind === 'DATE' ? 'date' : 'text'} required maxLength={500}
                value={details[field.key] ?? ''} onChange={(e) => setDetails({ ...details, [field.key]: e.target.value })}
                note={commentOn(field.key)} />
            ))}
          </div>
          <ErrorMessage error={questions.error} onRetry={questions.reload} />
        </div>
      </section>
      <section className="card">
        <div className="card-head"><h2>Documents</h2><span className="muted small">PDF, PNG or JPEG, up to 5 MB each</span></div>
        <dl className="rows">
          {documents.map((document) => (
            <div key={document.type}>
              <dt>{document.label}</dt>
              <dd>{profile ? <DocumentLink investorId={profile.id} document={document} /> : <span className="muted">Not uploaded</span>}</dd>
              <FileButton label={document.label} replace={document.fileName !== null} disabled={busy || loading} onChoose={(file) => addFile(document.type, file)} />
              {commentOn(document.type) && <div className="wide">{commentOn(document.type)}</div>}
            </div>
          ))}
        </dl>
        <ErrorMessage error={documentTypes.error} onRetry={documentTypes.reload} />
      </section>
      <ErrorMessage error={error} />
      <div className="form-end">
        <label className="progress"><progress max={parts.length} value={filled} />{Math.floor((filled / parts.length) * 100)}% complete</label>
        {draftSaved && <span role="status" className="muted">Draft saved</span>}
        <div className="actions">
          <button type="button" className="button" disabled={busy || loading} onClick={saveDraft}>Save draft</button>
          <button className="button primary" disabled={busy || loading}>Send for review</button>
        </div>
      </div>
    </form>
  );
}

/** A normal button in front of the browser's file input, which cannot be styled. */
function FileButton({ label, replace, disabled, onChoose }: { label: string; replace: boolean; disabled: boolean; onChoose: (file: File) => void }) {
  const input = useRef<HTMLInputElement>(null);
  const verb = replace ? 'Replace' : 'Upload';
  return (
    <div>
      <button type="button" className="button" disabled={disabled} aria-label={`${verb} ${label}`} onClick={() => input.current?.click()}>{verb}</button>
      <input ref={input} type="file" hidden accept=".pdf,.png,.jpg,.jpeg" onChange={(e) => {
        const file = e.target.files?.[0];
        e.target.value = ''; // so choosing the same file again also counts as a change
        if (file) onChoose(file);
      }} />
    </div>
  );
}
