import { useState, type ReactNode } from 'react';
import { useParams } from 'react-router';
import { post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { Activity, Investor } from '../api/types';
import { ProfileAnswers } from '../components/ProfileAnswers';
import { ErrorMessage, Field, History, Loaded, ModalButton, PageHeader, ReasonButton } from '../components/ui';

/** Compliance reviews one profile. */
export function KycReviewPage() {
  const { id } = useParams();
  const investor = useGet<Investor>(`/investors/${id}`);
  const activity = useGet<Activity[]>(`/investors/${id}/activity`);
  const { busy, error, run } = useAction();

  const act = (action: string, body?: object) => run(async () => {
    try {
      await post(`/investors/${id}/${action}`, body);
    } finally {
      // Also after a refusal: it usually means someone else changed something.
      investor.reload();
      activity.reload();
    }
  });

  return (
    <Loaded result={investor}>
      {/* A new version is a new review: the ticks and comments start again. */}
      {(profile) => (
        <Review key={profile.version} profile={profile} busy={busy} act={act}
          error={<ErrorMessage error={error} />} history={<History result={activity} />} />
      )}
    </Loaded>
  );
}

function Review({ profile, busy, act, error, history }: {
  profile: Investor; busy: boolean; act: (action: string, body?: object) => void; error: ReactNode; history: ReactNode;
}) {
  // The comments the reviewer is writing, by field key or document type. A key that is present has its box open.
  const [comments, setComments] = useState<Record<string, string>>({});
  const written = Object.entries(comments)
    .filter(([, message]) => message.trim() !== '')
    .map(([field, message]) => ({ field, message }));
  const { version } = profile;
  const inReview = profile.kycStatus === 'PENDING';

  /** Next to each answer: the comment sent earlier, or a way to write one now. */
  function commentOn(key: string, label: string) {
    const sent = profile.openComments.filter((comment) => comment.field === key);
    if (!inReview) return sent.map((comment) => <span key={comment.message} className="comment wide">{comment.message}</span>);
    if (!(key in comments)) {
      return <button type="button" className="link" aria-label={`Comment on ${label}`} onClick={() => setComments({ ...comments, [key]: '' })}>Comment</button>;
    }
    return (
      <div className="wide">
        <Field label={`Comment on ${label}`} autoFocus maxLength={500} value={comments[key]}
          onChange={(e) => setComments({ ...comments, [key]: e.target.value })} />
      </div>
    );
  }

  return (
    <>
      <PageHeader title={profile.legalName ?? ''} back={{ to: '/kyc', label: 'KYC reviews' }} status={profile.kycStatus}>
        {inReview && (
          <>
            <ReasonButton label="Reject" title="Reject this profile?" danger disabled={busy} onSubmit={(reason) => act('reject', { version, reason })}
              text="A rejection is final. If the investor can fix the problem, comment on it and request changes instead." />
            <button type="button" className="button" disabled={busy || written.length === 0} title={written.length === 0 ? 'Comment on at least one answer first' : undefined}
              onClick={() => act('request-changes', { version, comments: written })}>
              Request changes{written.length > 0 && ` (${written.length})`}
            </button>
            <ApproveButton profile={profile} busy={busy} onApprove={(confirmedChecklist) => act('approve', { version, confirmedChecklist })} />
          </>
        )}
        {profile.kycStatus === 'CHANGES_REQUESTED' && (
          <button type="button" className="button" disabled={busy} onClick={() => act('remind')}>Send reminder</button>
        )}
      </PageHeader>
      {error}
      {inReview && <p className="notice">Comment on the answers and documents that need fixing, or approve the profile.</p>}
      {profile.rejectReason && <p className="error">Rejected: {profile.rejectReason}</p>}
      <div className="split">
        <div className="stack"><ProfileAnswers profile={profile} extra={commentOn} /></div>
        {history}
      </div>
    </>
  );
}

/** Approving needs every item of the checklist, which depends on the investor type. */
function ApproveButton({ profile, busy, onApprove }: { profile: Investor; busy: boolean; onApprove: (checklist: string[]) => void }) {
  const [confirmed, setConfirmed] = useState<string[]>([]);

  function toggle(code: string) {
    setConfirmed(confirmed.includes(code) ? confirmed.filter((c) => c !== code) : [...confirmed, code]);
  }

  return (
    <ModalButton label="Approve" title="Approve this profile" className="button primary" disabled={busy}>
      {(close) => (
        <div className="modal-body">
          <p>Confirm what you checked. The investor can then subscribe to every open fund.</p>
          <div>
            {profile.checklist.map((item) => (
              <label key={item.code} className="check">
                <input type="checkbox" checked={confirmed.includes(item.code)} onChange={() => toggle(item.code)} />
                {item.label}
              </label>
            ))}
          </div>
          <div className="actions">
            <button type="button" className="button" onClick={close}>Cancel</button>
            <button type="button" className="button primary" disabled={confirmed.length < profile.checklist.length}
              onClick={() => { close(); onApprove(confirmed); }}>
              Approve profile
            </button>
          </div>
        </div>
      )}
    </ModalButton>
  );
}
