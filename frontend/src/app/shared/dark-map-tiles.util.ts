import * as L from 'leaflet';

/**
 * Single definition of the dark base map used by the Tesla maps and /tablet/charging:
 * Esri "Dark Gray Canvas" (base layer plus a separate label layer with street and place names,
 * no one-way arrows or POI icons). Works without an API key; CARTO's dark tiles now return an
 * "API key required" placeholder. Attribution to Esri and its data providers is required.
 */
const ESRI_CANVAS = 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas';
export const DARK_MAP_TILE_URL = `${ESRI_CANVAS}/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}`;
export const DARK_MAP_LABEL_URL = `${ESRI_CANVAS}/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}`;

const MAX_NATIVE_ZOOM = 16;

export function addDarkMapTiles(map: L.Map): L.TileLayer {
  const base = L.tileLayer(DARK_MAP_TILE_URL, {
    attribution: 'Tiles &copy; Esri &mdash; Esri, HERE, Garmin, &copy; OpenStreetMap contributors',
    maxNativeZoom: MAX_NATIVE_ZOOM,
    maxZoom: 19
  }).addTo(map);
  L.tileLayer(DARK_MAP_LABEL_URL, { maxNativeZoom: MAX_NATIVE_ZOOM, maxZoom: 19 }).addTo(map);
  return base;
}
