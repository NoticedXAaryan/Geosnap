import { CATEGORY_LABELS } from './captures';
import { describePlace, toLocalIso } from './place';
import type { Capture } from './types';

/** Escape a CSV cell (RFC 4180) and neutralise spreadsheet formula injection. */
export function csvCell(value: string | number | null | undefined): string {
  if (value === null || value === undefined) return '';
  let s = String(value);
  if (typeof value === 'string' && /^[=+\-@\t\r]/.test(s)) {
    s = `'${s}`;
  }
  if (/[",\r\n]/.test(s)) {
    s = `"${s.replace(/"/g, '""')}"`;
  }
  return s;
}

export const CSV_HEADER = [
  'id',
  'kind',
  'captured_local',
  'captured_utc',
  'place_label',
  'place_status',
  'address',
  'latitude',
  'longitude',
  'accuracy_m',
  'fix_status',
  'lookup_source',
  'category',
  'note',
];

/**
 * Build a records CSV. Hidden locations are omitted entirely (no coordinates,
 * no address) so a shared file never leaks what the user chose to hide.
 */
export function capturesToCsv(captures: Capture[]): string {
  const rows = [CSV_HEADER.join(',')];
  for (const c of captures) {
    const place = describePlace(c);
    const hidden = place.kind === 'hidden';
    const fix = hidden ? null : c.fix;
    rows.push(
      [
        c.id,
        c.kind,
        toLocalIso(c.capturedAt, c.tzOffsetMinutes),
        c.capturedAt,
        hidden ? '' : place.primary,
        place.kind,
        hidden || c.override?.kind === 'coordinates' ? '' : c.place?.address ?? '',
        fix ? fix.latitude.toFixed(6) : '',
        fix ? fix.longitude.toFixed(6) : '',
        fix?.accuracy != null ? Math.round(fix.accuracy) : '',
        hidden ? '' : c.fixStatus,
        hidden ? '' : c.place?.source ?? '',
        c.category ? CATEGORY_LABELS[c.category] : '',
        c.note,
      ]
        .map(csvCell)
        .join(','),
    );
  }
  return rows.join('\r\n') + '\r\n';
}
