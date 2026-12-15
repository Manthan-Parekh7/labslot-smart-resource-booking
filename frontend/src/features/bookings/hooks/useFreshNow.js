import { useCallback, useEffect, useState } from 'react';

const MAX_TIMEOUT_MS = 2_147_483_647;

export function useFreshNow(targetTimestamps = []) {
  const [nowMs, setNowMs] = useState(() => Date.now());

  const refreshNow = useCallback(() => {
    const current = Date.now();
    setNowMs(current);
    return current;
  }, []);

  useEffect(() => {
    const handleVisibilityOrFocus = () => {
      if (document.visibilityState === 'visible') {
        refreshNow();
      }
    };

    window.addEventListener('focus', refreshNow);
    document.addEventListener('visibilitychange', handleVisibilityOrFocus);
    return () => {
      window.removeEventListener('focus', refreshNow);
      document.removeEventListener('visibilitychange', handleVisibilityOrFocus);
    };
  }, [refreshNow]);

  // Schedule a single timeout for the earliest upcoming startTime so a page
  // left open across the start boundary updates without periodic polling.
  const earliestFutureMs = targetTimestamps.reduce((earliest, iso) => {
    if (!iso) {
      return earliest;
    }
    const ms = Date.parse(iso);
    if (Number.isNaN(ms) || ms <= nowMs) {
      return earliest;
    }
    return earliest === null || ms < earliest ? ms : earliest;
  }, null);

  useEffect(() => {
    if (earliestFutureMs === null) {
      return undefined;
    }
    const delay = earliestFutureMs - Date.now();
    if (delay <= 0) {
      refreshNow();
      return undefined;
    }
    if (delay > MAX_TIMEOUT_MS) {
      return undefined;
    }
    const timerId = window.setTimeout(refreshNow, delay + 50);
    return () => window.clearTimeout(timerId);
  }, [earliestFutureMs, refreshNow]);

  return { nowMs, refreshNow };
}
