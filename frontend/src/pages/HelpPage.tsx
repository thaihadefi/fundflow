import { Fragment, useEffect, useState } from 'react';
import { useLocation } from 'react-router';
import type { Role } from '../api/types';
import { Empty, PageHeader, SearchBox, Status } from '../components/ui';
import { words } from '../format';
import { PROFILE_STATUSES, SUBSCRIPTION_STATUSES, TOPICS, type Question } from '../help';

/** Questions and answers for one role. It also works before login, where the reader is a future investor. */
export function HelpPage({ role }: { role: Role }) {
  const { hash, key } = useLocation();
  const visit = key + hash; // the key changes with every <Link>, the hash also with a plain link or a typed address
  // A search belongs to the visit in which it was typed. Following a link ends it, so it cannot hide the target.
  const [typed, setTyped] = useState({ visit, text: '' });
  const search = typed.visit === visit ? typed.text : '';

  // A link such as /help#documents opens that question.
  useEffect(() => {
    const target = document.getElementById(hash.slice(1));
    if (target instanceof HTMLDetailsElement) {
      target.open = true;
      target.querySelector('summary')?.focus(); // a keyboard continues from here
    }
    target?.scrollIntoView();
  }, [hash, visit]);

  const text = search.trim().toLowerCase();
  const matches = ({ question, answer }: Question) => [question, ...answer].join(' ').toLowerCase().includes(text);
  const topics = TOPICS
    .filter((topic) => !topic.roles || topic.roles.includes(role))
    .map((topic) => ({ ...topic, questions: topic.questions.filter(matches) }))
    .filter((topic) => topic.questions.length > 0);
  const statusLists = [
    { title: 'Subscription', meanings: Object.entries(SUBSCRIPTION_STATUSES) },
    { title: 'Investor profile', meanings: Object.entries(PROFILE_STATUSES) },
  ]
    .map((list) => ({ ...list, meanings: list.meanings.filter((entry) => `${words(entry[0])} ${entry[1]}`.toLowerCase().includes(text)) }))
    .filter((list) => list.meanings.length > 0);

  return (
    <>
      <PageHeader title="How can we help?" />
      <div className="toolbar"><SearchBox label="Search help" value={search} onChange={(text) => setTyped({ visit, text })} /></div>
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
          {topics.length + statusLists.length === 0 && <div className="card"><Empty>No answer matches your search. Try a shorter word.</Empty></div>}
          {statusLists.length > 0 && (
            <section id="statuses" className="card">
              <h2>What each status means</h2>
              {statusLists.map(({ title, meanings }) => (
                <Fragment key={title}>
                  <h3 className="card-head">{title}</h3>
                  <dl className="rows">
                    {meanings.map(([status, meaning]) => <div key={status}><dt><Status value={status} /></dt><dd>{meaning}</dd></div>)}
                  </dl>
                </Fragment>
              ))}
            </section>
          )}
        </div>
      </div>
    </>
  );
}
