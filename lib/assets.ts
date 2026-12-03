/**
 * In-app image registry for brand-v2 artwork.
 * Paths stay relative to the project so Metro can resolve them.
 */
export const brandImages = {
  captureIntro: require('../assets/brand-v2/illustrations/capture-intro.png'),
  galleryEmpty: require('../assets/brand-v2/illustrations/gallery-empty.png'),
  mapEmpty: require('../assets/brand-v2/illustrations/map-empty.png'),
  locationAccess: require('../assets/brand-v2/illustrations/location-access.png'),
} as const;
