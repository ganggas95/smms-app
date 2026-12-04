import { useCallback, useEffect, useState, type DependencyList } from "react";
import { errorMessage } from "./api";

export interface AsyncState<T> {
  data: T | null;
  error: string | null;
  loading: boolean;
}

export function useAsyncData<T>(loader: () => Promise<T>, deps: DependencyList) {
  const [state, setState] = useState<AsyncState<T>>({ data: null, error: null, loading: true });
  const [tick, setTick] = useState(0);

  useEffect(() => {
    let active = true;
    setState((current) => ({ ...current, loading: true, error: null }));
    loader()
      .then((data) => {
        if (active) setState({ data, error: null, loading: false });
      })
      .catch((error: unknown) => {
        if (active) setState({ data: null, error: errorMessage(error), loading: false });
      });
    return () => {
      active = false;
    };
    // The caller supplies the semantic dependencies; the loader is intentionally not included.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick]);

  const reload = useCallback(() => setTick((value) => value + 1), []);
  return { ...state, reload };
}

export type NoticeKind = "success" | "error" | "info" | "warning";

export interface NoticeState {
  kind: NoticeKind;
  message: string;
}

export function useNotice() {
  const [notice, setNotice] = useState<NoticeState | null>(null);
  const show = useCallback((kind: NoticeKind, message: string) => setNotice({ kind, message }), []);
  const clear = useCallback(() => setNotice(null), []);
  return { notice, show, clear };
}
