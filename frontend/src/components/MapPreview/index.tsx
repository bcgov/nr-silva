import { useEffect } from "react";
import { LayersControl, MapContainer, TileLayer, GeoJSON as RLGeoJSON, useMap, ZoomControl } from "react-leaflet";
import { geoJSON } from "leaflet";
import { openingStyle, activityStyle } from "@/types/MapLayer";

import "./styles.scss";

export type MapPreviewType = 'opening' | 'activity';

type MapPreviewProps = {
  geojson?: GeoJSON.FeatureCollection | null;
  openingGeojson?: GeoJSON.FeatureCollection | null;
  mapType?: MapPreviewType;
};

/** Fits the map to the geojson bounds whenever the geojson changes. */
const FitBoundsLayer = ({ geojson }: { geojson: GeoJSON.FeatureCollection }) => {
  const map = useMap();
  useEffect(() => {
    // Omit non-RFC7946 crs from individual geometries; Leaflet assumes WGS84
    const normalized = {
      ...geojson,
      features: (geojson.features ?? []).map((f) => {
        const { crs: _crs, ...geo } = f.geometry as GeoJSON.Geometry & { crs?: unknown };
        return { ...f, geometry: geo as GeoJSON.Geometry };
      }),
    };
    const temp = geoJSON(normalized);
    const bounds = temp.getBounds();
    if (bounds?.isValid()) {
      map.fitBounds(bounds, { padding: [24, 24] });
    }
    temp.remove();
  }, [map, geojson]);
  return null;
};

const TILE_URL = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}";
const TILE_ATTRIBUTION = "Tiles &copy; Esri &mdash; Esri, DeLorme, NAVTEQ, TomTom, Intermap, iPC, USGS, FAO, NPS, NRCAN, GeoBase, Kadaster NL, Ordnance Survey, Esri Japan, METI, Esri China (Hong Kong), and the GIS User Community";

const MapPreview = ({
  geojson,
  openingGeojson,
  mapType = 'opening',
}: MapPreviewProps) => {
  if (!geojson) return null;

  const hasOpeningSpatial = Boolean(openingGeojson?.features && openingGeojson.features.length > 0);
  const showLayers = mapType === 'activity' && hasOpeningSpatial;

  // Validated activity geometry lies within the opening, so fit to the opening when it has spatial data.
  const fitGeojson = hasOpeningSpatial && openingGeojson ? openingGeojson : geojson;
  const geojsonStyle = mapType === 'activity' ? activityStyle : openingStyle;

  return (
    <div className="map-preview">
      <MapContainer
        style={{ height: "100%", width: "100%" }}
        center={[49.25, -123.1]}
        zoom={6}
        zoomControl={false}
        scrollWheelZoom={false}
      >
        <ZoomControl position="bottomright" />
        <TileLayer url={TILE_URL} attribution={TILE_ATTRIBUTION} zIndex={-10000} />
        {showLayers && openingGeojson ? (
          <LayersControl position="topright">
            <LayersControl.Overlay checked name="Opening spatial">
              <RLGeoJSON key={`opening-${openingGeojson.features.length}`} data={openingGeojson} style={openingStyle} />
            </LayersControl.Overlay>
            <LayersControl.Overlay checked name="Activity spatial">
              <RLGeoJSON key={`activity-${geojson.features?.length ?? 0}`} data={geojson} style={activityStyle} />
            </LayersControl.Overlay>
          </LayersControl>
        ) : (
          <RLGeoJSON key={`${mapType}-${geojson.features?.length ?? 0}`} data={geojson} style={geojsonStyle} />
        )}
        <FitBoundsLayer geojson={fitGeojson} />
      </MapContainer>
    </div>
  );
};

export default MapPreview;
