package ca.bc.gov.restapi.results.postgres.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import ca.bc.gov.restapi.results.common.exception.NotFoundGenericException;
import ca.bc.gov.restapi.results.common.repository.SilvicultureCommentRepository;
import ca.bc.gov.restapi.results.common.service.opening.details.OpeningDetailsActivitiesService;
import ca.bc.gov.restapi.results.extensions.AbstractTestContainerIntegrationTest;
import ca.bc.gov.restapi.results.extensions.WithMockJwt;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService.SpatialUpload;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@WithMockJwt(cognitoGroups = {"Submitter_00010003"})
@Transactional
@DisplayName("Integration Test | Create activity service | Postgres")
class CreateActivityServiceIntegrationTest extends AbstractTestContainerIntegrationTest {

  // Opening with a prime licence gross area of 79.4 ha, org unit 1 and licensee client 00010003
  private static final Long OPENING_ID = 1004185L;
  // Opening without any licensee or obligation holder client
  private static final Long OPENING_WITHOUT_CLIENTS = 1480130L;
  private static final String SQUARE_GEOJSON =
      """
      {"type":"FeatureCollection","crs":{"properties":{"name":"EPSG:3005"}},
       "features":[{"type":"Feature","properties":{},"geometry":{"type":"Polygon",
       "coordinates":[[[850000,1500000],[850100,1500000],[850100,1500100],
                        [850000,1500100],[850000,1500000]]]}}]}
      """;
  // The same size as SQUARE_GEOJSON, touching its east side
  private static final String ADJACENT_SQUARE_GEOJSON =
      """
      {"type":"FeatureCollection","crs":{"properties":{"name":"EPSG:3005"}},
       "features":[{"type":"Feature","properties":{},"geometry":{"type":"Polygon",
       "coordinates":[[[850100,1500000],[850200,1500000],[850200,1500100],
                        [850100,1500100],[850100,1500000]]]}}]}
      """;

  @Autowired private CreateActivityService service;
  @Autowired private OpeningDetailsActivitiesService activitiesService;
  @Autowired private SilvicultureCommentRepository commentRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @PersistenceContext private EntityManager entityManager;

  @TestBean private SpatialFileService spatialFileService;

  static SpatialFileService spatialFileService() {
    return new SpatialFileService();
  }

  private CreateActivityRequestDto planned(String baseCode, String comment) {
    return new CreateActivityRequestDto(
        ActivityStatus.PLANNED,
        baseCode,
        "CG",
        "BAGS",
        List.of("A", "AC"),
        List.of("BCP", "BCT"),
        "PRJ-1",
        "LIC-1",
        comment,
        LocalDate.now().plusDays(30),
        new BigDecimal("12.5"),
        new BigDecimal("1500"),
        null,
        null,
        null,
        null);
  }

  private CreateActivityRequestDto completed() {
    return new CreateActivityRequestDto(
        ActivityStatus.COMPLETED,
        "FE",
        "CG",
        "BAGS",
        List.of("A", "AC", "AHM", "ALP", "AMD"),
        List.of("BCP", "BCT", "CBI"),
        null,
        null,
        null,
        LocalDate.now().plusDays(10),
        new BigDecimal("30.0"),
        null,
        LocalDate.now().minusDays(5),
        new BigDecimal("28.5"),
        new BigDecimal("1200"),
        null);
  }

  private Map<String, Object> activityRow(Long activityId) {
    entityManager.flush();
    return jdbcTemplate.queryForMap(
        "SELECT * FROM silva.activity_treatment_unit WHERE activity_treatment_unit_id = ?",
        activityId);
  }

  private List<String> codes(String table, String column, String order, Long id, String ind) {
    entityManager.flush();
    return jdbcTemplate.queryForList(
        "SELECT "
            + column
            + " FROM silva."
            + table
            + " WHERE activity_treatment_unit_id = ? AND results_ind = ? ORDER BY "
            + order,
        String.class,
        id,
        ind);
  }

