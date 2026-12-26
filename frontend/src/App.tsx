import { useEffect, useState } from 'react';
import { Link, Navigate, NavLink, Route, Routes } from 'react-router';
import { ApiError, get, post } from './api/client';
import type { User } from './api/types';
import { Brand } from './components/icons';
import { ErrorMessage } from './components/ui';
import { words } from './format';
import { AccountPage } from './pages/AccountPage';
import { FundPage } from './pages/FundPage';
import { FundsPage } from './pages/FundsPage';
import { KycListPage } from './pages/KycListPage';
import { KycReviewPage } from './pages/KycReviewPage';
import { LoginPage } from './pages/LoginPage';
import { ProfilePage } from './pages/ProfilePage';
import { SubscriptionPage } from './pages/SubscriptionPage';
import { SubscriptionsPage } from './pages/SubscriptionsPage';
import { UserContext } from './session';

export function App() {
  const [user, setUser] = useState<User | null>();
  const [error, setError] = useState<Error>();

  useEffect(() => {
    get<User>('/auth/me').then(setUser, (e: Error) => {
      if (e instanceof ApiError && e.status === 401) setUser(null);
      else setError(e);
    });
  }, []);

  if (error) return <main><ErrorMessage error={error} onRetry={() => location.reload()} /></main>;
  if (user === undefined) return <main><div className="skeleton" role="status" aria-label="Loading" /></main>;
  if (user === null) return <LoginPage onLogin={setUser} />;

  // The server checks every request again; hiding pages here is only for convenience.
  return (
    <UserContext value={user}>
      <header className="topbar">
        <Brand />
        <nav className="links" aria-label="Main">
          <NavLink to="/funds">Funds</NavLink>
          <NavLink to="/subscriptions">Subscriptions</NavLink>
          {user.role === 'INVESTOR' && <NavLink to="/profile">My profile</NavLink>}
          {user.role === 'COMPLIANCE' && <NavLink to="/kyc">KYC reviews</NavLink>}
        </nav>
        {/* The browser's own popover: a click outside or Escape closes it. */}
        <button type="button" className="avatar" popoverTarget="account-menu" aria-label="Account menu">{user.email[0].toUpperCase()}</button>
        <div id="account-menu" className="menu" popover="auto" onClick={(e) => e.currentTarget.hidePopover()}>
          <p>{user.email}<span className="muted small">{words(user.role)}</span></p>
          <Link to="/account">Account settings</Link>
          <button type="button" onClick={() => post('/auth/logout').finally(() => location.assign('/'))}>Log out</button>
        </div>
      </header>
      <main>
        <Routes>
          <Route path="/funds" element={<FundsPage />} />
          <Route path="/funds/:id" element={<FundPage />} />
          <Route path="/subscriptions" element={<SubscriptionsPage />} />
          <Route path="/subscriptions/:id" element={<SubscriptionPage />} />
          {user.role === 'INVESTOR' && <Route path="/profile" element={<ProfilePage />} />}
          {user.role === 'COMPLIANCE' && <Route path="/kyc" element={<KycListPage />} />}
          {user.role === 'COMPLIANCE' && <Route path="/kyc/:id" element={<KycReviewPage />} />}
          <Route path="/account" element={<AccountPage />} />
          <Route path="*" element={<Navigate to="/funds" replace />} />
        </Routes>
      </main>
    </UserContext>
  );
}
