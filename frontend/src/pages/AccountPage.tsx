import { useState, type FormEvent } from 'react';
import { post } from '../api/client';
import { useAction } from '../api/hooks';
import { ErrorMessage, PageHeader, PasswordField } from '../components/ui';
import { words } from '../format';
import { useUser } from '../session';

/** The user's own account: who they are, and their password. */
export function AccountPage() {
  const user = useUser();
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [changed, setChanged] = useState(false);
  const { busy, error, run } = useAction();

  function submit(event: FormEvent) {
    event.preventDefault();
    setChanged(false);
    run(async () => {
      await post('/auth/password/change', { currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      setChanged(true);
    });
  }

  return (
    <>
      <PageHeader title="Account" />
      <div className="narrow">
        <section className="card">
          <dl className="rows">
            <div><dt>Email</dt><dd>{user.email}</dd></div>
            <div><dt>Role</dt><dd>{words(user.role)}</dd></div>
          </dl>
        </section>
        <form className="card" onSubmit={submit}>
          <h2>Change password</h2>
          <div className="card-body">
            <div className="columns">
              <PasswordField label="Current password" value={currentPassword} onChange={setCurrentPassword} />
              <PasswordField label="New password" isNew value={newPassword} onChange={setNewPassword} />
            </div>
            <ErrorMessage error={error} />
            {changed && <p className="notice" role="status">Password changed. Your other devices have been logged out.</p>}
            <div className="actions"><button className="button primary" disabled={busy}>Change password</button></div>
          </div>
        </form>
      </div>
    </>
  );
}
