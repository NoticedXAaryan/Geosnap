import type { ShutterSnapshot } from './fix';
import type { MediaKind } from './types';

/** A just-captured, not-yet-saved item. Lives in memory only. */
export type Draft = {
  id: string;
  kind: MediaKind;
  tempUri: string;
  width?: number;
  height?: number;
  durationMs?: number;
  snapshot: ShutterSnapshot;
};

const drafts = new Map<string, Draft>();

export function putDraft(d: Draft): void {
  drafts.set(d.id, d);
}

export function getDraft(id: string | undefined): Draft | undefined {
  return id ? drafts.get(id) : undefined;
}

export function dropDraft(id: string): void {
  drafts.delete(id);
}
