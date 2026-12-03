/** Web-Mercator (slippy map) tile maths for the stamp's mini map. Tiles: © OpenStreetMap contributors. */

export type TilePoint = { x: number; y: number; fx: number; fy: number; z: number };

export function tileFor(latitude: number, longitude: number, z: number): TilePoint {
  const n = 2 ** z;
  const lat = Math.max(-85.05112878, Math.min(85.05112878, latitude));
  const xf = ((longitude + 180) / 360) * n;
  const r = (lat * Math.PI) / 180;
  const yf = ((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2) * n;
  const x = Math.floor(xf);
  const y = Math.floor(yf);
  return { x, y, fx: xf - x, fy: yf - y, z };
}

export type MapStyle = 'standard' | 'topo' | 'satellite';

/**
 * Raster tile URL. Satellite imagery has no free tile source we may use, so raster maps
 * (web, the stamp) fall back to standard; native maps show real satellite via the OS map.
 */
export function tileUrl(z: number, x: number, y: number, style: MapStyle = 'standard'): string {
  if (style === 'topo' && z > 17) {
    const shift = z - 17;
    return tileUrl(17, Math.floor(x / 2 ** shift), Math.floor(y / 2 ** shift), 'topo');
  }
  const n = 2 ** z;
  const wx = ((x % n) + n) % n;
  if (style === 'topo') return `https://tile.opentopomap.org/${z}/${wx}/${y}.png`;
  return `https://tile.openstreetmap.org/${z}/${wx}/${y}.png`;
}

export function tileAttribution(style: MapStyle): string {
  return style === 'topo' ? '© OpenStreetMap · OpenTopoMap' : '© OpenStreetMap';
}

/**
 * A 3×3 block of tiles around the point, each drawn `tileSize` px, plus the offset that puts the
 * point at the centre of a `tileSize`-wide box. Render the block at (offsetX, offsetY) inside a clipped box.
 */
export function tileGrid(latitude: number, longitude: number, z: number, tileSize: number, style: MapStyle = 'standard') {
  const p = tileFor(latitude, longitude, z);
  const tiles: { url: string; left: number; top: number }[] = [];
  for (let dy = -1; dy <= 1; dy += 1) {
    for (let dx = -1; dx <= 1; dx += 1) {
      tiles.push({ url: tileUrl(z, p.x + dx, p.y + dy, style), left: (dx + 1) * tileSize, top: (dy + 1) * tileSize });
    }
  }
  return {
    tiles,
    offsetX: tileSize / 2 - (1 + p.fx) * tileSize,
    offsetY: tileSize / 2 - (1 + p.fy) * tileSize,
  };
}

/**
 * OpenStreetMap's tile policy blocks requests that don't identify the app (they get an "Access blocked"
 * image). Android's HTTP client sends a generic agent, so tile requests carry this one.
 */
export const TILE_HEADERS = { 'User-Agent': 'GeoSnap/1.0 (geotag camera app; Android)' } as const;
