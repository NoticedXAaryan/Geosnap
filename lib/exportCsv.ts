import { Platform } from 'react-native';

import { capturesToCsv } from './csv';
import { shareFile, writeTextFile } from './media';
import type { Capture } from './types';

/** Export records as CSV: share sheet on mobile, download on web. */
export async function exportCapturesCsv(captures: Capture[]): Promise<void> {
  const csv = capturesToCsv(captures);
  const name = `geosnap-records-${new Date().toISOString().slice(0, 10)}.csv`;
  if (Platform.OS === 'web') {
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = name;
    a.click();
    URL.revokeObjectURL(url);
    return;
  }
  const uri = await writeTextFile(name, csv);
  await shareFile(uri, { mimeType: 'text/csv', title: 'Export records' });
}
