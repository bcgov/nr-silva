import React from 'react';
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import MapPreview from '../../../components/MapPreview';
import { openingStyle, activityStyle } from '../../../types/MapLayer';
import { FeatureCollection } from 'geojson';

const mockFitBounds = vi.fn();
const mockContains = vi.fn(() => false);
const mockMapBounds = {
  isValid: vi.fn(() => true),
  contains: mockContains,
};

const mockMap = {
  fitBounds: mockFitBounds,
  getBounds: () => mockMapBounds,
};

vi.mock('react-leaflet', () => ({
  MapContainer: ({ children }: any) => <div data-testid="map-container">{children}</div>,
  TileLayer: () => <div data-testid="tile-layer" />,
  ZoomControl: () => <div data-testid="zoom-control" />,
  useMap: () => mockMap,
  LayersControl: Object.assign(
    ({ children }: any) => <div data-testid="layers-control">{children}</div>,
    {
      Overlay: ({ name, checked, children }: any) => (
        <div data-testid="layers-overlay" data-name={name} data-checked={String(!!checked)}>
          {children}
        </div>
      ),
    }
  ),
  GeoJSON: ({ data, style }: any) => (
    <div
      data-testid="geojson-layer"
      data-geojson={JSON.stringify(data)}
      data-style={JSON.stringify(style)}
    />
  ),
}));

const mockBounds = {
  isValid: vi.fn(() => true),
};

vi.mock('leaflet', () => ({
  geoJSON: vi.fn(() => ({
    getBounds: vi.fn(() => mockBounds),
    remove: vi.fn(),
  })),
}));

describe('MapPreview', () => {
  const sampleActivityGeojson: FeatureCollection = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        id: 'activity-1',
        properties: {},
        geometry: {
          type: 'Polygon',
          coordinates: [
            [
              [-123.1, 49.2],
              [-123.1, 49.3],
              [-123.2, 49.3],
              [-123.2, 49.2],
              [-123.1, 49.2],
            ],
          ],
        },
      },
    ],
  };

  const sampleOpeningGeojson: FeatureCollection = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        id: 'opening-1',
        properties: {},
        geometry: {
          type: 'Polygon',
          coordinates: [
            [
              [-123.0, 49.1],
              [-123.0, 49.4],
              [-123.3, 49.4],
              [-123.3, 49.1],
              [-123.0, 49.1],
            ],
          ],
        },
      },
    ],
  };

  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders nothing when geojson is null or undefined', () => {
    const { container: container1 } = render(<MapPreview geojson={null} />);
    expect(container1.firstChild).toBeNull();

    const { container: container2 } = render(<MapPreview geojson={undefined} />);
    expect(container2.firstChild).toBeNull();
  });

  it('renders opening geojson with openingStyle by default', () => {
    render(<MapPreview geojson={sampleOpeningGeojson} />);

    const geoJsonLayer = screen.getByTestId('geojson-layer');
    expect(JSON.parse(geoJsonLayer.getAttribute('data-style') || '{}')).toEqual(
      expect.objectContaining({
        fillColor: openingStyle.fillColor,
        color: openingStyle.color,
      })
    );
    expect(screen.queryByTestId('layers-control')).not.toBeInTheDocument();
  });

  it('renders activity geojson with activityStyle when mapType is activity', () => {
    render(
      <MapPreview
        geojson={sampleActivityGeojson}
        mapType="activity"
      />
    );

    const geoJsonLayer = screen.getByTestId('geojson-layer');
    expect(JSON.parse(geoJsonLayer.getAttribute('data-style') || '{}')).toEqual(
      expect.objectContaining({
        fillColor: activityStyle.fillColor,
        color: activityStyle.color,
      })
    );
    expect(screen.queryByTestId('layers-control')).not.toBeInTheDocument();
  });

  it('renders checked activity and opening layers when opening spatial is provided', () => {
    render(
      <MapPreview
        geojson={sampleActivityGeojson}
        openingGeojson={sampleOpeningGeojson}
        mapType="activity"
      />
    );

    const overlays = screen.getAllByTestId('layers-overlay');
    expect(overlays.map((o) => o.getAttribute('data-name'))).toEqual(['Opening spatial', 'Activity spatial']);
    overlays.forEach((o) => expect(o).toHaveAttribute('data-checked', 'true'));

    const [openingLayer, activityLayer] = screen.getAllByTestId('geojson-layer');
    expect(JSON.parse(openingLayer.getAttribute('data-geojson') || '{}')).toEqual(sampleOpeningGeojson);
    expect(JSON.parse(openingLayer.getAttribute('data-style') || '{}')).toEqual(
      expect.objectContaining({ fillColor: openingStyle.fillColor })
    );
    expect(JSON.parse(activityLayer.getAttribute('data-geojson') || '{}')).toEqual(sampleActivityGeojson);
    expect(JSON.parse(activityLayer.getAttribute('data-style') || '{}')).toEqual(
      expect.objectContaining({ fillColor: activityStyle.fillColor })
    );
  });

  it('does not render layers control if openingGeojson has empty features', () => {
    render(
      <MapPreview
        geojson={sampleActivityGeojson}
        openingGeojson={{ type: 'FeatureCollection', features: [] }}
        mapType="activity"
      />
    );

    expect(screen.queryByTestId('layers-control')).not.toBeInTheDocument();
    expect(screen.getAllByTestId('geojson-layer')).toHaveLength(1);
  });

  it('always fits bounds on initial display even when already inside the viewport', () => {
    mockFitBounds.mockClear();
    mockContains.mockReturnValue(true);

    render(<MapPreview geojson={sampleActivityGeojson} mapType="activity" />);

    expect(mockFitBounds).toHaveBeenCalledTimes(1);
  });
});
