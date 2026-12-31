package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.common.service.ActivityGeometryReadService;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTreatmentGeometryEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTreatmentUnitEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingUnitEntity;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTreatmentGeometryPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.util.GeometryReprojectionUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.geojson.Crs;
import org.geojson.Feature;
import org.geojson.FeatureCollection;
import org.geojson.GeoJsonObject;
import org.geojson.jackson.CrsType;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.geojson.GeoJsonWriter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Reads activity geometry from the local postgres DB; used in postgres-only mode. Features carry
 * the same properties as the BCGW activity treatment layer. Planting activities whose active
 * planting units carry geometries emit one feature per unit instead of the dissolved parent union.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class ActivityGeometryPostgresService implements ActivityGeometryReadService {

  private static final DateTimeFormatter DATE_Z_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'Z'");
  private static final String CRS_URN = "urn:ogc:def:crs:EPSG::4326";

  private final ActivityTreatmentGeometryPostgresRepository geometryRepository;
  private final PlantingUnitPostgresRepository plantingUnitRepository;
  private final ObjectMapper objectMapper;

  @Override
  public FeatureCollection getActivityGeometries(Long openingId) {
    FeatureCollection fc = new FeatureCollection();
    Crs crs = new Crs();
    crs.setType(CrsType.name);
    crs.getProperties().put("name", CRS_URN);
    fc.setCrs(crs);

    Envelope total = new Envelope();
    Set<Long> atuIdsWithUnitGeometries = new HashSet<>();

    for (Object[] row : plantingUnitRepository.findWithGeometryByOpeningId(openingId)) {
      ActivityTreatmentUnitEntity unit = (ActivityTreatmentUnitEntity) row[0];
      PlantingUnitEntity plantingUnit = (PlantingUnitEntity) row[1];
      atuIdsWithUnitGeometries.add(unit.getId());

      Map<String, Object> props = buildBaseProperties(unit, plantingUnit.getFeatureArea());
      props.put("PLANTING_UNIT_ID", plantingUnit.getId());
      props.put("UNIT_SEQ_NO", plantingUnit.getUnitSeqNo());
      props.put("PLANTED_AREA", plantingUnit.getPlantedArea());
      addFeature(
          fc,
          total,
          unit.getId() + "-PU-" + plantingUnit.getUnitSeqNo(),
          props,
          plantingUnit.getGeometry());
    }

    for (Object[] row : geometryRepository.findNonDisturbanceByOpeningId(openingId)) {
      ActivityTreatmentUnitEntity unit = (ActivityTreatmentUnitEntity) row[0];
      if (atuIdsWithUnitGeometries.contains(unit.getId())) {
        continue;
      }
      ActivityTreatmentGeometryEntity geometryEntity = (ActivityTreatmentGeometryEntity) row[1];
      addFeature(
          fc,
          total,
          String.valueOf(unit.getId()),
          buildBaseProperties(unit, geometryEntity.getFeatureArea()),
          geometryEntity.getGeometry());
    }
    if (!total.isNull()) {
      fc.setBbox(new double[] {total.getMinX(), total.getMinY(), total.getMaxX(), total.getMaxY()});
    }
    return fc;
  }

  private void addFeature(
      FeatureCollection fc,
      Envelope total,
      String id,
      Map<String, Object> props,
      Geometry geometry3005) {
    Geometry geom4326 = GeometryReprojectionUtils.to4326(geometry3005);
    Feature feature = new Feature();
    feature.setId(id);
    feature.setProperties(props);
    feature.setGeometry(convertToGeoJson(geom4326));

    Envelope env = geom4326.getEnvelopeInternal();
    feature.setBbox(new double[] {env.getMinX(), env.getMinY(), env.getMaxX(), env.getMaxY()});
    total.expandToInclude(env);
    fc.add(feature);
  }

  private Map<String, Object> buildBaseProperties(
      ActivityTreatmentUnitEntity unit, BigDecimal featureArea) {
    Map<String, Object> props = new LinkedHashMap<>();
    props.put("OPENING_ID", unit.getOpeningId());
    props.put("ACTIVITY_TREATMENT_UNIT_ID", unit.getId());
    props.put("SILV_BASE_CODE", unit.getSilvBaseCode());
    props.put("DISTURBANCE_CODE", null);
    props.put("ACTUAL_TREATMENT_AREA", featureArea);
    props.put(
        "ATU_COMPLETION_DATE",
        unit.getAtuCompletionDate() != null
            ? unit.getAtuCompletionDate().format(DATE_Z_FORMAT)
            : null);
    props.put("OBJECTID", null); // BCGW-internal identifier, not stored in postgres
    return props;
  }

  private GeoJsonObject convertToGeoJson(Geometry jtsGeometry) {
    try {
      return objectMapper.readValue(new GeoJsonWriter().write(jtsGeometry), GeoJsonObject.class);
    } catch (Exception e) {
      log.error("Failed to convert JTS geometry to GeoJSON: {}", e.getMessage());
      return null;
    }
  }
}
