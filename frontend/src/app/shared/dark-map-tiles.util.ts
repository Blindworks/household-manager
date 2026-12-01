import * as L from 'leaflet';

/**
 * Single definition of the dark base map used by the Tesla maps and /tablet/charging:
 * CARTO "Dark Matter" raster tiles (streets, street and place names, no one-way arrows or POI icons).
 * Free without an API key for low-volume use, attribution to OpenStreetMap and CARTO is required.
 */
export const DARK_MAP_TILE_URL = 'https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png';

export function addDarkMapTiles(map: L.Map): L.TileLayer {
  return L.tileLayer(DARK_MAP_TILE_URL, {
    attribution: '&copy; OpenStreetMap &copy; CARTO',
    subdomains: 'abcd',
    maxZoom: 20
  }).addTo(map);
}
