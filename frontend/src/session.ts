import { createContext, useContext } from 'react';
import type { User } from './api/types';

export const UserContext = createContext<User | null>(null);

/** Only for pages shown after login. */
export function useUser(): User {
  const user = useContext(UserContext);
  if (!user) throw new Error('No user is logged in');
  return user;
}
