import { useState, type FormEvent } from 'react';
import { login, post } from '../api/client';
import { useAction } from '../api/hooks';
import type { User } from '../api/types';
import { ErrorMessage, Field } from '../components/ui';

export function LoginPage({ onLogin }: { onLogin: (user: User) => void }) {
  const [registering, setRegistering] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const { busy, error, run } = useAction();

  function submit(event: FormEvent) {
    event.preventDefault();
    run(async () => {
      if (registering) await post('/auth/register', { email, password });
      onLogin(await login<User>(email, password));
    });
  }

  return (
    <main className="login">
      <h1>FundFlow</h1>
      <p className="muted">Fund subscriptions, from KYC to acceptance.</p>
      <form className="card" onSubmit={submit}>
        <h2>{registering ? 'Create an investor account' : 'Log in'}</h2>
        <Field label="Email" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <Field label="Password" type="password" required minLength={registering ? 8 : undefined}
          autoComplete={registering ? 'new-password' : 'current-password'}
          note={registering ? 'At least 8 characters' : undefined}
          value={password} onChange={(e) => setPassword(e.target.value)} />
        <ErrorMessage error={error} />
        <button className="button primary" disabled={busy}>{registering ? 'Create account' : 'Log in'}</button>
        <button type="button" className="link" onClick={() => setRegistering(!registering)}>
          {registering ? 'I already have an account' : 'Register as an investor'}
        </button>
      </form>
    </main>
  );
}
