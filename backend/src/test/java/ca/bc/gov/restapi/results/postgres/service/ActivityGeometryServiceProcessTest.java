package ca.bc.gov.restapi.results.postgres.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.postgres.dto.ExtractedGeoDataDto;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTreatmentGeometryEntity;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTreatmentGeometryPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.OpeningGeometryPostgresRepository;
import ca.bc.gov.restapi.results.postgres.service.ActivityGeometryService.ProcessedGeometry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | ActivityGeometryService | Process and save")
class ActivityGeometryServiceProcessTest {

  private static final Long OPENING_ID = 1001L;
  private static final String ACTIVITY = ActivityGeometryService.ACTIVITY_SUBJECT;
  private static final ObjectMapper MAPPER = new ObjectMapper();
  // ~1 km x 1 km square near Victoria, BC, in EPSG:4326
  private static final String GEOJSON_FEATURES =
      "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"properties\":{},"
          + "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[[-123.40,48.40],"
          + "[-123.39,48.40],[-123.39,48.41],[-123.40,48.41],[-123.40,48.40]]]}}]}";

  @Mock private SpatialFileService spatialFileService;
  @Mock private ActivityTreatmentGeometryPostgresRepository geometryRepository;
  @Mock private OpeningGeometryPostgresRepository openingGeometryRepository;

  private ActivityGeometryService service;

  @BeforeEach
  void setUp() {
    service =
        new ActivityGeometryService(
            spatialFileService, geometryRepository, openingGeometryRepository, MAPPER);
  }

  private void givenProcessedFile(String geoJson) throws Exception {
    JsonNode node = geoJson == null ? null : MAPPER.readTree(geoJson);
    when(spatialFileService.processSpatialFile(eq("a.geojson"), any(byte[].class), any()))
        .thenReturn(ExtractedGeoDataDto.builder().geoJson(node).build());
  }

  @Test
  @DisplayName("Reprojects to 3005 and computes area and perimeter")
  void process_returnsGeometryInAlbers() throws Exception {
    givenProcessedFile(GEOJSON_FEATURES);

    ProcessedGeometry result = service.process(OPENING_ID, "a.geojson", new byte[] {1}, ACTIVITY);

    assertThat(result.geometry().getSRID()).isIn(0, 3005);
    assertThat(result.area()).isPositive().hasScaleOf(4);
    assertThat(result.perimeter()).isPositive().hasScaleOf(4);
  }

  @Test
  @DisplayName("Passes an opening containment check to the spatial file service")
  void process_wiresContainmentCheck() throws Exception {
    givenProcessedFile(GEOJSON_FEATURES);
    when(openingGeometryRepository.findById(OPENING_ID)).thenReturn(Optional.empty());

    service.process(OPENING_ID, "a.geojson", new byte[] {1}, ACTIVITY);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<java.util.function.Consumer<Geometry>> check =
        ArgumentCaptor.forClass(java.util.function.Consumer.class);
    verify(spatialFileService)
        .processSpatialFile(eq("a.geojson"), any(byte[].class), check.capture());
    check.getValue().accept(new GeometryFactory().createPoint());
    verify(openingGeometryRepository).findById(OPENING_ID);
  }

