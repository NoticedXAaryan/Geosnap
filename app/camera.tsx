import { CameraView, type FlashMode, useCameraPermissions, useMicrophonePermissions } from 'expo-camera';
import { Image } from 'expo-image';
import { useIsFocused, useRouter } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo, useRef, useState } from 'react';
import {
  FlatList,
  type GestureResponderEvent,
  Linking,
  PanResponder,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import Animated, {
  FadeIn,
  FadeInUp,
  FadeOutUp,
  useAnimatedStyle,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { GeotagStamp } from '@/components/GeotagStamp';
import { Glass } from '@/components/Glass';
import { Icon, type IconName } from '@/components/Icon';
import { PressableScale } from '@/components/Pressable3D';
import { Shutter } from '@/components/Shutter';
import { Button, EmptyState, IconButton, Loading, Sheet } from '@/components/ui';
import { useCaptures } from '@/context/CapturesContext';
import { useLiveLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useTheme } from '@/context/ThemeContext';
import { brandImages } from '@/lib/assets';
import { formatZoom, pickBestPictureSize, pinchZoom, ratioForZoom, ULTRA_WIDE_LENS, ZOOM_PRESETS, zoomForRatio } from '@/lib/cameraQuality';
import { createCaptureId } from '@/lib/captures';
import { putDraft } from '@/lib/drafts';
import { type ShutterSnapshot, snapshotAtShutter } from '@/lib/fix';
import { buildGpsExif } from '@/lib/geo';
import { haptic } from '@/lib/haptics';
import { cropToAspect } from '@/lib/imaging';
import { persistFile } from '@/lib/media';
import { pressScale, spring, timing } from '@/lib/motion';
import { buildCameraChip, type ChipStatus, describePlace } from '@/lib/place';
import { buildStamp } from '@/lib/stamp';
import { camera as cam, fonts, radius, spacing } from '@/lib/theme';
import type { CameraAspect, CameraTimer, Capture, CaptureMode, Preferences } from '@/lib/types';

const FLASH_ORDER: FlashMode[] = ['auto', 'on', 'off'];
const FLASH_ICON: Record<string, IconName> = { off: 'flashOff', on: 'flashOn', auto: 'flashAuto' };
const CHIP_DOT: Record<ChipStatus, string> = {
  ready: '#8FCB8F',
  near: '#F2E6B8',
  coords: '#F2E6B8',
  getting: '#F4C15D',
  stale: '#F4C15D',
  off: 'rgba(255,255,255,0.5)',
  unavailable: '#FF8A6E',
};
const ASPECT_LABEL: Record<CameraAspect, string> = { '4:3': '3:4', '16:9': '9:16', '1:1': '1:1' };
const NEXT_ASPECT: Record<CameraAspect, CameraAspect> = { '4:3': '16:9', '16:9': '1:1', '1:1': '4:3' };
const VIDEO_LABEL: Record<Preferences['videoQuality'], string> = { '720p': '720p', '1080p': '1080p', '2160p': '4K' };
const NEXT_VIDEO: Record<Preferences['videoQuality'], Preferences['videoQuality']> = { '720p': '1080p', '1080p': '2160p', '2160p': '720p' };
const sensorOf = (a: CameraAspect): '4:3' | '16:9' => (a === '16:9' ? '16:9' : '4:3');
const MODE_W = 88;
/** Top: status row + quick settings row. Bottom: zoom, mode, shutter row, pull tab. */
const TOP_H = 118;
const BOTTOM_H = 236;

function useNow(intervalMs: number, active: boolean): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!active) return;
    const t = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(t);
  }, [intervalMs, active]);
  return now;
}

