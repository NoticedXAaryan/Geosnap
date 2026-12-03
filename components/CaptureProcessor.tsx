import { useEffect, useMemo, useRef, useState } from 'react';
import { Platform, useWindowDimensions, View } from 'react-native';
import { captureRef } from 'react-native-view-shot';

import { useCaptures } from '@/context/CapturesContext';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { makeThumbnail } from '@/lib/imaging';
import { persistFile, saveToGeoSnapAlbum } from '@/lib/media';
import { buildStamp } from '@/lib/stamp';
import { fetchWeather } from '@/lib/weather';
import type { Capture } from '@/lib/types';
import { StampedPhoto, type StampedPhotoRef } from './StampedPhoto';

const RENDER_TIMEOUT_MS = 15000;

/**
 * Finishes captures saved straight from the camera, one at a time, so the shutter never waits:
 * 1. look up the place for the frozen fix (if online lookup is on),
 * 2. render the stamped copy from the same component the viewer uses,
 * 3. add the chosen copy to the phone's GeoSnap album.
 * The stamp view sits under the app (on screen, covered) because offscreen views may not draw on Android.
 */
export function CaptureProcessor() {
  const { captures, update } = useCaptures();
  const { resolvePlace } = useAppLocation();
  const { preferences: p, loading } = usePreferences();
  const { width } = useWindowDimensions();
  const [rendering, setRendering] = useState<Capture | null>(null);
  const busy = useRef<string | null>(null);
  const viewRef = useRef<StampedPhotoRef>(null);
  const timeout = useRef<ReturnType<typeof setTimeout> | null>(null);

  const next = useMemo(() => [...captures].reverse().find((c) => c.pendingStamp), [captures]);

  const albumSave = async (c: Capture, stampedUri: string | null) => {
    if (p.librarySave === 'off' || Platform.OS === 'web' || c.albumAssetId) return null;
    const target = p.librarySave === 'stamped' ? stampedUri ?? c.uri : c.uri;
    try {
      return await saveToGeoSnapAlbum(target);
    } catch {
      return null; // Kept in GeoSnap; the viewer can still share or save it.
    }
  };

  const finish = async (c: Capture, stampedUri: string | null) => {
    if (timeout.current) clearTimeout(timeout.current);
    setRendering(null);
    const albumAssetId = await albumSave(c, stampedUri);
    const thumbUri = c.kind === 'photo' && !c.thumbUri ? await makeThumbnail(c.uri, c.id) : null;
    await update(c.id, {
      pendingStamp: false,
      stampedUri: stampedUri ?? c.stampedUri,
      ...(albumAssetId ? { albumAssetId } : {}),
      ...(thumbUri ? { thumbUri } : {}),
    });
    busy.current = null;
  };

  useEffect(() => {
    if (loading || !next || busy.current) return;
    busy.current = next.id;
    void (async () => {
      let job = next;
      if (job.fix && job.weather === undefined && p.onlineLookup) {
        const weather = await fetchWeather(job.fix.latitude, job.fix.longitude);
        job = { ...job, weather };
        await update(job.id, { weather });
      }
      if (job.fix && !job.place && p.onlineLookup) {
        try {
          const place = await resolvePlace(job.fix);
          if (place) {
            job = { ...job, place };
            await update(job.id, { place });
          }
        } catch {
          /* keep coordinates; the place can be looked up later from the viewer */
        }
      }
      // Videos have no burned-in stamp; the web has no file system for a second copy.
      if (job.kind !== 'photo' || Platform.OS === 'web') return finish(job, null);
      setRendering(job);
      timeout.current = setTimeout(() => void finish(job, null), RENDER_TIMEOUT_MS);
    })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [next?.id, loading]);

  const onLoad = async () => {
    const job = rendering;
    if (!job || !viewRef.current) return;
    try {
      // Let the stamp lay out; the map card also waits for its OpenStreetMap tiles.
      await new Promise((r) => setTimeout(r, p.overlayStyle === 'map' && p.onlineLookup ? 1800 : 60));
      const tmp = await captureRef(viewRef, { format: 'jpg', quality: 0.95, result: 'tmpfile' });
      const stampedUri = await persistFile(tmp, `${job.id}_stamped`, 'jpg');
      await finish(job, stampedUri);
    } catch {
      await finish(job, null);
    }
  };

  if (!rendering) return null;
  const aspect = rendering.width && rendering.height ? rendering.width / rendering.height : 3 / 4;
  const stamp = buildStamp(rendering, {
    style: p.overlayStyle,
    units: p.units,
    showCoordinates: p.stampShowCoordinates,
    showTime: p.stampShowTime, coordFormat: p.coordFormat, timeFormat: p.timeFormat, stampSize: p.stampSize,
  });
  return (
    <View pointerEvents="none" style={{ position: 'absolute', top: 0, left: 0, zIndex: -1 }} accessibilityElementsHidden importantForAccessibility="no-hide-descendants">
      <StampedPhoto
        ref={viewRef}
        uri={rendering.uri}
        aspectRatio={aspect}
        boxWidth={width}
        stamp={stamp}
        styleName={p.overlayStyle}
        showMap={p.onlineLookup}
        position={p.overlayPosition}
        onLoad={() => void onLoad()}
      />
    </View>
  );
}
