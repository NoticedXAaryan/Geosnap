import { Alert, Platform } from 'react-native';

/** Alert that also works on web (react-native-web's Alert is a no-op). */
export function notify(title: string, message?: string): void {
  if (Platform.OS === 'web') {
    window.alert(message ? `${title}\n\n${message}` : title);
  } else {
    Alert.alert(title, message);
  }
}
