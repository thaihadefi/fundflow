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
import { HelpPage } from './pages/HelpPage';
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

  // All tabs of a browser share one login. When it changes in one tab, the others reload, so that no tab
  // shows one user while its requests are sent as another.
  const userId = user === null ? null : user?.id;
  useEffect(() => {
    if (userId === undefined) return;
    const tabs = new BroadcastChannel('user');
    tabs.onmessage = (event) => {
      if (event.data !== userId) location.reload();
    };
    tabs.postMessage(userId);
    return () => tabs.close();
  }, [userId]);

  if (error) return <main><ErrorMessage error={error} onRetry={() => location.reload()} /></main>;
  if (user === undefined) return <main><div className="skeleton" role="status" aria-label="Loading" /></main>;
  if (user === null) {
    // Help is the only page that needs no account. Any other address stays, and opens after login.
    return (
      <Routes>
        <Route path="/help" element={
          <>
            <header className="topbar"><Brand /><Link className="button" to="/">Log in</Link></header>
            <main><HelpPage role="INVESTOR" /></main>
          </>
        } />
        <Route path="*" element={<LoginPage onLogin={setUser} />} />
      </Routes>
    );
  }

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
        <NavLink className="help-link" to="/help">Help</NavLink>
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
          <Route path="/help" element={<HelpPage role={user.role} />} />
          <Route path="*" element={<Navigate to="/funds" replace />} />
        </Routes>
      </main>
    </UserContext>
  );
}
