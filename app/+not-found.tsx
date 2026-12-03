import { Stack, useRouter } from 'expo-router';
import { View } from 'react-native';

import { Button, EmptyState } from '@/components/ui';
import { useTheme } from '@/context/ThemeContext';

export default function NotFoundScreen() {
  const router = useRouter();
  const { c } = useTheme();
  return (
    <View style={{ flex: 1, backgroundColor: c.background }}>
      <Stack.Screen options={{ title: 'Not found' }} />
      <EmptyState
        title="Page not found"
        body="This screen doesn’t exist."
        action={<Button label="Go to Photos" icon="gallery" onPress={() => router.replace('/(tabs)')} />}
      />
    </View>
  );
}