  @Test
  @DisplayName("Rejects a file without GeoJSON or features")
  void process_noFeatures_badRequest() throws Exception {
    givenProcessedFile("{\"type\":\"FeatureCollection\",\"features\":[]}");
    assertThatThrownBy(() -> service.process(OPENING_ID, "a.geojson", new byte[] {1}, ACTIVITY))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason()).isEqualTo("Spatial file contains no features");
            });
  }

  @Test
  @DisplayName("Rejects a missing GeoJSON")
  void process_nullGeoJson_badRequest() throws Exception {
    givenProcessedFile(null);
    assertThatThrownBy(() -> service.process(OPENING_ID, "a.geojson", new byte[] {1}, ACTIVITY))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> assertThat(e.getReason()).isEqualTo("Spatial file contains no features"));
  }

  @Test
  @DisplayName("Rejects a feature whose geometry cannot be parsed")
  void process_unparseableGeometry_badRequest() throws Exception {
    givenProcessedFile(
        "{\"features\":[{\"type\":\"Feature\",\"geometry\":{\"type\":\"Nope\","
            + "\"coordinates\":[]}}]}");
    assertThatThrownBy(() -> service.process(OPENING_ID, "a.geojson", new byte[] {1}, ACTIVITY))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason()).isEqualTo("Failed to parse spatial geometry");
            });
  }

  @Test
  @DisplayName("Saves the geometry of a new activity with audit fields")
  void save_persistsNewEntity() throws ParseException {
    Geometry geometry = new WKTReader().read("POLYGON((0 0, 10 0, 10 10, 0 10, 0 0))");
    LocalDateTime now = LocalDateTime.of(2026, 1, 2, 3, 4);

    service.save(
        55L,
        new ProcessedGeometry(geometry, new BigDecimal("1.2345"), new BigDecimal("40.0000")),
        "IDIR\\USER",
        now);

    ArgumentCaptor<ActivityTreatmentGeometryEntity> saved =
        ArgumentCaptor.forClass(ActivityTreatmentGeometryEntity.class);
    verify(geometryRepository).save(saved.capture());
    ActivityTreatmentGeometryEntity entity = saved.getValue();
    assertThat(entity.getActivityTreatmentUnitId()).isEqualTo(55L);
    assertThat(entity.getGeometry()).isSameAs(geometry);
    assertThat(entity.getFeatureArea()).isEqualByComparingTo("1.2345");
    assertThat(entity.getFeaturePerimeter()).isEqualByComparingTo("40.0000");
    assertThat(entity.getFeatureClassSkey())
        .isEqualTo(ActivityGeometryService.ACTIVITY_FEATURE_CLASS_SKEY);
    assertThat(entity.getEntryUserId()).isEqualTo("IDIR\\USER");
    assertThat(entity.getUpdateTimestamp()).isEqualTo(now);
    assertThat(entity.getRevisionCount()).isEqualTo(1);
  }

  private static SortedMap<Integer, ProcessedGeometry> units(String... unitWkts)
      throws ParseException {
    WKTReader reader = new WKTReader(new GeometryFactory(new PrecisionModel(), 3005));
    SortedMap<Integer, ProcessedGeometry> units = new TreeMap<>();
    for (int unit = 0; unit < unitWkts.length; unit++) {
      if (unitWkts[unit] != null) {
        units.put(
            unit,
            new ProcessedGeometry(reader.read(unitWkts[unit]), BigDecimal.ONE, BigDecimal.ONE));
      }
    }
    return units;
  }

  @Test
  @DisplayName("Dissolves touching planting units into one valid geometry")
  void combinePlantingUnits_touching_returnsValidUnion() throws ParseException {
    SortedMap<Integer, ProcessedGeometry> units =
        units(
            "POLYGON((0 0, 100 0, 100 100, 0 100, 0 0))",
            null,
            "MULTIPOLYGON(((100 0, 200 0, 200 100, 100 100, 100 0)),"
                + "((300 0, 400 0, 400 100, 300 100, 300 0)))");

    ProcessedGeometry combined = service.combinePlantingUnits(units);

    // The two touching squares become one 200 m x 100 m part; the separate square stays apart
    assertThat(combined.geometry().isValid()).isTrue();
    assertThat(combined.geometry()).isInstanceOf(MultiPolygon.class);
    assertThat(combined.geometry().getNumGeometries()).isEqualTo(2);
    assertThat(combined.geometry().getSRID()).isEqualTo(3005);
    assertThat(combined.area()).isEqualByComparingTo("3.0000").hasScaleOf(4);
    assertThat(combined.perimeter()).isEqualByComparingTo("1000.0000");
  }

  @Test
  @DisplayName("Allows planting units that cross by less than the tolerance")
  void combinePlantingUnits_overlapWithinTolerance_allowed() throws ParseException {
    SortedMap<Integer, ProcessedGeometry> units =
        units(
            "POLYGON((0 0, 100 0, 100 100, 0 100, 0 0))",
            "POLYGON((99 0, 199 0, 199 100, 99 100, 99 0))");

    Geometry combined = service.combinePlantingUnits(units).geometry();

    assertThat(combined.isValid()).isTrue();
    assertThat(combined.getNumGeometries()).isEqualTo(1);
  }

  @Test
  @DisplayName("Rejects planting units that overlap, naming both units")
  void combinePlantingUnits_overlapping_rejected() throws ParseException {
    SortedMap<Integer, ProcessedGeometry> units =
        units(
            "POLYGON((0 0, 100 0, 100 100, 0 100, 0 0))",
            "POLYGON((300 0, 400 0, 400 100, 300 100, 300 0))",
            "POLYGON((50 0, 150 0, 150 100, 50 100, 50 0))");

    assertThatThrownBy(() -> service.combinePlantingUnits(units))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason())
                  .isEqualTo("plantingUnits[2]: map overlaps the map of plantingUnits[0]");
            });
  }
}
