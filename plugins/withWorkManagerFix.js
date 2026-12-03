// react-native-maps pulls in androidx.work 2.9.1, which can't start with the Room 2.7 that other
// dependencies bring in: the app crashed at launch with
// "Failed to create an instance of class androidx.work.impl.WorkDatabase". WorkManager 2.10.1+ works
// with Room 2.7, so we pin a newer version (Gradle picks the highest requested version).
const { withAppBuildGradle } = require('expo/config-plugins');

const WORK_VERSION = '2.11.2';
const LINE = `    implementation "androidx.work:work-runtime:${WORK_VERSION}" // withWorkManagerFix`;

module.exports = function withWorkManagerFix(config) {
  return withAppBuildGradle(config, (cfg) => {
    const src = cfg.modResults.contents;
    if (!src.includes('withWorkManagerFix')) {
      cfg.modResults.contents = src.replace(/dependencies\s*\{/, (m) => `${m}\n${LINE}`);
    }
    return cfg;
  });
};
