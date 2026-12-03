// Extends app.json with values that must not be committed (API keys).
// Set GOOGLE_MAPS_ANDROID_API_KEY in .env locally or as an EAS secret.
module.exports = ({ config }) => {
  const androidMapsKey = process.env.GOOGLE_MAPS_ANDROID_API_KEY?.trim();
  const plugins = [...(config.plugins ?? [])];
  if (androidMapsKey) {
    plugins.push(['react-native-maps', { androidGoogleMapsApiKey: androidMapsKey }]);
  }
  // Without a key, Google's map view can crash on Android, so the app uses its own tile map instead.
  return { ...config, plugins, extra: { ...(config.extra ?? {}), hasAndroidMapsKey: !!androidMapsKey } };
};