export default function CameraScreen() {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { width: W, height: H } = useWindowDimensions();
  const isFocused = useIsFocused();
  const cameraRef = useRef<CameraView>(null);
  const [cameraPermission, requestCameraPermission] = useCameraPermissions();
  const [micPermission, requestMicPermission] = useMicrophonePermissions();
  const { preferences: p, update } = usePreferences();
  const { captures, add } = useCaptures();
  const location = useLiveLocation('camera', isFocused);
  const now = useNow(1000, isFocused);

  const [facing, setFacing] = useState<'back' | 'front'>('back');
  const [mode, setMode] = useState<CaptureMode>(p.defaultMode);
  const [ready, setReady] = useState(false);
  const [recording, setRecording] = useState(false);
  const [recordStart, setRecordStart] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [countdown, setCountdown] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [zoom, setZoom] = useState(0);
  const [torch, setTorch] = useState(false);
  const [focusLocked, setFocusLocked] = useState(false);
  const [pictureSize, setPictureSize] = useState<string | undefined>();
  const [lenses, setLenses] = useState<string[]>([]);
  const [lens, setLens] = useState<string | undefined>(undefined);
  const [shutterBlink, setShutterBlink] = useState(false);
  const [panelOpen, setPanelOpen] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [captureCount, setCaptureCount] = useState(0);
  const pinch = useRef<{ d0: number; z0: number } | null>(null);
  const countdownTimer = useRef<ReturnType<typeof setInterval> | null>(null);
  const availableSizes = useRef<string[] | null>(null);
  const modeX = useSharedValue(0);
  const thumbPop = useSharedValue(1);
  const chevron = useSharedValue(0);

  const flash = p.flashMode as FlashMode;
  const last = captures[0];
  const ultraWide = lenses.find((l) => l === ULTRA_WIDE_LENS) ?? null;
  const useUltraWide = !!lens && lens === ultraWide;

  /* ---------- Layout: the frame sits between the top controls and the bottom controls ---------- */
  const topH = insets.top + TOP_H;
  const bottomH = BOTTOM_H + insets.bottom;
  const aspect = mode === 'video' ? '16:9' : sensorOf(p.cameraAspect);
  const ratio = mode === 'photo' && p.cameraAspect === '1:1' ? 1 : aspect === '16:9' ? 16 / 9 : 4 / 3;
  const free = H - topH - bottomH;
  const fullBleed = Math.min(W - 16, free / ratio) < W * 0.8;
  const vfW = fullBleed ? W : Math.min(W - 16, free / ratio);
  const vfH = fullBleed ? Math.min(W * ratio, H) : vfW * ratio;
  const vfTop = fullBleed ? Math.max(0, (H - vfH) / 2) : topH + Math.max(0, (free - vfH) / 2);
  const bottomInset = fullBleed ? Math.max(0, vfTop + vfH - (H - bottomH)) : 0;

  useEffect(() => () => {
    if (countdownTimer.current) clearInterval(countdownTimer.current);
  }, []);
  useEffect(() => {
    if (availableSizes.current) setPictureSize(pickBestPictureSize(availableSizes.current, sensorOf(p.cameraAspect)));
  }, [p.cameraAspect]);
  useEffect(() => {
    modeX.value = withSpring(mode === 'video' ? MODE_W : 0, spring.snappy);
  }, [mode, modeX]);
  useEffect(() => {
    chevron.value = withSpring(panelOpen ? 1 : 0, spring.snappy);
  }, [panelOpen, chevron]);
  // A new shot lands: the thumbnail pops instead of a toast.
  useEffect(() => {
    if (!last) return;
    thumbPop.value = withSequence(withTiming(1.16, timing.micro), withSpring(1, spring.release));
  }, [last?.id, thumbPop]); // eslint-disable-line react-hooks/exhaustive-deps

  const onCameraReady = async () => {
    setReady(true);
    try {
      const sizes = (await cameraRef.current?.getAvailablePictureSizesAsync()) ?? null;
      availableSizes.current = sizes;
      setPictureSize(pickBestPictureSize(sizes, sensorOf(p.cameraAspect)));
    } catch {
      setPictureSize(undefined);
    }
    if (Platform.OS === 'ios') {
      try {
        const list = ((await cameraRef.current?.getAvailableLensesAsync()) ?? []).map((l) => l.deviceType);
        setLenses(list);
      } catch {
        setLenses([]);
      }
    }
  };

  const chip = buildCameraChip({ permission: location.permission, fix: location.fix, place: location.place, error: location.error, units: p.units, now });
  const liveStamp = useMemo(() => {
    const snap = snapshotAtShutter({ fix: location.fix, place: location.place, permission: location.permission, now: new Date(now) });
    return buildStamp(
      { ...snap, override: null },
      { style: p.overlayStyle, units: p.units, showCoordinates: p.stampShowCoordinates, showTime: p.stampShowTime, coordFormat: p.coordFormat, timeFormat: p.timeFormat, stampSize: p.stampSize },
    );
  }, [location.fix, location.place, location.permission, now, p]);

  const onLocationPress = async () => {
    if (location.permission === 'denied') await Linking.openSettings().catch(() => undefined);
    else if (location.permission !== 'granted') await location.requestPermission();
  };

  /** Save straight to Photos; CaptureProcessor adds the place, stamped copy and thumbnail in the background. */
  const quickSave = async (draft: { id: string; kind: 'photo' | 'video'; tempUri: string; width?: number; height?: number; durationMs?: number; snapshot: ShutterSnapshot }) => {
    const uri = await persistFile(draft.tempUri, draft.id, draft.kind === 'photo' ? 'jpg' : 'mp4');
    const capture: Capture = {
      schema: 2,
      id: draft.id,
      kind: draft.kind,
      uri,
      stampedUri: null,
      width: draft.width,
      height: draft.height,
      durationMs: draft.durationMs,
      capturedAt: draft.snapshot.capturedAt,
      tzOffsetMinutes: draft.snapshot.tzOffsetMinutes,
      fix: draft.snapshot.fix,
      fixStatus: draft.snapshot.fixStatus,
      fixAgeMs: draft.snapshot.fixAgeMs,
      place: draft.snapshot.place,
      override: null,
      note: '',
      category: null,
      albumAssetId: null,
      pendingStamp: true,
    };
    await add(capture);
    haptic('success');
  };

  const handleShot = (draft: Parameters<typeof quickSave>[0]) => {
    if (p.reviewAfterCapture) {
      putDraft(draft);
      router.push({ pathname: '/preview', params: { draft: draft.id } });
      return;
    }
    // Not awaited: the shutter is free again as soon as the camera returns the frame.
    quickSave(draft).catch((e) => setError(e instanceof Error ? e.message : 'Could not save the photo.'));
  };

  const takePhoto = async () => {
    if (!cameraRef.current) return;
    setCaptureCount((n) => n + 1);
    // Freeze location at the exact shutter moment, before any async camera work.
    const snapshot = snapshotAtShutter({ fix: location.fix, place: location.place, permission: location.permission });
    const id = createCaptureId();
    setBusy(true);
    setShutterBlink(true);
    setTimeout(() => setShutterBlink(false), 110);
    try {
      const photo = await cameraRef.current.takePictureAsync({
        quality: p.photoQuality === 'max' ? 1 : 0.82,
        shutterSound: p.shutterSound,
        exif: true,
        additionalExif: snapshot.fix ? buildGpsExif(snapshot.fix) : undefined,
      });
      if (!photo?.uri) throw new Error('The camera did not return a photo.');
      let shot = { uri: photo.uri, width: photo.width, height: photo.height };
      if (p.cameraAspect === '1:1') shot = await cropToAspect(photo.uri, photo.width, photo.height, 1);
      handleShot({ id, kind: 'photo', tempUri: shot.uri, width: shot.width, height: shot.height, snapshot });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Capture failed');
    } finally {
      setBusy(false);
    }
  };

  const toggleRecording = async () => {
    if (!cameraRef.current) return;
    if (recording) {
      cameraRef.current.stopRecording();
      return;
    }
    if (p.recordAudio && !micPermission?.granted) {
      const res = await requestMicPermission();
      if (!res.granted) setError('Microphone is off, so this video has no sound. Turn it on in Settings → Permissions.');
    }
    const snapshot = snapshotAtShutter({ fix: location.fix, place: location.place, permission: location.permission });
    const id = createCaptureId();
    const started = Date.now();
    setRecording(true);
    setRecordStart(started);
    try {
      const video = await cameraRef.current.recordAsync({ maxDuration: 600 });
      if (!video?.uri) throw new Error('Recording failed.');
      handleShot({ id, kind: 'video', tempUri: video.uri, durationMs: Date.now() - started, snapshot });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Recording failed');
    } finally {
      setRecording(false);
      setRecordStart(null);
    }
  };

  const cancelCountdown = () => {
    if (countdownTimer.current) clearInterval(countdownTimer.current);
    countdownTimer.current = null;
    setCountdown(null);
  };

  const onShutter = () => {
    if (!ready || busy) return;
    setError(null);
    setPanelOpen(false);
    if (mode === 'video') return void toggleRecording();
    if (countdown != null) return cancelCountdown();
    if (!p.cameraTimer) return void takePhoto();
    let left: number = p.cameraTimer;
    setCountdown(left);
    countdownTimer.current = setInterval(() => {
      left -= 1;
      if (left <= 0) {
        cancelCountdown();
        void takePhoto();
      } else setCountdown(left);
    }, 1000);
  };

  const onTouchMove = (e: GestureResponderEvent) => {
    const t = e.nativeEvent.touches;
    if (t.length !== 2) return;
    const d = Math.hypot(t[0].pageX - t[1].pageX, t[0].pageY - t[1].pageY);
    if (!pinch.current) pinch.current = { d0: d, z0: zoom };
    setLens(undefined);
    setZoom(pinchZoom(pinch.current.z0, pinch.current.d0, d));
  };
  const onTouchEnd = () => {
    pinch.current = null;
  };

  const close = () => (router.canGoBack() ? router.back() : router.replace('/(tabs)'));

  const modeStyle = useAnimatedStyle(() => ({ transform: [{ translateX: modeX.value }] }));
  const thumbStyle = useAnimatedStyle(() => ({ transform: [{ scale: thumbPop.value }] }));
  const chevronStyle = useAnimatedStyle(() => ({ transform: [{ rotate: `${chevron.value * 180}deg` }] }));

  /* ---------- Permission states ---------- */
  if (!cameraPermission) {
    return (
      <View style={[styles.fill, { backgroundColor: cam.bg }]} testID="camera-screen">
        <Loading />
      </View>
    );
  }
  if (!cameraPermission.granted) {
    const blocked = !cameraPermission.canAskAgain;
    return (
      <CameraPermissionGate
        blocked={blocked}
        onAllow={() => (blocked ? void Linking.openSettings() : void requestCameraPermission())}
        onAll={() => router.push('/permissions')}
        onClose={close}
      />
    );
  }

  const ratioNow = useUltraWide ? 0.5 : ratioForZoom(zoom);
  const recordSeconds = recordStart ? Math.max(0, Math.floor((now - recordStart) / 1000)) : 0;
  const mmss = `${String(Math.floor(recordSeconds / 60)).padStart(2, '0')}:${String(recordSeconds % 60).padStart(2, '0')}`;
  const zoomSteps: number[] = [...(ultraWide && facing === 'back' ? [0.5] : []), ...ZOOM_PRESETS];
  const setZoomStep = (r: number) => {
    haptic('selection');
    if (r === 0.5 && ultraWide) {
      setLens(ultraWide);
      setZoom(0);
    } else {
      setLens(undefined);
      setZoom(zoomForRatio(r));
    }
  };

  return (
    <View style={styles.container} testID="camera-screen">
      <StatusBar style="light" />
      {/* Viewfinder: exactly the saved frame, stamp included */}
      <View
        style={[styles.viewfinder, { top: vfTop, left: (W - vfW) / 2, width: vfW, height: vfH }, !fullBleed && styles.viewfinderCard]}
        onTouchMove={onTouchMove}
        onTouchEnd={onTouchEnd}
        onTouchCancel={onTouchEnd}>
        {isFocused ? (
          <CameraView
            ref={cameraRef}
            style={StyleSheet.absoluteFill}
            facing={facing}
            flash={mode === 'photo' ? flash : 'off'}
            enableTorch={torch}
            mode={mode === 'video' ? 'video' : 'picture'}
            ratio={aspect}
            pictureSize={mode === 'photo' ? pictureSize : undefined}
            zoom={useUltraWide ? 0 : zoom}
            autofocus={focusLocked ? 'on' : 'off'}
            mirror={facing === 'front' && p.mirrorFront}
            selectedLens={facing === 'back' ? lens : undefined}
            videoQuality={p.videoQuality}
            videoStabilizationMode={p.stabilization}
            mute={!p.recordAudio}
            animateShutter={false}
            onCameraReady={onCameraReady}
            onMountError={(e) => setError(e.message)}
          />
        ) : null}
        {p.cameraGrid ? (
          <View style={StyleSheet.absoluteFill} pointerEvents="none">
            {[1, 2].map((i) => (
              <View key={`v${i}`} style={[styles.gridLine, { left: `${(i * 100) / 3}%`, top: 0, bottom: 0, width: StyleSheet.hairlineWidth }]} />
            ))}
            {[1, 2].map((i) => (
              <View key={`h${i}`} style={[styles.gridLine, { top: `${(i * 100) / 3}%`, left: 0, right: 0, height: StyleSheet.hairlineWidth }]} />
            ))}
          </View>
        ) : null}
        {p.cameraShowStamp ? (
          <View style={[StyleSheet.absoluteFill, { bottom: bottomInset }]} pointerEvents="none">
            <GeotagStamp content={liveStamp} styleName={p.overlayStyle} position={p.overlayPosition} scale={vfW / 360} showMap={p.onlineLookup} />
          </View>
        ) : null}
        {countdown != null ? (
          <View style={styles.countdown} pointerEvents="none" accessibilityLiveRegion="assertive">
            <Text style={styles.countdownText}>{countdown}</Text>
          </View>
        ) : null}
        {shutterBlink ? <View style={[StyleSheet.absoluteFill, { backgroundColor: '#000' }]} pointerEvents="none" /> : null}
      </View>

      {/* Top: status row + quick settings; the chevron opens the full pro panel */}
      <View style={[styles.top, { paddingTop: insets.top + 8 }, fullBleed && styles.scrim]}>
        <View style={styles.statusRow}>
          <IconButton icon="close" label="Close camera" variant="camera" onPress={close} testID="camera-close" disabled={recording} />
          {recording ? (
            <View style={styles.recBadge} accessibilityLiveRegion="polite">
              <View style={styles.recDot} />
              <Text style={styles.recText}>{mmss}</Text>
            </View>
          ) : (
            <Pressable onPress={onLocationPress} style={styles.locPill} accessibilityRole="button" accessibilityLabel={`Location: ${chip.label}`} testID="location-status-chip">
              <Icon name="pin" filled size={14} color={CHIP_DOT[chip.status]} />
              <Text style={styles.locText} numberOfLines={1}>
                {location.permission === 'unknown' ? 'Tap to turn on location' : chip.label}
              </Text>
            </Pressable>
          )}
          <PressableScale onPress={() => setPanelOpen((v) => !v)} scaleTo={pressScale.icon} haptic="selection" accessibilityRole="button" accessibilityLabel={panelOpen ? 'Fewer camera settings' : 'More camera settings'} accessibilityState={{ expanded: panelOpen }} testID="camera-settings">
            <Glass style={styles.roundBtn} tint="dark" material="thin">
              <Animated.View style={chevronStyle}>
                <Icon name="chevronDown" size={20} color="#FFFFFF" />
              </Animated.View>
            </Glass>
          </PressableScale>
        </View>
        <View style={styles.quickRow}>
          {mode === 'photo' ? (
            <Quick icon={FLASH_ICON[flash] ?? 'flashOff'} label={flash === 'auto' ? 'Auto' : flash === 'on' ? 'On' : 'Off'} active={flash !== 'off'} onPress={() => void update({ flashMode: FLASH_ORDER[(FLASH_ORDER.indexOf(flash) + 1) % 3] as 'off' | 'on' | 'auto' })} testID="flash-button" a11y="Flash" />
          ) : (
            <Quick icon="video" label={VIDEO_LABEL[p.videoQuality]} active onPress={() => void update({ videoQuality: NEXT_VIDEO[p.videoQuality] })} testID="video-quality" a11y="Video resolution" />
          )}
          <Quick icon={torch ? 'torchOn' : 'torchOff'} label="Light" active={torch} onPress={() => setTorch((x) => !x)} testID="torch-button" a11y="Flashlight" />
          {mode === 'photo' ? (
            <Quick icon="aspect" label={ASPECT_LABEL[p.cameraAspect]} active onPress={() => void update({ cameraAspect: NEXT_ASPECT[p.cameraAspect] })} testID="pro-ratio" a11y="Photo shape" />
          ) : (
            <Quick icon="mic" label={p.recordAudio ? 'Sound' : 'Muted'} active={p.recordAudio} onPress={() => void update({ recordAudio: !p.recordAudio })} testID="record-audio" a11y="Record sound" />
          )}
          <Quick icon="timer" label={p.cameraTimer ? `${p.cameraTimer}s` : 'Off'} active={!!p.cameraTimer} onPress={() => void update({ cameraTimer: (p.cameraTimer === 0 ? 3 : p.cameraTimer === 3 ? 10 : 0) as CameraTimer })} testID="pro-timer" a11y="Self-timer" disabled={mode === 'video'} />
          <Quick icon="grid" label="Grid" active={p.cameraGrid} onPress={() => void update({ cameraGrid: !p.cameraGrid })} testID="pro-grid" a11y="Grid lines" />
        </View>
      </View>

      {panelOpen ? (
        <Animated.View entering={FadeInUp.springify().damping(22).stiffness(260)} exiting={FadeOutUp.duration(140)} style={[styles.panelWrap, { top: topH - 4 }]}>
          <ProPanel
            mode={mode}
            zoom={zoom}
            ratioNow={ratioNow}
            onZoom={(z) => {
              setLens(undefined);
              setZoom(z);
            }}
            focusLocked={focusLocked}
            onFocus={(locked) => {
              haptic('selection');
              setFocusLocked(locked);
            }}
            lenses={facing === 'back' ? lenses : []}
            lens={lens}
            onLens={(l) => {
              setLens(l);
              setZoom(0);
            }}
            onAllSettings={() => {
              setPanelOpen(false);
              router.push('/settings');
            }}
          />
        </Animated.View>
      ) : null}

      {error ? (
        <Pressable style={[styles.error, { top: topH + 8 }]} onPress={() => setError(null)} accessibilityRole="alert">
          <Text style={styles.errorText}>{error}</Text>
        </Pressable>
      ) : null}

      {/* Bottom: zoom steps, photo/video, shutter row, pull tab to recent photos */}
      <View style={[styles.bottom, { height: bottomH, paddingBottom: insets.bottom + 6 }, fullBleed && styles.scrim]}>
        <View style={styles.zoomRow} accessibilityRole="radiogroup" accessibilityLabel="Zoom">
          {zoomSteps.map((r, i) => {
            const nextStep = zoomSteps[i + 1] ?? Infinity;
            const active = r === 0.5 ? useUltraWide : !useUltraWide && ratioNow >= r - 0.05 && ratioNow < nextStep - 0.05;
            const label = active && r !== 0.5 && Math.abs(ratioNow - r) > 0.05 ? formatZoom(ratioNow) : r === 0.5 ? '.5' : `${r}${active ? '×' : ''}`;
            return (
              <Pressable key={r} onPress={() => setZoomStep(r)} style={[styles.zoomChip, active && styles.zoomChipActive]} accessibilityRole="radio" accessibilityState={{ checked: active }} aria-checked={active} accessibilityLabel={`Zoom ${r}×`} testID={r === 1 ? 'zoom-reset' : `zoom-${r}`}>
                <Text style={[styles.zoomText, active && styles.zoomTextActive]}>{label}</Text>
              </Pressable>
            );
          })}
        </View>

        <Glass style={styles.modes} tint="dark">
          <Animated.View pointerEvents="none" style={[styles.modeIndicator, modeStyle]} />
          {(['photo', 'video'] as const).map((m) => (
            <Pressable
              key={m}
              accessibilityRole="radio"
              accessibilityState={{ checked: mode === m, disabled: recording }}
              aria-checked={mode === m}
              disabled={recording || countdown != null}
              onPress={() => {
                if (m !== mode) haptic('selection');
                setMode(m);
                setZoom(0);
                setLens(undefined);
              }}
              hitSlop={8}
              style={styles.modeBtn}
              testID={`mode-${m}`}>
              <Text style={[styles.modeText, mode === m && styles.modeTextActive]}>{m === 'photo' ? 'PHOTO' : 'VIDEO'}</Text>
            </Pressable>
          ))}
        </Glass>

        <View style={styles.controlsRow}>
          <Animated.View style={thumbStyle}>
            <PressableScale
              scaleTo={pressScale.icon}
              style={styles.thumb}
              onPress={() => (last ? router.push(`/media/${last.id}`) : setDrawerOpen(true))}
              accessibilityRole="button"
              accessibilityLabel={last ? 'Open the last photo' : 'Recent photos'}
              disabled={recording}
              testID="last-capture">
              {last && last.kind === 'photo' ? (
                <Image source={{ uri: last.thumbUri ?? last.uri }} style={StyleSheet.absoluteFill} contentFit="cover" accessibilityLabel="Last photo" />
              ) : (
                <Icon name={last ? 'video' : 'gallery'} size={22} color="#FFFFFF" />
              )}
            </PressableScale>
          </Animated.View>

          <Shutter
            state={mode === 'photo' ? (countdown != null ? 'countdown' : 'photo') : recording ? 'recording' : 'video'}
            busy={busy}
            disabled={!ready}
            captureKey={captureCount}
            onPress={onShutter}
            accessibilityLabel={mode === 'photo' ? (countdown != null ? 'Cancel timer' : p.cameraTimer ? `Take photo in ${p.cameraTimer} seconds` : 'Take photo') : recording ? 'Stop recording' : 'Start recording'}
          />

          <PressableScale
            scaleTo={pressScale.icon}
            haptic="selection"
            onPress={() => {
              setFacing((f) => (f === 'back' ? 'front' : 'back'));
              setLens(undefined);
              setZoom(0);
            }}
            disabled={recording}
            accessibilityRole="button"
            accessibilityLabel="Switch camera"
            testID="flip-camera">
            <Glass style={styles.flip} tint="dark" material="thin">
              <Icon name="flip" size={24} color="#FFFFFF" />
            </Glass>
          </PressableScale>
        </View>

        <PressableScale onPress={() => setDrawerOpen(true)} disabled={recording} haptic="selection" accessibilityRole="button" accessibilityLabel="Show recent photos" testID="camera-back-tab">
          <View style={styles.pullTab}>
            <View style={styles.pullBar} />
            <Icon name="chevronUp" size={18} color="rgba(255,255,255,0.8)" />
          </View>
        </PressableScale>
      </View>

      <RecentDrawer
        visible={drawerOpen}
        items={captures}
        onClose={() => setDrawerOpen(false)}
        onOpen={(id) => {
          setDrawerOpen(false);
          router.push(`/media/${id}`);
        }}
        onAll={() => {
          setDrawerOpen(false);
          close();
        }}
      />
    </View>
  );
}