  @Test
  @DisplayName("Creates a planned activity with its planned set of values")
  void createActivity_planned_savesPlannedSet() {
    Integer revisionBefore =
        jdbcTemplate.queryForObject(
            "SELECT revision_count FROM silva.opening WHERE opening_id = ?",
            Integer.class,
            OPENING_ID);
    Integer maxSeq =
        jdbcTemplate.queryForObject(
            "SELECT MAX(activity_tu_seq_no) FROM silva.activity_treatment_unit "
                + "WHERE opening_id = ?",
            Integer.class,
            OPENING_ID);

    CreateActivityResponseDto response =
        service.createActivity(OPENING_ID, planned("FE", "  first comment "));

    assertThat(response.openingId()).isEqualTo(OPENING_ID);
    assertThat(response.status()).isEqualTo(ActivityStatus.PLANNED);
    assertThat(response.baseCode()).isEqualTo("FE");

    Map<String, Object> row = activityRow(response.activityId());
    assertThat(row)
        .containsEntry("opening_id", OPENING_ID)
        .containsEntry("silv_base_code", "FE")
        .containsEntry("results_ind", "N")
        .containsEntry("silv_activity_measurement_code", "HA")
        .containsEntry("activity_licensee_id", "LIC-1")
        .containsEntry("fia_project_id", "PRJ-1")
        .containsEntry("plan_silv_technique_code", "CG")
        .containsEntry("plan_silv_method_code", "BAGS")
        .containsEntry("planned_treatment_cost", 1500)
        .containsEntry("activity_tu_seq_no", maxSeq + 1)
        .containsEntry("org_unit_no", 1L)
        .containsEntry("revision_count", 1);
    assertThat(row).containsEntry("planned_treatment_amount", new BigDecimal("12.5"));
    assertThat(row.get("atu_completion_date")).isNull();
    assertThat(row.get("silv_technique_code")).isNull();
    assertThat(row.get("silv_objective_code_1")).isNull();
    assertThat((String) row.get("entry_userid")).startsWith("IDIR\\");

    Long id = response.activityId();
    assertThat(codes("activity_tu_objective", "silv_objective_code", "objective_order", id, "N"))
        .containsExactly("A", "AC");
    assertThat(codes("activity_tu_fund_srce", "silv_fund_srce_code", "fund_srce_order", id, "N"))
        .containsExactly("BCP", "BCT");
    assertThat(codes("activity_tu_objective", "silv_objective_code", "objective_order", id, "Y"))
        .isEmpty();

    Integer revisionAfter =
        jdbcTemplate.queryForObject(
            "SELECT revision_count FROM silva.opening WHERE opening_id = ?",
            Integer.class,
            OPENING_ID);
    assertThat(revisionAfter).isEqualTo(revisionBefore + 1);
  }

  @Test
  @DisplayName("Creates a completed activity with the actual set of values")
  void createActivity_completed_savesActualSet() {
    CreateActivityResponseDto response = service.createActivity(OPENING_ID, completed());

    Map<String, Object> row = activityRow(response.activityId());
    assertThat(row)
        .containsEntry("results_ind", "Y")
        .containsEntry("silv_technique_code", "CG")
        .containsEntry("silv_method_code", "BAGS")
        .containsEntry("actual_treatment_cost", 1200);
    assertThat(row)
        .containsEntry("treatment_amount", new BigDecimal("28.5"))
        .containsEntry("planned_treatment_amount", new BigDecimal("30.0"));
    assertThat(row.get("atu_completion_date")).isNotNull();
    assertThat(row.get("plan_silv_technique_code")).isNull();

    Long id = response.activityId();
    assertThat(codes("activity_tu_objective", "silv_objective_code", "objective_order", id, "Y"))
        .containsExactly("A", "AC", "AHM", "ALP", "AMD");
    assertThat(codes("activity_tu_fund_srce", "silv_fund_srce_code", "fund_srce_order", id, "Y"))
        .containsExactly("BCP", "BCT", "CBI");
  }

