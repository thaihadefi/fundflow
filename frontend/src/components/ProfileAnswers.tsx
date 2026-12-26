import type { ReactNode } from 'react';
import type { Investor } from '../api/types';
import { country, fileSize, words } from '../format';
import { Icon } from './icons';

/** The saved answers and documents of a profile. `extra` can add something to each row, by its field key or document type. */
export function ProfileAnswers({ profile, extra }: { profile: Investor; extra?: (key: string, label: string) => ReactNode }) {
  const answers = [
    { key: 'legalName', label: 'Legal name', value: profile.legalName },
    { key: 'investorType', label: 'Investor type', value: words(profile.investorType) },
    { key: 'country', label: 'Country', value: profile.country && country(profile.country) },
    ...profile.fields.map(({ key, label }) => ({ key, label, value: profile.details[key] })),
  ];
  return (
    <>
      <section className="card">
        <h2>Answers</h2>
        <dl className="rows">
          {answers.map(({ key, label, value }) => <div key={key}><dt>{label}</dt><dd>{value}</dd>{extra?.(key, label)}</div>)}
        </dl>
      </section>
      <section className="card">
        <h2>Documents</h2>
        <dl className="rows">
          {profile.documents.map((document) => (
            <div key={document.type}>
              <dt>{document.label}</dt>
              <dd><DocumentLink investorId={profile.id} document={document} /></dd>
              {extra?.(document.type, document.label)}
            </div>
          ))}
        </dl>
      </section>
    </>
  );
}

/** Opens the file in a new tab, so the page being reviewed stays as it is. */
export function DocumentLink({ investorId, document }: { investorId: string; document: Investor['documents'][number] }) {
  if (document.fileName === null) return <span className="muted">Not uploaded</span>;
  return (
    <>
      <a className="file" href={`/api/v1/investors/${investorId}/documents/${document.type}`} target="_blank" rel="noreferrer">
        <Icon name="file" />{document.fileName}
      </a>{' '}
      <span className="muted small">{fileSize(document.size ?? 0)}</span>
    </>
  );
}
