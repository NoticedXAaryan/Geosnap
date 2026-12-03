import { useVideoPlayer, VideoView } from 'expo-video';
import { StyleSheet, type ViewStyle } from 'react-native';

export function VideoPlayer({ uri, style, autoPlay = false }: { uri: string; style?: ViewStyle; autoPlay?: boolean }) {
  const player = useVideoPlayer(uri, (p) => {
    p.loop = false;
    if (autoPlay) p.play();
  });
  return (
    <VideoView
      player={player}
      style={[styles.video, style]}
      nativeControls
      contentFit="contain"
      accessibilityLabel="Video player"
    />
  );
}

const styles = StyleSheet.create({
  video: { width: '100%', aspectRatio: 9 / 16, backgroundColor: '#000000' },
});
