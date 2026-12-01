import type { LayerSpecification, StyleSpecification } from 'maplibre-gl';
import { BUILDING_MIN_ZOOM, withoutUnwantedLayers } from './dark-map-tiles.util';

describe('withoutUnwantedLayers', () => {
  const style = (layers: LayerSpecification[]): StyleSpecification =>
    ({ version: 8, sources: {}, layers } as StyleSpecification);

  it('drops one-way arrows and keeps other layers', () => {
    const result = withoutUnwantedLayers(style([
      { id: 'road_oneway', type: 'symbol', source: 'openmaptiles', 'source-layer': 'transportation' },
      { id: 'road_label', type: 'symbol', source: 'openmaptiles', 'source-layer': 'transportation_name' }
    ] as LayerSpecification[]));

    expect(result.layers.map(layer => layer.id)).toEqual(['road_label']);
  });

  it('shows buildings only from the building zoom on', () => {
    const result = withoutUnwantedLayers(style([
      { id: 'building', type: 'fill', source: 'openmaptiles', 'source-layer': 'building', minzoom: 13 },
      { id: 'road', type: 'line', source: 'openmaptiles', 'source-layer': 'transportation', minzoom: 5 }
    ] as LayerSpecification[]));

    expect(result.layers[0].minzoom).toBe(BUILDING_MIN_ZOOM);
    expect(result.layers[1].minzoom).toBe(5);
  });
});
