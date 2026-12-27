import { useEffect, useState } from 'react';
import { useLocation } from 'react-router';
import type { Role } from '../api/types';
import { Empty, PageHeader, SearchBox, Status } from '../components/ui';
import { PROFILE_STATUSES, SUBSCRIPTION_STATUSES, TOPICS, type Question } from '../help';

/** Questions and answers for one role. It also works before login, where the reader is a future investor. */
export function HelpPage({ role }: { role: Role }) {
  const [search, setSearch] = useState('');
  const { hash, key } = useLocation();

  // A link such as /help#documents opens that question. `key` changes on every click, also on the same link.
  useEffect(() => {
    const target = document.getElementById(hash.slice(1));
    if (target instanceof HTMLDetailsElement) target.open = true;
    target?.scrollIntoView();
  }, [hash, key]);

  const text = search.trim().toLowerCase();
  const matches = ({ question, answer }: Question) => [question, ...answer].join(' ').toLowerCase().includes(text);
  const topics = TOPICS
    .filter((topic) => !topic.roles || topic.roles.includes(role))
    .map((topic) => ({ ...topic, questions: topic.questions.filter(matches) }))
    .filter((topic) => topic.questions.length > 0);

  return (
    <>
      <PageHeader title="How can we help?" />
      <div className="toolbar"><SearchBox label="Search help" value={search} onChange={setSearch} /></div>
      <div className="help">
        {/* Plain links to parts of this page, so they can be copied and shared. */}
        {text === '' && (
          <nav className="help-topics" aria-label="Topics">
            {topics.map((topic) => <a key={topic.id} href={`#${topic.id}`}>{topic.title}</a>)}
            <a href="#statuses">What each status means</a>
          </nav>
        )}
        <div className="stack">
          {topics.map((topic) => (
            <section key={topic.id} id={topic.id} className="card">
              <h2>{topic.title}</h2>
              {topic.questions.map(({ id, question, answer }) => (
                <details key={id} id={id}>
                  <summary>{question}</summary>
                  {answer.map((paragraph) => <p key={paragraph}>{paragraph}</p>)}
                </details>
              ))}
            </section>
          ))}
          {topics.length === 0 && <div className="card"><Empty>No answer matches your search. Try a shorter word.</Empty></div>}
          {text === '' && (
            <section id="statuses" className="card">
              <h2>What each status means</h2>
              <StatusList title="Subscription" meanings={SUBSCRIPTION_STATUSES} />
              <StatusList title="Investor profile" meanings={PROFILE_STATUSES} />
            </section>
          )}
        </div>
      </div>
    </>
  );
}

function StatusList({ title, meanings }: { title: string; meanings: Record<string, string> }) {
  return (
    <>
      <h3 className="card-head">{title}</h3>
      <dl className="rows">
        {Object.entries(meanings).map(([status, meaning]) => <div key={status}><dt><Status value={status} /></dt><dd>{meaning}</dd></div>)}
      </dl>
    </>
  );
}