  @Test
  @DisplayName("The new activity shows its objectives and funding in the opening activities list")
  void createActivity_completed_isReadFromChildTables() {
    Long id = service.createActivity(OPENING_ID, completed()).activityId();
    entityManager.flush();

    var activity =
        activitiesService
            .getOpeningActivitiesActivities(OPENING_ID, null, PageRequest.of(0, 200))
            .getContent()
            .stream()
            .filter(dto -> id.equals(dto.atuId()))
            .findFirst()
            .orElseThrow();

    assertThat(activity.status().code()).isEqualTo("CPT");
    assertThat(activity.objectives())
        .extracting("code")
        .containsExactly("A", "AC", "AHM", "ALP", "AMD");
    assertThat(activity.fundingSources()).extracting("code").containsExactly("BCP", "BCT", "CBI");
  }

  @Test
  @DisplayName("Saves the comment as an activity comment")
  void createActivity_withComment_savesLinkedComment() {
    Long id = service.createActivity(OPENING_ID, planned("FE", "  first comment ")).activityId();
    entityManager.flush();

    var comments = commentRepository.getCommentById(null, id, null, null, null);

    assertThat(comments).hasSize(1);
    assertThat(comments.get(0).getCommentText()).isEqualTo("first comment");
    assertThat(comments.get(0).getCommentSourceCode()).isEqualTo("RSLT");
    assertThat(comments.get(0).getCommentTypeCode()).isEqualTo("GENERAL");
  }

  @Test
  @DisplayName("Does not save a comment when it is blank")
  void createActivity_blankComment_savesNoComment() {
    Long id = service.createActivity(OPENING_ID, planned("FE", "   ")).activityId();
    entityManager.flush();

    assertThat(commentRepository.getCommentById(null, id, null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("Numbers activities under the opening in sequence")
  void createActivity_twice_incrementsSequenceNumber() {
    Long first = service.createActivity(OPENING_ID, planned("FE", null)).activityId();
    Long second = service.createActivity(OPENING_ID, planned("FE", null)).activityId();

    Integer firstSeq = (Integer) activityRow(first).get("activity_tu_seq_no");
    Integer secondSeq = (Integer) activityRow(second).get("activity_tu_seq_no");

    assertThat(secondSeq).isEqualTo(firstSeq + 1);
    assertThat(second).isGreaterThan(first);
  }

  @Test
  @DisplayName("Allocates ids past rows loaded with their own ids, as the ETL does")
  void createActivity_staleSequence_allocatesIdAboveTableMaximum() {
    Long maxId =
        jdbcTemplate.queryForObject(
            "SELECT MAX(activity_treatment_unit_id) FROM silva.activity_treatment_unit",
            Long.class);
    jdbcTemplate.queryForObject(
        "SELECT setval('silva.activity_treatment_unit_id_seq', 1)", Long.class);

    Long id = service.createActivity(OPENING_ID, planned("FE", "note")).activityId();

    assertThat(id).isGreaterThan(maxId);
  }

  @Test
  @DisplayName("Creates a completed activity without planned date, area and cost")
  void createActivity_completedWithoutPlannedValues_saves() {
    CreateActivityRequestDto request =
        new CreateActivityRequestDto(
            ActivityStatus.COMPLETED,
            "FE",
            null,
            null,
            null,
            List.of("BCP"),
            null,
            null,
            null,
            null,
            null,
            null,
            LocalDate.now().plusDays(3),
            new BigDecimal("5.0"),
            null,
            null);

    Map<String, Object> row = activityRow(service.createActivity(OPENING_ID, request).activityId());

    assertThat(row.get("planned_date")).isNull();
    assertThat(row.get("planned_treatment_amount")).isNull();
    assertThat(row.get("planned_treatment_cost")).isNull();
    assertThat(row).containsEntry("treatment_amount", new BigDecimal("5.0"));
  }

  @Test
  @DisplayName("Saves nothing when the request is invalid")
  void createActivity_invalid_savesNothing() {
    Integer before =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM silva.activity_treatment_unit", Integer.class);

    CreateActivityRequestDto invalid = planned("DS", "comment");

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, invalid))
        .isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("baseCode: must be one of");

    entityManager.flush();
    Integer after =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM silva.activity_treatment_unit", Integer.class);
    assertThat(after).isEqualTo(before);
  }

  @Test
  @DisplayName("Saves the spatial file as the activity geometry in EPSG:3005")
  void createActivity_withSpatialFile_savesGeometry() {
    Long id =
        service
            .createActivity(
                OPENING_ID,
                planned("FE", null),
                "activity.geojson",
                () -> SQUARE_GEOJSON.getBytes(UTF_8))
            .activityId();
    entityManager.flush();

    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            "SELECT ST_SRID(geometry) AS srid, feature_area, feature_perimeter, "
                + "feature_class_skey, entry_userid, revision_count "
                + "FROM silva.activity_treatment_geometry WHERE activity_treatment_unit_id = ?",
            id);
    assertThat(row)
        .containsEntry("srid", 3005)
        .containsEntry("feature_class_skey", 2411L)
        .containsEntry("revision_count", 1);
    assertThat((String) row.get("entry_userid")).startsWith("IDIR\\");
    // A 100 m x 100 m square, within the error of reprojecting to EPSG:4326 and back
    assertThat((BigDecimal) row.get("feature_area"))
        .isCloseTo(new BigDecimal("1.0"), within(new BigDecimal("0.05")));
    assertThat((BigDecimal) row.get("feature_perimeter"))
        .isCloseTo(new BigDecimal("400"), within(new BigDecimal("5")));
  }

