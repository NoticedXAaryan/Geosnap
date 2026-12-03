import AsyncStorage from '@react-native-async-storage/async-storage';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';

import { normalizeStored } from '@/lib/captures';
import { deleteOwnedFiles } from '@/lib/media';
import type { Capture } from '@/lib/types';

const STORAGE_KEY = 'geosnap.captures.v2';
const LEGACY_KEY = 'geosnap.media.v1';

type CapturesContextValue = {
  captures: Capture[];
  loading: boolean;
  /** Set if the index could not be read or written. */
  storageError: string | null;
  add: (capture: Capture) => Promise<void>;
  update: (id: string, patch: Partial<Capture>) => Promise<void>;
  remove: (id: string) => Promise<void>;
  get: (id: string) => Capture | undefined;
};

const CapturesContext = createContext<CapturesContextValue | null>(null);

async function loadIndex(): Promise<Capture[]> {
  const raw = await AsyncStorage.getItem(STORAGE_KEY);
  if (raw) return normalizeStored(JSON.parse(raw)).captures;
  // First run on v2: migrate v1 records. The v1 key is kept untouched so
  // a failed write can be retried on next launch.
  const legacyRaw = await AsyncStorage.getItem(LEGACY_KEY);
  if (!legacyRaw) return [];
  const { captures } = normalizeStored(JSON.parse(legacyRaw));
  await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(captures));
  return captures;
}

export function CapturesProvider({ children }: { children: React.ReactNode }) {
  const [captures, setCaptures] = useState<Capture[]>([]);
  const [loading, setLoading] = useState(true);
  const [storageError, setStorageError] = useState<string | null>(null);
  const ref = useRef<Capture[]>([]);
  // Serialise writes so rapid edits can't overwrite each other.
  const writeChain = useRef<Promise<void>>(Promise.resolve());

  useEffect(() => {
    let mounted = true;
    loadIndex()
      .then((list) => {
        if (!mounted) return;
        ref.current = list;
        setCaptures(list);
      })
      .catch((e) => mounted && setStorageError(e instanceof Error ? e.message : 'Could not read gallery'))
      .finally(() => mounted && setLoading(false));
    return () => {
      mounted = false;
    };
  }, []);

  const commit = useCallback((next: Capture[]) => {
    ref.current = next;
    setCaptures(next);
    const job = writeChain.current.then(async () => {
      try {
        await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(ref.current));
        setStorageError(null);
      } catch (e) {
        setStorageError(e instanceof Error ? e.message : 'Could not save gallery');
        throw e;
      }
    });
    writeChain.current = job.catch(() => undefined);
    return job;
  }, []);

  const add = useCallback(
    (capture: Capture) =>
      commit([capture, ...ref.current.filter((c) => c.id !== capture.id)].sort((a, b) =>
        b.capturedAt.localeCompare(a.capturedAt),
      )),
    [commit],
  );

  const update = useCallback(
    (id: string, patch: Partial<Capture>) =>
      commit(ref.current.map((c) => (c.id === id ? { ...c, ...patch, id: c.id, schema: 2 } : c))),
    [commit],
  );

  const remove = useCallback(
    async (id: string) => {
      const target = ref.current.find((c) => c.id === id);
      await commit(ref.current.filter((c) => c.id !== id));
      if (target) deleteOwnedFiles([target.uri, target.stampedUri, target.thumbUri]);
    },
    [commit],
  );

  const get = useCallback((id: string) => captures.find((c) => c.id === id), [captures]);

  const value = useMemo(
    () => ({ captures, loading, storageError, add, update, remove, get }),
    [captures, loading, storageError, add, update, remove, get],
  );

  return <CapturesContext.Provider value={value}>{children}</CapturesContext.Provider>;
}

export function useCaptures(): CapturesContextValue {
  const ctx = useContext(CapturesContext);
  if (!ctx) throw new Error('useCaptures must be used within CapturesProvider');
  return ctx;
}