/** Quick setting: icon over a short value; yellow when on. */
function Quick({ icon, label, active, onPress, testID, a11y, disabled }: { icon: IconName; label: string; active?: boolean; onPress: () => void; testID?: string; a11y: string; disabled?: boolean }) {
  return (
    <PressableScale onPress={onPress} disabled={disabled} scaleTo={pressScale.icon} haptic="selection" accessibilityRole="button" accessibilityLabel={`${a11y}: ${label}`} accessibilityState={{ disabled, selected: active }} style={[styles.quick, disabled && { opacity: 0.35 }]} testID={testID}>
      <Icon name={icon} size={20} color={active ? cam.selected : '#FFFFFF'} />
      <Text style={[styles.quickText, active && { color: cam.selected }]} numberOfLines={1}>
        {label}
      </Text>
    </PressableScale>
  );
}

/** Drop-down panel with every control the camera engine really exposes. */
function ProPanel({
  mode,
  zoom,
  ratioNow,
  onZoom,
  focusLocked,
  onFocus,
  lenses,
  lens,
  onLens,
  onAllSettings,
}: {
  mode: CaptureMode;
  zoom: number;
  ratioNow: number;
  onZoom: (z: number) => void;
  focusLocked: boolean;
  onFocus: (locked: boolean) => void;
  lenses: string[];
  lens: string | undefined;
  onLens: (l: string | undefined) => void;
  onAllSettings: () => void;
}) {
  const { preferences: p, update } = usePreferences();
  return (
    <Glass style={styles.panel} tint="dark" material="thick" testID="camera-pro-panel">
      <PanelRow label="Zoom" value={formatZoom(ratioNow)}>
        <ZoomSlider value={zoom} onChange={onZoom} />
      </PanelRow>
      <PanelRow label="Focus">
        <Seg options={[{ v: 'auto', l: 'Auto' }, { v: 'lock', l: 'Lock' }]} value={focusLocked ? 'lock' : 'auto'} onChange={(v) => onFocus(v === 'lock')} testID="focus-mode" />
      </PanelRow>
      {lenses.length > 1 ? (
        <PanelRow label="Lens">
          <Seg
            options={[{ v: 'auto', l: 'Auto' }, ...lenses.map((l) => ({ v: l, l: lensName(l) }))]}
            value={lens ?? 'auto'}
            onChange={(v) => onLens(v === 'auto' ? undefined : v)}
            testID="lens"
          />
        </PanelRow>
      ) : null}
      {mode === 'photo' ? (
        <PanelRow label="Quality">
          <Seg options={[{ v: 'max', l: 'Best' }, { v: 'balanced', l: 'Smaller files' }]} value={p.photoQuality} onChange={(v) => void update({ photoQuality: v as Preferences['photoQuality'] })} testID="photo-quality" />
        </PanelRow>
      ) : (
        <>
          <PanelRow label="Resolution">
            <Seg options={[{ v: '720p', l: '720p' }, { v: '1080p', l: '1080p' }, { v: '2160p', l: '4K' }]} value={p.videoQuality} onChange={(v) => void update({ videoQuality: v as Preferences['videoQuality'] })} testID="video-res" />
          </PanelRow>
          <PanelRow label="Stabilise">
            <Seg
              options={[{ v: 'off', l: 'Off' }, { v: 'standard', l: 'Standard' }, ...(Platform.OS === 'ios' ? [{ v: 'cinematic', l: 'Cinematic' }] : []), { v: 'auto', l: 'Auto' }]}
              value={p.stabilization}
              onChange={(v) => void update({ stabilization: v as Preferences['stabilization'] })}
              testID="stabilization"
            />
          </PanelRow>
        </>
      )}
      <PanelRow label="Shutter sound">
        <Seg options={[{ v: 'on', l: 'On' }, { v: 'off', l: 'Off' }]} value={p.shutterSound ? 'on' : 'off'} onChange={(v) => void update({ shutterSound: v === 'on' })} testID="shutter-sound" />
      </PanelRow>
      <PanelRow label="Stamp preview">
        <Seg options={[{ v: 'on', l: 'On' }, { v: 'off', l: 'Off' }]} value={p.cameraShowStamp ? 'on' : 'off'} onChange={(v) => void update({ cameraShowStamp: v === 'on' })} testID="stamp-preview" />
      </PanelRow>
      <Text style={styles.panelNote}>Phone lenses have a fixed aperture. Manual ISO, shutter speed and white balance aren’t available in this camera engine yet.</Text>
      <Button label="All settings" variant="tonal" compact icon="settings" onPress={onAllSettings} testID="camera-all-settings" />
    </Glass>
  );
}

