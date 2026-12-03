import * as WebBrowser from 'expo-web-browser';
import { Linking, ScrollView, Text, View } from 'react-native';

import { Button, LogoMark } from '@/components/ui';
import { useTheme } from '@/context/ThemeContext';
import { SUPPORT_URL } from '@/lib/support';
import { spacing } from '@/lib/theme';

export default function SupportScreen() {
  const { c, t } = useTheme();

  const open = async () => {
    try {
      await WebBrowser.openBrowserAsync(SUPPORT_URL, { toolbarColor: '#6E1A28' });
    } catch {
      await Linking.openURL(SUPPORT_URL);
    }
  };

  return (
    <ScrollView
      style={{ flex: 1, backgroundColor: c.background }}
      contentContainerStyle={{ padding: spacing.xl, gap: spacing.lg, alignItems: 'center' }}
      testID="support-screen">
      <View style={{ marginTop: spacing.xl }}>
        <LogoMark size={88} />
      </View>
      <Text style={[t.display, { textAlign: 'center' }]}>Enjoying GeoSnap?</Text>
      <Text style={[t.body, { textAlign: 'center', color: c.textMuted }]}>
        GeoSnap is free with no ads or subscriptions. If it saves you time, you can support its
        development on the developer’s website. It’s completely optional.
      </Text>
      <Button label="Open support page" icon="heart" onPress={open} testID="support-open" style={{ alignSelf: 'stretch' }} />
      <Text style={t.caption}>Opens {SUPPORT_URL.replace(/^https?:\/\//, '')} in your browser.</Text>
    </ScrollView>
  );
}
