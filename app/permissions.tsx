import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useEffect, useState } from 'react';
import { AppState, ScrollView, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { Button } from '@/components/ui';
import { useAppLocation } from '@/context/LocationContext';
import { usePreferences } from '@/context/PreferencesContext';
import { useTheme } from '@/context/ThemeContext';
import {
  askPermission,
  getAllPermissions,
  missingCritical,
  PERMISSIONS,
  type PermissionKey,
  type PermissionStatus,
} from '@/lib/permissions';
import { radius, spacing } from '@/lib/theme';

const STATUS_TEXT: Record<PermissionStatus, string> = {
  granted: 'Allowed',
  ask: 'Not allowed yet',
  blocked: 'Turned off in phone settings',
  unsupported: 'Not needed here',
};

/** Shown after onboarding when a critical permission was refused, and from Settings → Permissions. */
export default function PermissionsScreen() {
  const router = useRouter();
  const { from } = useLocalSearchParams<{ from?: string }>();
  const { refreshPermission } = useAppLocation();
  const { preferences } = usePreferences();
  const { c, t } = useTheme();
  const [statuses, setStatuses] = useState<Record<PermissionKey, PermissionStatus> | null>(null);
  const [asking, setAsking] = useState<PermissionKey | null>(null);

  const reload = useCallback(async () => {
    setStatuses(await getAllPermissions());
    await refreshPermission();
  }, [refreshPermission]);

  useFocusEffect(
    useCallback(() => {
      void reload();
    }, [reload]),
  );
  useEffect(() => {
    const sub = AppState.addEventListener('change', (s) => s === 'active' && void reload());
    return () => sub.remove();
  }, [reload]);

  const ask = async (key: PermissionKey) => {
    setAsking(key);
    try {
      await askPermission(key);
      await reload();
    } finally {
      setAsking(null);
    }
  };

  const missing = statuses ? missingCritical(statuses) : [];
  const fromOnboarding = from === 'onboarding';
  const done = () => {
    if (fromOnboarding) router.replace(preferences.openCameraOnLaunch ? '/camera' : '/(tabs)');
    else router.back();
  };

  return (
    <SafeAreaView style={{ flex: 1, backgroundColor: c.background }} testID="permissions-screen">
      <ScrollView contentContainerStyle={{ padding: spacing.xl, gap: spacing.lg }}>
        <View style={{ gap: spacing.sm }}>
          <Text style={t.display} accessibilityRole="header">
            {missing.length ? 'A couple more things' : 'You’re all set'}
          </Text>
          <Text style={[t.body, { color: c.textMuted }]}>
            {missing.length
              ? 'GeoSnap works best with these turned on. You can still continue without them and turn them on later in Settings.'
              : 'Everything GeoSnap needs is allowed. You can change this any time in Settings.'}
          </Text>
        </View>

        {PERMISSIONS.map((p) => {
          const st = statuses?.[p.key];
          const ok = st === 'granted' || st === 'unsupported';
          return (
            <View
              key={p.key}
              style={{
                flexDirection: 'row',
                gap: spacing.md,
                alignItems: 'center',
                padding: spacing.lg,
                borderRadius: radius.lg,
                backgroundColor: c.surface,
                borderWidth: 1.5,
                borderColor: !ok && p.critical ? c.primary : c.surface,
              }}
              testID={`permission-${p.key}`}>
              <View
                style={{
                  width: 44,
                  height: 44,
                  borderRadius: 22,
                  alignItems: 'center',
                  justifyContent: 'center',
                  backgroundColor: ok ? c.primaryContainer : c.surfaceVariant,
                }}>
                <Icon name={ok ? 'check' : p.icon} size={22} color={ok ? c.onPrimaryContainer : c.text} />
              </View>
              <View style={{ flex: 1, gap: 2 }}>
                <Text style={t.label}>
                  {p.title}
                  {p.critical ? '' : '  · optional'}
                </Text>
                <Text style={[t.caption, { color: c.textMuted }]}>{p.why}</Text>
                <Text style={[t.caption, { color: ok ? c.success : c.warning }]} testID={`permission-${p.key}-status`}>
                  {st ? STATUS_TEXT[st] : 'Checking…'}
                </Text>
              </View>
              {st && !ok ? (
                <Button
                  label={st === 'blocked' ? 'Open settings' : 'Allow'}
                  compact
                  variant={p.critical ? 'filled' : 'tonal'}
                  loading={asking === p.key}
                  onPress={() => void ask(p.key)}
                  testID={`permission-${p.key}-allow`}
                />
              ) : null}
            </View>
          );
        })}
      </ScrollView>
      <View style={{ padding: spacing.xl, paddingTop: 0 }}>
        <Button
          label={missing.length ? 'Continue without them' : 'Continue'}
          variant={missing.length ? 'outlined' : 'filled'}
          onPress={done}
          testID="permissions-continue"
        />
      </View>
    </SafeAreaView>
  );
}