function lensName(deviceType: string): string {
  if (/UltraWide/i.test(deviceType)) return 'Ultra wide';
  if (/Telephoto/i.test(deviceType)) return 'Tele';
  if (/WideAngle/i.test(deviceType)) return 'Wide';
  return deviceType.replace(/AVCaptureDeviceTypeBuiltIn/, '').replace(/Camera$/, '');
}

function PanelRow({ label, value, children }: { label: string; value?: string; children: React.ReactNode }) {
  return (
    <View style={styles.panelRow}>
      <View style={styles.panelLabelRow}>
        <Text style={styles.panelLabel}>{label}</Text>
        {value ? <Text style={styles.panelValue}>{value}</Text> : null}
      </View>
      {children}
    </View>
  );
}

function Seg({ options, value, onChange, testID }: { options: { v: string; l: string }[]; value: string; onChange: (v: string) => void; testID?: string }) {
  return (
    <View style={styles.seg} accessibilityRole="radiogroup">
      {options.map((o) => {
        const on = o.v === value;
        return (
          <Pressable
            key={o.v}
            onPress={() => {
              if (!on) haptic('selection');
              onChange(o.v);
            }}
            accessibilityRole="radio"
            accessibilityState={{ checked: on }}
            aria-checked={on}
            style={[styles.segBtn, on && styles.segBtnOn]}
            testID={testID ? `${testID}-${o.v}` : undefined}>
            <Text style={[styles.segText, on && styles.segTextOn]} numberOfLines={1}>
              {o.l}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

/** Drag or tap anywhere on the track to set zoom (0–1 of the lens's range). */
function ZoomSlider({ value, onChange }: { value: number; onChange: (z: number) => void }) {
  const [w, setW] = useState(1);
  const set = (x: number) => onChange(Math.min(1, Math.max(0, x / w)));
  const responder = useMemo(
    () =>
      PanResponder.create({
        onStartShouldSetPanResponder: () => true,
        onMoveShouldSetPanResponder: () => true,
        onPanResponderGrant: (e) => set(e.nativeEvent.locationX),
        onPanResponderMove: (e) => set(e.nativeEvent.locationX),
      }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [w],
  );
  return (
    <View style={styles.slider} onLayout={(e) => setW(e.nativeEvent.layout.width)} {...responder.panHandlers} accessibilityRole="adjustable" accessibilityLabel="Zoom" accessibilityValue={{ min: 0, max: 100, now: Math.round(value * 100) }} testID="zoom-slider">
      <View style={styles.sliderTrack} />
      <View style={[styles.sliderFill, { width: `${value * 100}%` }]} />
      <View style={[styles.sliderKnob, { left: `${value * 100}%` }]} />
    </View>
  );
}

/** Pull tab drawer: recent photos; tap one to open it. */
function RecentDrawer({ visible, items, onClose, onOpen, onAll }: { visible: boolean; items: Capture[]; onClose: () => void; onOpen: (id: string) => void; onAll: () => void }) {
  const { t } = useTheme();
  const { width } = useWindowDimensions();
  const size = (Math.min(width, 640) - spacing.lg * 2 - 12) / 3;
  return (
    <Sheet visible={visible} onClose={onClose} title="Recent" testID="recent-drawer">
      {items.length ? (
        <FlatList
          data={items.slice(0, 30)}
          keyExtractor={(x) => x.id}
          numColumns={3}
          scrollEnabled={false}
          columnWrapperStyle={{ gap: 6 }}
          contentContainerStyle={{ gap: 6 }}
          renderItem={({ item, index }) => (
            <Animated.View entering={FadeIn.duration(180).delay(Math.min(index, 9) * 25)}>
              <PressableScale scaleTo={pressScale.tile} onPress={() => onOpen(item.id)} accessibilityRole="button" accessibilityLabel={`Open ${describePlace(item).primary}`} testID={`recent-${item.id}`}>
                <View style={{ width: size, height: size * 1.2, borderRadius: radius.thumb, overflow: 'hidden', backgroundColor: '#222' }}>
                  {item.kind === 'photo' ? (
                    <Image source={{ uri: item.thumbUri ?? item.uri }} style={StyleSheet.absoluteFill} contentFit="cover" accessibilityLabel={describePlace(item).primary} />
                  ) : (
                    <View style={[StyleSheet.absoluteFill, { alignItems: 'center', justifyContent: 'center' }]}>
                      <Icon name="play" size={24} color="#FFFFFF" />
                    </View>
                  )}
                </View>
              </PressableScale>
            </Animated.View>
          )}
        />
      ) : (
        <Text style={t.caption}>Photos you take appear here.</Text>
      )}
      <Button label="All photos" icon="gallery" onPress={onAll} testID="recent-open-photos" />
    </Sheet>
  );
}

function CameraPermissionGate({ blocked, onAllow, onAll, onClose }: { blocked: boolean; onAllow: () => void; onAll: () => void; onClose: () => void }) {
  const { c } = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.fill, { backgroundColor: c.background, paddingTop: insets.top }]} testID="camera-screen">
      <View style={{ flexDirection: 'row', justifyContent: 'flex-end', padding: spacing.sm }}>
        <IconButton icon="close" label="Close camera" onPress={onClose} testID="camera-close" />
      </View>
      <EmptyState
        image={<Image source={brandImages.captureIntro} style={{ width: 200, height: 200 }} contentFit="contain" accessibilityLabel="Camera illustration" />}
        title="Allow camera access"
        body={blocked ? 'Camera access is turned off for GeoSnap. Turn it on in your phone’s settings, then come back.' : 'GeoSnap needs the camera to take photos and videos. Nothing leaves your phone unless you share it.'}
        action={
          <View style={{ gap: spacing.sm, alignItems: 'center' }}>
            <Button label={blocked ? 'Open settings' : 'Allow camera'} icon="camera" onPress={onAllow} testID="camera-permission-button" />
            <Button label="Review all permissions" variant="text" onPress={onAll} testID="camera-all-permissions" />
            <Button label="Go to Photos" variant="text" onPress={onClose} testID="camera-open-photos" />
          </View>
        }
      />
    </View>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  container: { flex: 1, backgroundColor: cam.bg },
  scrim: { backgroundColor: 'rgba(0,0,0,0.42)' },
  top: { position: 'absolute', top: 0, left: 0, right: 0, paddingHorizontal: spacing.md, gap: 8, zIndex: 4 },
  statusRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, height: 48 },
  roundBtn: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
  locPill: { flex: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6, height: 40, borderRadius: radius.pill, paddingHorizontal: spacing.md, backgroundColor: 'rgba(255,255,255,0.08)' },
  locText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 13, flexShrink: 1 },
  quickRow: { flexDirection: 'row', justifyContent: 'space-between', paddingHorizontal: spacing.xs, height: 52 },
  quick: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: 3 },
  quickText: { color: 'rgba(255,255,255,0.75)', fontFamily: fonts.label, fontSize: 11 },
  panelWrap: { position: 'absolute', left: spacing.md, right: spacing.md, zIndex: 6 },
  panel: { borderRadius: 26, padding: spacing.lg, gap: spacing.md },
  panelRow: { gap: 8 },
  panelLabelRow: { flexDirection: 'row', justifyContent: 'space-between' },
  panelLabel: { color: 'rgba(255,255,255,0.65)', fontFamily: fonts.label, fontSize: 12, letterSpacing: 0.4 },
  panelValue: { color: cam.selected, fontFamily: fonts.metadata, fontSize: 12 },
  panelNote: { color: 'rgba(255,255,255,0.5)', fontFamily: fonts.body, fontSize: 11.5, lineHeight: 16 },
  seg: { flexDirection: 'row', backgroundColor: 'rgba(255,255,255,0.08)', borderRadius: radius.pill, padding: 3, gap: 3 },
  segBtn: { flex: 1, height: 34, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 6 },
  segBtnOn: { backgroundColor: 'rgba(255,255,255,0.18)' },
  segText: { color: 'rgba(255,255,255,0.7)', fontFamily: fonts.label, fontSize: 12.5 },
  segTextOn: { color: cam.selected },
  slider: { height: 34, justifyContent: 'center' },
  sliderTrack: { height: 4, borderRadius: 2, backgroundColor: 'rgba(255,255,255,0.18)' },
  sliderFill: { position: 'absolute', left: 0, height: 4, borderRadius: 2, backgroundColor: cam.selected },
  sliderKnob: { position: 'absolute', width: 22, height: 22, marginLeft: -11, borderRadius: 11, backgroundColor: '#FFFFFF', boxShadow: '0px 2px 6px rgba(0,0,0,0.4)' },
  viewfinder: { position: 'absolute', overflow: 'hidden', backgroundColor: '#111' },
  viewfinderCard: { borderRadius: 26, borderWidth: 1, borderColor: 'rgba(255,255,255,0.08)' },
  gridLine: { position: 'absolute', backgroundColor: 'rgba(255,255,255,0.45)' },
  recBadge: { flex: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: spacing.sm, height: 40, backgroundColor: cam.record, borderRadius: radius.pill },
  recDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: '#FFFFFF' },
  recText: { color: '#FFFFFF', fontFamily: fonts.metadata, fontSize: 14 },
  countdown: { position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, alignItems: 'center', justifyContent: 'center' },
  countdownText: { color: '#FFFFFF', fontFamily: fonts.heading, fontSize: 120, textShadowColor: 'rgba(0,0,0,0.5)', textShadowRadius: 12 },
  error: { position: 'absolute', left: spacing.lg, right: spacing.lg, backgroundColor: cam.scrimStrong, borderRadius: radius.lg, padding: spacing.md, zIndex: 5 },
  errorText: { color: '#FFFFFF', fontFamily: fonts.body, fontSize: 13, textAlign: 'center' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, alignItems: 'center', justifyContent: 'flex-end', gap: 10, zIndex: 4 },
  zoomRow: { flexDirection: 'row', gap: 4, backgroundColor: 'rgba(255,255,255,0.08)', borderRadius: radius.pill, padding: 3 },
  zoomChip: { minWidth: 38, height: 34, borderRadius: 17, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 6 },
  zoomChipActive: { backgroundColor: 'rgba(255,255,255,0.18)' },
  zoomText: { color: '#FFFFFF', fontFamily: fonts.label, fontSize: 12 },
  zoomTextActive: { color: cam.selected, fontSize: 13 },
  modes: { flexDirection: 'row', borderRadius: radius.pill, padding: 3 },
  modeBtn: { width: MODE_W, minHeight: 34, borderRadius: radius.pill, justifyContent: 'center', alignItems: 'center' },
  modeIndicator: { position: 'absolute', left: 3, top: 3, bottom: 3, width: MODE_W, borderRadius: radius.pill, backgroundColor: 'rgba(255,255,255,0.14)' },
  modeText: { color: 'rgba(255,255,255,0.6)', fontFamily: fonts.label, fontSize: 13, letterSpacing: 1 },
  modeTextActive: { color: cam.selected },
  controlsRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', alignSelf: 'stretch', paddingHorizontal: spacing.xxl },
  thumb: { width: 54, height: 54, borderRadius: 14, borderWidth: 1.5, borderColor: 'rgba(255,255,255,0.7)', overflow: 'hidden', alignItems: 'center', justifyContent: 'center', backgroundColor: '#1a1a1d' },
  flip: { width: 54, height: 54, borderRadius: 27, alignItems: 'center', justifyContent: 'center' },
  pullTab: { alignItems: 'center', justifyContent: 'center', width: 96, height: 30, gap: 1 },
  pullBar: { width: 36, height: 4, borderRadius: 2, backgroundColor: 'rgba(255,255,255,0.35)' },
});
