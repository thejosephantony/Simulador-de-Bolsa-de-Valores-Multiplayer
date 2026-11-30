import {
  useCallback,
  useEffect,
  useRef,
  useState,
} from 'react';

export const POLLING_INTERVAL_MS =
  Number(import.meta.env.VITE_POLLING_INTERVAL_MS ?? 2000);

interface PollingState<T> {
  data: T | null;
  error: string | null;
  loading: boolean;
  lastUpdated: Date | null;
  refresh: () => Promise<void>;
}

interface RequestState<T> {
  fetcher: () => Promise<T>;
  active: boolean;
  running: boolean;
  pending: boolean;
}

export function usePolling<T>(
  fetcher: (() => Promise<T>) | null,
  intervalMs: number = POLLING_INTERVAL_MS,
): PollingState<T> {

  const [data, setData] = useState<T | null>(null);

  const [error, setError] = useState<string | null>(null);

  const [loading, setLoading] =
    useState(fetcher !== null);

  const [lastUpdated, setLastUpdated] =
    useState<Date | null>(null);

  const current =
    useRef<RequestState<T> | null>(null);

  const refresh = useCallback(async () => {

    const request = current.current;

    if (!request || !request.active) {
      return;
    }

    if (request.running) {
      request.pending = true;
      return;
    }

    request.running = true;

    try {
      do {
        request.pending = false;

        try {
          const result = await request.fetcher();

          if (!request.active) return;

          setData(result);
          setError(null);
          setLastUpdated(new Date());

        } catch (err) {

          if (!request.active) return;

          setError(
            err instanceof Error
              ? err.message
              : 'Erro desconhecido',
          );

        } finally {

          if (request.active) {
            setLoading(false);
          }
        }

      } while (request.active && request.pending);

    } finally {
      request.running = false;
    }

  }, []);

  useEffect(() => {

    setData(null);
    setError(null);
    setLastUpdated(null);

    if (!fetcher) {
      current.current = null;
      setLoading(false);
      return;
    }

    const request: RequestState<T> = {
      fetcher,
      active: true,
      running: false,
      pending: false,
    };

    current.current = request;

    setLoading(true);

    void refresh();

    return () => {
      request.active = false;

      if (current.current === request) {
        current.current = null;
      }
    };

  }, [fetcher, refresh]);

  useEffect(() => {

    if (!fetcher || intervalMs <= 0) {
      return;
    }

    const timer = window.setInterval(
      () => void refresh(),
      intervalMs,
    );

    return () => window.clearInterval(timer);

  }, [fetcher, intervalMs, refresh]);

  return {
    data,
    error,
    loading,
    lastUpdated,
    refresh,
  };
}