import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { login, post } from '../api/client';
import { useAction, useGet } from '../api/hooks';
import type { User } from '../api/types';
import { Brand } from '../components/icons';
import { ErrorMessage, Field, PasswordField } from '../components/ui';

type Mode = 'login' | 'register' | 'forgot' | 'reset';

const TITLES: Record<Mode, string> = {
  login: 'Log in',
  register: 'Create an investor account',
  forgot: 'Forgot your password?',
  reset: 'Enter your code',
};
const BUTTONS: Record<Mode, string> = {
  login: 'Log in',
  register: 'Create account',
  forgot: 'Send me a code',
  reset: 'Set new password',
};

/** Google sends the browser back here with the reason when signing in did not work. */
const GOOGLE_ERRORS: Record<string, string> = {
  email_taken: 'This email already has an account. Log in with your password.',
  google: 'Signing in with Google did not work. Please try again.',
};

/** Everything that happens before login: log in, register, and set a new password with an e-mailed code. */
export function LoginPage({ onLogin }: { onLogin: (user: User) => void }) {
  const [mode, setMode] = useState<Mode>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [googleError, setGoogleError] = useState(GOOGLE_ERRORS[new URLSearchParams(location.search).get('loginError') ?? '']);
  const providers = useGet<{ google: boolean }>('/auth/providers');
  const { busy, error, run, clearError } = useAction();

  function go(next: Mode) {
    setMode(next);
    setPassword('');
    setCode('');
    setGoogleError('');
    clearError();
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    setGoogleError('');
    run(async () => {
      if (mode === 'forgot') {
        await post('/auth/password/forgot', { email });
        go('reset');
        return;
      }
      if (mode === 'register') await post('/auth/register', { email, password });
      if (mode === 'reset') await post('/auth/password/reset', { email, code, newPassword: password });
      onLogin(await login<User>(email, password));
    });
  }

  return (
    <main className="login">
      <Brand />
      {/* A new form for each mode, so an old error or browser suggestion does not stay behind. */}
      <form key={mode} className="card" onSubmit={submit}>
        <h1>{TITLES[mode]}</h1>
        {mode === 'forgot' && <p className="muted">We will email you a 6-digit code to set a new password.</p>}
        {mode === 'reset' && <p className="muted">If {email} has an account, a code is on its way. It works for 10 minutes.</p>}

        {mode !== 'reset' && (
          <Field label="Email" type="email" autoComplete="username" required disabled={busy} value={email} onChange={(e) => setEmail(e.target.value)} />
        )}
        {mode === 'reset' && (
          <Field label="6-digit code" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" title="6 digits" maxLength={6}
            required autoFocus value={code} onChange={(e) => setCode(e.target.value)} />
        )}
        {mode !== 'forgot' && (
          <PasswordField label={mode === 'reset' ? 'New password' : 'Password'} isNew={mode !== 'login'} value={password} onChange={setPassword} />
        )}

        <ErrorMessage error={googleError ? new Error(googleError) : error} />
        <button className="button primary" disabled={busy}>{BUTTONS[mode]}</button>

        {mode === 'login' && <button type="button" className="link" disabled={busy} onClick={() => go('forgot')}>Forgot password?</button>}
        {mode === 'reset' && <button type="button" className="link" disabled={busy} onClick={() => go('forgot')}>Send another code</button>}
        {(mode === 'login' || mode === 'register') && providers.data?.google && (
          <>
            <div className="or">or</div>
            <a className="button" href="/api/v1/auth/oauth2/google"><GoogleLogo />Continue with Google</a>
          </>
        )}
        <p className="muted">
          {mode === 'login' ? 'New investor? ' : 'Have an account? '}
          <button type="button" className="link" disabled={busy} onClick={() => go(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? 'Create an account' : 'Log in'}
          </button>
        </p>
      </form>
      <Link to="/help">Need help?</Link>
    </main>
  );
}

function GoogleLogo() {
  return (
    <svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true">
      <path fill="#EA4335" d="M24 9.5c3.5 0 6.7 1.2 9.2 3.6l6.9-6.9C35.9 2.4 30.5 0 24 0 14.6 0 6.5 5.4 2.6 13.2l8 6.2C12.4 13.7 17.7 9.5 24 9.5z" />
      <path fill="#4285F4" d="M47 24.6c0-1.6-.2-3.1-.4-4.6H24v9h12.9c-.6 3-2.2 5.5-4.8 7.2l7.7 6C44.4 38 47 31.8 47 24.6z" />
      <path fill="#FBBC05" d="M10.5 28.6a14.5 14.5 0 0 1 0-9.2l-8-6.2a24 24 0 0 0 0 21.6z" />
      <path fill="#34A853" d="M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.7-6c-2.2 1.5-4.9 2.3-8.2 2.3-6.3 0-11.6-4.2-13.5-9.9l-8 6.2C6.5 42.6 14.6 48 24 48z" />
    </svg>
  );
}
