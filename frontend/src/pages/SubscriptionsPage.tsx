import { useSearchParams } from 'react-router';
import { useGet } from '../api/hooks';
import type { Subscription } from '../api/types';
import { NEXT_MOVE, SubscriptionTable } from '../components/SubscriptionTable';
import { Loaded, PageHeader, Tabs } from '../components/ui';
import { useUser } from '../session';

/** Investors see their own subscriptions; reviewers start with the ones waiting for them. */
export function SubscriptionsPage() {
  const { role } = useUser();
  const [params] = useSearchParams();
  const subscriptions = useGet<Subscription[]>('/subscriptions');
  const onlyWaiting = role !== 'INVESTOR' && params.get('show') !== 'all';

  return (
    <>
      <PageHeader title="Subscriptions" />
      <Loaded result={subscriptions}>
        {(all) => {
          const waiting = all.filter((s) => s.status === NEXT_MOVE[role].status);
          return (
            <>
              {role !== 'INVESTOR' && (
                <Tabs label="Show" items={[
                  { to: '/subscriptions', label: `Waiting for me (${waiting.length})`, current: onlyWaiting },
                  { to: '/subscriptions?show=all', label: `All (${all.length})`, current: !onlyWaiting },
                ]} />
              )}
              <SubscriptionTable showFund rows={onlyWaiting ? waiting : all}
                empty={onlyWaiting ? 'Nothing is waiting for you.' : 'No subscriptions yet.'} />
            </>
          );
        }}
      </Loaded>
    </>
  );
}