  @Test
  @DisplayName("Saves a GeoJSON file in EPSG:4326")
  void createActivity_withLongitudeLatitudeFile_savesGeometry() throws IOException {
    byte[] file = new ClassPathResource("spatial/activity-1527650.geojson").getContentAsByteArray();

    Long id =
        service
            .createActivity(OPENING_ID, planned("FE", null), "activity.geojson", () -> file)
            .activityId();
    entityManager.flush();

    BigDecimal area =
        jdbcTemplate.queryForObject(
            "SELECT feature_area FROM silva.activity_treatment_geometry "
                + "WHERE activity_treatment_unit_id = ?",
            BigDecimal.class,
            id);
    assertThat(area).isPositive();
  }

  @Test
  @DisplayName("Saves no geometry when there is no file")
  void createActivity_withoutFile_savesNoGeometry() {
    Long id = service.createActivity(OPENING_ID, planned("FE", null)).activityId();
    entityManager.flush();

    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM silva.activity_treatment_geometry "
                + "WHERE activity_treatment_unit_id = ?",
            Integer.class,
            id);
    assertThat(count).isZero();
  }

  @Test
  @DisplayName("Saves nothing when the spatial file is invalid")
  void createActivity_invalidFile_savesNothing() {
    Integer before =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM silva.activity_treatment_unit", Integer.class);

    CreateActivityRequestDto request = planned("FE", "comment");
    Supplier<byte[]> invalidFile = () -> "not a spatial file".getBytes(UTF_8);

    assertThatThrownBy(
            () -> service.createActivity(OPENING_ID, request, "bad.geojson", invalidFile))
        .isInstanceOf(ResponseStatusException.class);

    entityManager.flush();
    Integer after =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM silva.activity_treatment_unit", Integer.class);
    assertThat(after).isEqualTo(before);
  }

  private void givenOpeningGeometry(Long openingId, String wkt3005) {
    jdbcTemplate.update("DELETE FROM silva.opening_geometry WHERE opening_id = ?", openingId);
    jdbcTemplate.update(
        "INSERT INTO silva.opening_geometry (opening_id, geometry, feature_area, "
            + "feature_perimeter, feature_class_skey, entry_userid, entry_timestamp, "
            + "update_userid, update_timestamp, revision_count) "
            + "VALUES (?, ST_GeomFromText(?, 3005), 1, 1, 2409, 'TEST', now(), 'TEST', now(), 1)",
        openingId,
        wkt3005);
  }

  @Test
  @DisplayName("Saves the activity when its geometry is within the opening geometry")
  void createActivity_withinOpeningGeometry_saves() {
    givenOpeningGeometry(
        OPENING_ID,
        "POLYGON((849000 1499000, 851000 1499000, 851000 1501000, 849000 1501000, 849000"
            + " 1499000))");

    Long id =
        service
            .createActivity(
                OPENING_ID,
                planned("FE", null),
                "activity.geojson",
                () -> SQUARE_GEOJSON.getBytes(UTF_8))
            .activityId();

    assertThat(id).isNotNull();
  }

  @Test
  @DisplayName("Saves nothing when the activity geometry is outside the opening geometry")
  void createActivity_outsideOpeningGeometry_savesNothing() {
    givenOpeningGeometry(
        OPENING_ID,
        "POLYGON((800000 1400000, 800100 1400000, 800100 1400100, 800000 1400100, 800000"
            + " 1400000))");
    int before = activityCount();
    CreateActivityRequestDto request = planned("FE", null);
    Supplier<byte[]> file = () -> SQUARE_GEOJSON.getBytes(UTF_8);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request, "activity.geojson", file))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e ->
                assertThat(e.getReason())
                    .startsWith("Activity geometry must be within the opening geometry"));

    assertThat(activityCount()).isEqualTo(before);
  }

  private int activityCount() {
    entityManager.flush();
    return jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM silva.activity_treatment_unit", Integer.class);
  }

  @Test
  @WithMockJwt(cognitoGroups = {"Submitter_00099999"})
  @DisplayName("Rejects a user with a role only for another client and saves nothing")
  void createActivity_roleForAnotherClient_forbidden() {
    int before = activityCount();
    CreateActivityRequestDto request = planned("FE", null);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

    assertThat(activityCount()).isEqualTo(before);
  }

  @Test
  @WithMockJwt(cognitoGroups = {"Viewer"})
  @DisplayName("Rejects a user with only the viewer role")
  void createActivity_viewerOnly_forbidden() {
    CreateActivityRequestDto request = planned("FE", null);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  @Test
  @DisplayName("Rejects a technique and method that cannot be used with the base and saves nothing")
  void createActivity_combinationNotValidForBase_rejectedAndNothingSaved() {
    int before = activityCount();
    CreateActivityRequestDto request = planned("HC", null);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> {
              assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(exception.getReason())
                  .contains("techniqueCode: 'CG' is not valid for base HC");
            });
    assertThat(activityCount()).isEqualTo(before);
  }

  @Test
  @DisplayName("Rejects an area above the opening gross area and saves nothing")
  void createActivity_areaAboveGrossArea_rejectedAndNothingSaved() {
    int before = activityCount();
    // The opening has no gross area, so the prime cut block's 79.4 ha applies
    CreateActivityRequestDto request =
        new CreateActivityRequestDto(
            ActivityStatus.PLANNED,
            "FE",
            "CG",
            "BAGS",
            List.of("A"),
            List.of("BCP"),
            null,
            null,
            null,
            LocalDate.now().plusDays(30),
            new BigDecimal("79.5"),
            null,
            null,
            null,
            null,
            null);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> {
              assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(exception.getReason())
                  .contains("plannedArea: must not exceed the opening gross area of 79.4 ha");
            });
    assertThat(activityCount()).isEqualTo(before);
  }

  @Test
  @DisplayName("Rejects everyone for an opening without clients")
  void createActivity_openingWithoutClients_forbidden() {
    CreateActivityRequestDto request = planned("FE", null);

    assertThatThrownBy(() -> service.createActivity(OPENING_WITHOUT_CLIENTS, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  private void givenObligationHolder(String clientNumber) {
    jdbcTemplate.update(
        "INSERT INTO silva.cut_block_client (cblk_client_skey, cb_skey, "
            + "cut_block_client_type_code, client_locn_code, client_number, revision_count, "
            + "entry_userid, entry_timestamp, update_userid, update_timestamp) "
            + "VALUES (90000001, 189945, 'O', '00', ?, 1, 'TEST', now(), 'TEST', now())",
        clientNumber);
  }

  @Test
  @WithMockJwt(cognitoGroups = {"Planner_00010004"})
  @DisplayName("Lets the obligation holder on the cut block create an activity")
  void createActivity_obligationHolder_saves() {
    givenObligationHolder("00010004");

    assertThat(service.createActivity(OPENING_ID, planned("FE", null)).activityId()).isNotNull();
  }

  @Test
  @DisplayName("Rejects the licensee when the cut block has an obligation holder")
  void createActivity_licenseeWithObligationHolder_forbidden() {
    givenObligationHolder("00010004");
    CreateActivityRequestDto request = planned("FE", null);

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  @Test
  @WithMockJwt(cognitoGroups = {})
  @DisplayName("Reports an unknown opening as not found before checking access")
  void createActivity_unknownOpening_notFoundBeforeForbidden() {
    CreateActivityRequestDto request = planned("FE", null);

    assertThatThrownBy(() -> service.createActivity(-1L, request))
        .isInstanceOf(NotFoundGenericException.class);
  }

  @Test
  @WithMockJwt(cognitoGroups = {"Submitter_00099999"})
  @DisplayName("Checks access before validating the request")
  void createActivity_forbiddenAndInvalid_forbidden() {
    CreateActivityRequestDto request = planned("DS", "comment");

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  private Supplier<byte[]> failingReader(AtomicInteger calls, RuntimeException failure) {
    return () -> {
      calls.incrementAndGet();
      throw failure;
    };
  }

  @Test
  @WithMockJwt(cognitoGroups = {})
  @DisplayName("Does not read the file of an unknown opening")
  void createActivity_unknownOpening_doesNotReadFile() {
    AtomicInteger calls = new AtomicInteger();
    CreateActivityRequestDto request = planned("FE", null);
    Supplier<byte[]> reader = failingReader(calls, new IllegalStateException("scanned"));

    assertThatThrownBy(() -> service.createActivity(-1L, request, "activity.geojson", reader))
        .isInstanceOf(NotFoundGenericException.class);

    assertThat(calls).hasValue(0);
  }

  @Test
  @WithMockJwt(cognitoGroups = {"Submitter_00099999"})
  @DisplayName("Does not read the file when the user has no access")
  void createActivity_forbidden_doesNotReadFile() {
    AtomicInteger calls = new AtomicInteger();
    CreateActivityRequestDto request = planned("FE", null);
    Supplier<byte[]> reader = failingReader(calls, new IllegalStateException("scanned"));

    assertThatThrownBy(
            () -> service.createActivity(OPENING_ID, request, "activity.geojson", reader))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

    assertThat(calls).hasValue(0);
  }

  @Test
  @DisplayName("Reads the file once access is granted and reports its failure before validation")
  void createActivity_fileRejected_reportedBeforeValidationAndSavesNothing() {
    int before = activityCount();
    AtomicInteger calls = new AtomicInteger();
    ResponseStatusException rejected =
        new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Virus detected");
    CreateActivityRequestDto request = planned("DS", "comment");
    Supplier<byte[]> reader = failingReader(calls, rejected);

    assertThatThrownBy(
            () -> service.createActivity(OPENING_ID, request, "activity.geojson", reader))
        .isSameAs(rejected);

    assertThat(calls).hasValue(1);
    assertThat(activityCount()).isEqualTo(before);
  }

  private static CreatePlantingStockDto bySeedlot(String lot, long planted, Long beyondLimit) {
    return new CreatePlantingStockDto(
        PlantingStockIdentificationMethod.SEEDLOT, lot, null, planted, beyondLimit);
  }

  private static CreatePlantingStockDto byRequest(String requestId, long planted) {
    return new CreatePlantingStockDto(
        PlantingStockIdentificationMethod.REQUEST_ID, null, requestId, planted, null);
  }

  private static CreateActivityRequestDto planting(
      String techniqueCode, String methodCode, List<CreatePlantingUnitDto> units) {
    return new CreateActivityRequestDto(
        ActivityStatus.PLANNED,
        "PL",
        techniqueCode,
        methodCode,
        List.of("A"),
        List.of("BCP"),
        null,
        null,
        null,
        LocalDate.now().plusDays(30),
        new BigDecimal("12.5"),
        null,
        null,
        null,
        null,
        units);
  }

  private static SpatialUpload unitFile(String geoJson) {
    return new SpatialUpload("unit.geojson", () -> geoJson.getBytes(UTF_8));
  }

  private int plantingUnitCount() {
    entityManager.flush();
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM silva.planting_unit", Integer.class);
  }

  @Test
  @DisplayName("Saves a Planting activity with its units, stocks and the union of the unit maps")
  void createActivity_planting_savesUnitsStocksAndGeometry() {
    CreateActivityRequestDto request =
        planting(
            "PL",
            "MACH",
            List.of(
                new CreatePlantingUnitDto(
                    new BigDecimal("3.0"),
                    1,
                    List.of(bySeedlot("63155", 500, 20L), byRequest("2010dcr0002", 300))),
                new CreatePlantingUnitDto(
                    new BigDecimal("2.5"), 0, List.of(bySeedlot(" v0001 ", 100, null))),
                new CreatePlantingUnitDto(
                    new BigDecimal("1.0"), null, List.of(bySeedlot("63155", 50, null)))));
    List<SpatialUpload> files =
        List.of(unitFile(ADJACENT_SQUARE_GEOJSON), unitFile(SQUARE_GEOJSON));

    Long id = service.createActivity(OPENING_ID, request, null, files).activityId();

    assertThat(activityRow(id))
        .containsEntry("silv_base_code", "PL")
        .containsEntry("act_planted_no", 950L);
    List<Map<String, Object>> units =
        jdbcTemplate.queryForList(
            "SELECT planting_unit_id, results_ind, unit_seq_no, planted_area, "
                + "ST_XMin(geometry) AS min_x, feature_area "
                + "FROM silva.planting_unit WHERE activity_treatment_unit_id = ? "
                + "ORDER BY unit_seq_no",
            id);
    assertThat(units)
        .extracting(
            row -> row.get("unit_seq_no"),
            row -> row.get("results_ind"),
            row -> ((BigDecimal) row.get("planted_area")).toPlainString())
        .containsExactly(tuple(1, "N", "3.0"), tuple(2, "N", "2.5"), tuple(3, "N", "1.0"));
    // Each unit keeps its own map: unit 1 the square, unit 2 the adjacent one, unit 3 none
    assertThat((Double) units.get(0).get("min_x")).isCloseTo(850000, within(1.0));
    assertThat((Double) units.get(1).get("min_x")).isCloseTo(850100, within(1.0));
    assertThat(units.get(2)).containsEntry("min_x", null).containsEntry("feature_area", null);

    Object unit1 = units.get(0).get("planting_unit_id");
    Object unit2 = units.get(1).get("planting_unit_id");
    Object unit3 = units.get(2).get("planting_unit_id");
    List<Map<String, Object>> stocks =
        jdbcTemplate.queryForList(
            "SELECT * FROM silva.planting_rslt WHERE activity_treatment_unit_id = ? "
                + "ORDER BY plant_rslt_seq_no",
            id);
    assertThat(stocks)
        .extracting(
            row -> row.get("plant_rslt_seq_no"),
            row -> row.get("planting_unit_id"),
            row -> row.get("results_ind"),
            row -> row.get("silv_tree_species_code"),
            row -> row.get("number_planted"),
            row -> row.get("planted_no_beyond_xfer_limit"),
            row -> row.get("seedlot_number"),
            row -> row.get("veg_lot_id"),
            row -> row.get("request_skey"),
            row -> row.get("item_id"),
            row -> row.get("climate_based_seed_xfer_ind"))
        .containsExactly(
            tuple(1, unit1, "N", "PLI", 500L, 20L, "63155", null, null, null, "N"),
            tuple(2, unit1, "N", "SX", 300L, null, "63121", null, 266434L, "A", "N"),
            tuple(3, unit2, "N", "ACT", 100L, null, null, "V0001", null, null, "N"),
            tuple(4, unit3, "N", "PLI", 50L, null, "63155", null, null, null, "N"));

    Map<String, Object> geometry =
        jdbcTemplate.queryForMap(
            "SELECT ST_GeometryType(geometry) AS type, ST_IsValid(geometry) AS valid, "
                + "feature_area FROM silva.activity_treatment_geometry "
                + "WHERE activity_treatment_unit_id = ?",
            id);
    // The two touching unit maps are dissolved into one valid polygon
    assertThat(geometry).containsEntry("type", "ST_Polygon").containsEntry("valid", true);
    assertThat((BigDecimal) geometry.get("feature_area"))
        .isCloseTo(new BigDecimal("2.0"), within(new BigDecimal("0.1")));
  }

  @Test
  @DisplayName("Saves a Planting activity that plants no trees without planting units")
  void createActivity_plantingWithoutTrees_savesNoUnits() {
    int unitsBefore = plantingUnitCount();

    Long id = service.createActivity(OPENING_ID, planting("SE", "CONE", null)).activityId();

    assertThat(activityRow(id))
        .containsEntry("silv_base_code", "PL")
        .containsEntry("act_planted_no", null);
    assertThat(plantingUnitCount()).isEqualTo(unitsBefore);
  }

  @Test
  @DisplayName("Saves nothing when a planting stock lot is unknown or repeated in its unit")
  void createActivity_plantingInvalidLots_savesNothing() {
    int before = activityCount();
    CreateActivityRequestDto request =
        planting(
            "PL",
            "MACH",
            List.of(
                new CreatePlantingUnitDto(
                    new BigDecimal("1.0"),
                    null,
                    List.of(
                        bySeedlot("99999", 10, null),
                        bySeedlot("63155", 10, null),
                        byRequest("2010DCR0001", 10)))));

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e ->
                assertThat(e.getReason())
                    .contains(
                        "plantingUnits[0].stocks[0].seedlotNumber: "
                            + "seedlot 99999 was not found in SPAR")
                    .contains(
                        "plantingUnits[0].stocks[2].requestId: lot 63155 is already used by "
                            + "plantingUnits[0].stocks[1] of the same planting unit"));
    assertThat(activityCount()).isEqualTo(before);
  }

  @Test
  @DisplayName("Saves nothing when the maps of two planting units overlap")
  void createActivity_overlappingUnitMaps_savesNothing() {
    int before = activityCount();
    CreateActivityRequestDto request =
        planting(
            "PL",
            "MACH",
            List.of(
                new CreatePlantingUnitDto(
                    new BigDecimal("1.0"), 0, List.of(bySeedlot("63155", 10, null))),
                new CreatePlantingUnitDto(
                    new BigDecimal("1.0"), 1, List.of(bySeedlot("63599", 10, null)))));
    List<SpatialUpload> files = List.of(unitFile(SQUARE_GEOJSON), unitFile(SQUARE_GEOJSON));

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request, null, files))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e ->
                assertThat(e.getReason())
                    .isEqualTo("plantingUnits[1]: map overlaps the map of plantingUnits[0]"));
    assertThat(activityCount()).isEqualTo(before);
  }

  @Test
  @DisplayName("Reports an invalid planting unit map against its unit")
  void createActivity_invalidUnitMap_reportedForTheUnit() {
    CreateActivityRequestDto request =
        planting(
            "PL",
            "MACH",
            List.of(
                new CreatePlantingUnitDto(
                    new BigDecimal("1.0"), 0, List.of(bySeedlot("63155", 10, null)))));
    List<SpatialUpload> files = List.of(unitFile("not a spatial file"));

    assertThatThrownBy(() -> service.createActivity(OPENING_ID, request, null, files))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason()).startsWith("plantingUnits[0]: ");
            });
  }
}
