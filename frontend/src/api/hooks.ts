import { useCallback, useEffect, useState } from 'react';
import { get } from './client';

/** Loads one resource; pass null to load nothing. An answer that arrives after the path changed is ignored. */
export function useGet<T>(path: string | null) {
  const [state, setState] = useState<{ path: string; data?: T; error?: Error }>();
  const [version, setVersion] = useState(0);

  useEffect(() => {
    if (path === null) return;
    let current = true;
    get<T>(path).then(
      (data) => current && setState({ path, data }),
      (error: Error) => current && setState({ path, error }),
    );
    return () => {
      current = false;
    };
  }, [path, version]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  const fresh = state?.path === path ? state : undefined;
  return { data: fresh?.data, error: fresh?.error, reload };
}

/** Runs a write once at a time and keeps its error for display. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<Error>();

  async function run(action: () => Promise<unknown>) {
    if (busy) return;
    setBusy(true);
    setError(undefined);
    try {
      await action();
    } catch (e) {
      setError(e as Error);
    } finally {
      setBusy(false);
    }
  }

  const clearError = useCallback(() => setError(undefined), []);
  return { busy, error, run, clearError };
}
