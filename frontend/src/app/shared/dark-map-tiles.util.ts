import * as L from 'leaflet';
import type { LayerSpecification, StyleSpecification } from 'maplibre-gl';

/**
 * Single definition of the dark base map used by the Tesla maps and /tablet/charging.
 *
 * Primary: OpenFreeMap "dark" vector style (no key, OpenMapTiles data), rendered with MapLibre
 * inside Leaflet. It shows street names down to house level and no POI icons; the one-way arrow
 * layers are removed and buildings only appear when zoomed in close. Fallback (no WebGL, style not loadable): Esri "Dark Gray Canvas" raster
 * tiles, which only label streets up to zoom 16.
 */
export const DARK_MAP_STYLE_URL = 'https://tiles.openfreemap.org/styles/dark';

const ESRI_CANVAS = 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas';
export const DARK_MAP_TILE_URL = `${ESRI_CANVAS}/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}`;
export const DARK_MAP_LABEL_URL = `${ESRI_CANVAS}/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}`;

const MAX_ZOOM = 19;
const ESRI_MAX_NATIVE_ZOOM = 16;
const VECTOR_ATTRIBUTION =
  '<a href="https://openfreemap.org" target="_blank">OpenFreeMap</a> &copy; '
  + '<a href="https://www.openmaptiles.org/" target="_blank">OpenMapTiles</a> '
  + 'Data from <a href="https://www.openstreetmap.org/copyright" target="_blank">OpenStreetMap</a>';

/** Layers of the style that are dropped: one-way arrows clutter the map. */
export function isUnwantedLayer(layer: LayerSpecification): boolean {
  return layer.id.includes('oneway');
}

/**
 * Buildings appear only when zoomed in close; at street level they make the map look busy.
 * MapLibre zoom inside Leaflet is one less than the Leaflet zoom (512-px tiles).
 */
export const BUILDING_MIN_ZOOM = 16;

function isBuildingLayer(layer: LayerSpecification): boolean {
  return 'source-layer' in layer && layer['source-layer'] === 'building';
}

function withBuildingMinZoom(layer: LayerSpecification): LayerSpecification {
  if (!isBuildingLayer(layer)) {
    return layer;
  }
  return { ...layer, minzoom: Math.max(layer.minzoom ?? 0, BUILDING_MIN_ZOOM) };
}

export function withoutUnwantedLayers(style: StyleSpecification): StyleSpecification {
  return {
    ...style,
    layers: style.layers.filter(layer => !isUnwantedLayer(layer)).map(withBuildingMinZoom)
  };
}

export function addDarkMapTiles(map: L.Map): void {
  if (!supportsWebGl()) {
    addEsriTiles(map);
    return;
  }
  void addVectorTiles(map).catch(() => addEsriTiles(map));
}

async function addVectorTiles(map: L.Map): Promise<void> {
  const [plugin, style] = await Promise.all([
    import('@maplibre/maplibre-gl-leaflet'),
    fetch(DARK_MAP_STYLE_URL).then(response => {
      if (!response.ok) {
        throw new Error(`Map style ${response.status}`);
      }
      return response.json() as Promise<StyleSpecification>;
    })
  ]);
  if (!isAlive(map)) {
    return;
  }
  const layer = plugin.maplibreGL({ style: withoutUnwantedLayers(style), attributionControl: false });
  layer.getAttribution = () => VECTOR_ATTRIBUTION;
  layer.addTo(map);
}

function addEsriTiles(map: L.Map): void {
  if (!isAlive(map)) {
    return;
  }
  L.tileLayer(DARK_MAP_TILE_URL, {
    attribution: 'Tiles &copy; Esri &mdash; Esri, HERE, Garmin, &copy; OpenStreetMap contributors',
    maxNativeZoom: ESRI_MAX_NATIVE_ZOOM,
    maxZoom: MAX_ZOOM
  }).addTo(map);
  L.tileLayer(DARK_MAP_LABEL_URL, { maxNativeZoom: ESRI_MAX_NATIVE_ZOOM, maxZoom: MAX_ZOOM }).addTo(map);
}

/** The style loads asynchronously; the component may have removed the map meanwhile. */
function isAlive(map: L.Map): boolean {
  return Boolean((map as unknown as { _container?: unknown })._container) && Boolean(map.getPane('tilePane'));
}

function supportsWebGl(): boolean {
  try {
    const canvas = document.createElement('canvas');
    return Boolean(canvas.getContext('webgl2') ?? canvas.getContext('webgl'));
  } catch {
    return false;
  }
}
