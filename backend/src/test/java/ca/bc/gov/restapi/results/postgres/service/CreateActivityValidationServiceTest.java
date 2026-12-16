package ca.bc.gov.restapi.results.postgres.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.entity.GenericCodeEntity;
import ca.bc.gov.restapi.results.common.util.DateUtil;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvBaseCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvFundSrceCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvMethodCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvObjectiveCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvTechniqueCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import ca.bc.gov.restapi.results.postgres.repository.ActivityCodeXrefPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvBaseCodePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvFundSrceCodePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvMethodCodePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvObjectiveCodePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvTechniqueCodePostgresRepository;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Unit Test | CreateActivityValidationService")
class CreateActivityValidationServiceTest {

  @Mock private SilvBaseCodePostgresRepository baseCodeRepository;
  @Mock private SilvTechniqueCodePostgresRepository techniqueCodeRepository;
  @Mock private SilvMethodCodePostgresRepository methodCodeRepository;
  @Mock private SilvObjectiveCodePostgresRepository objectiveCodeRepository;
  @Mock private SilvFundSrceCodePostgresRepository fundSrceCodeRepository;
  @Mock private ActivityCodeXrefPostgresRepository xrefRepository;
  @Mock private PlantingLotService plantingLotService;

  private CreateActivityValidationService service;

  /** Mutable copy of the request so each test only changes what it cares about. */
  private static class Request {
    ActivityStatus status = ActivityStatus.PLANNED;
    String baseCode = "HC";
    String techniqueCode = null;
    String methodCode = null;
    List<String> objectiveCodes = List.of("A");
    List<String> fundingSourceCodes = List.of("BCP");
    LocalDate plannedDate = DateUtil.todayInVancouver().plusDays(1);
    BigDecimal plannedArea = new BigDecimal("10.5");
    BigDecimal plannedCost = null;
    LocalDate completionDate = null;
    BigDecimal treatedArea = null;
    BigDecimal actualCost = null;
    List<CreatePlantingUnitDto> plantingUnits = null;
    BigDecimal openingGrossArea = null;
    boolean activityFile = false;
    Set<Integer> unitFileIndexes = Set.of();

    CreateActivityRequestDto build() {
      return new CreateActivityRequestDto(
          status,
          baseCode,
          techniqueCode,
          methodCode,
          objectiveCodes,
          fundingSourceCodes,
          null,
          null,
          null,
          plannedDate,
          plannedArea,
          plannedCost,
          completionDate,
          treatedArea,
          actualCost,
          plantingUnits);
    }
  }

  private static <T extends GenericCodeEntity> T inEffect(T entity) {
    entity.setDescription("description");
    entity.setEffectiveDate(LocalDate.of(2000, 1, 1));
    entity.setExpiryDate(LocalDate.of(9999, 12, 31));
    return entity;
  }

  private static <T extends GenericCodeEntity> List<T> codes(
      Iterable<String> codes, Function<String, T> factory) {
    List<T> entities = new java.util.ArrayList<>();
    codes.forEach(code -> entities.add(inEffect(factory.apply(code))));
    return entities;
  }

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    service =
        new CreateActivityValidationService(
            Validation.buildDefaultValidatorFactory().getValidator(),
            baseCodeRepository,
            techniqueCodeRepository,
            methodCodeRepository,
            objectiveCodeRepository,
            fundSrceCodeRepository,
            xrefRepository,
            new PlantingValidationService(plantingLotService));

    when(baseCodeRepository.findAllById(any()))
        .thenAnswer(
            call ->
                codes(
                    (Iterable<String>) call.getArgument(0),
                    code -> SilvBaseCodePostgresEntity.builder().code(code).build()));
    when(techniqueCodeRepository.findAllById(any()))
        .thenAnswer(
            call ->
                codes(
                    (Iterable<String>) call.getArgument(0),
                    code -> SilvTechniqueCodePostgresEntity.builder().code(code).build()));
    when(methodCodeRepository.findAllById(any()))
        .thenAnswer(
            call ->
                codes(
                    (Iterable<String>) call.getArgument(0),
                    code -> SilvMethodCodePostgresEntity.builder().code(code).build()));
    when(objectiveCodeRepository.findAllById(any()))
        .thenAnswer(
            call ->
                codes(
                    (Iterable<String>) call.getArgument(0),
                    code -> SilvObjectiveCodePostgresEntity.builder().code(code).build()));
    // Every combination is valid unless a test says otherwise
    when(xrefRepository.existsBaseTechniqueMethod(any(), any(), any())).thenReturn(true);
    when(xrefRepository.existsBaseTechnique(any(), any())).thenReturn(true);
    when(xrefRepository.findObjectivesForBase(any(), any()))
        .thenAnswer(call -> new java.util.HashSet<String>(call.getArgument(1)));
    when(xrefRepository.findFundingSourcesForBase(any(), any()))
        .thenAnswer(call -> new java.util.HashSet<String>(call.getArgument(1)));
    when(fundSrceCodeRepository.findAllById(any()))
        .thenAnswer(
            call ->
                codes(
                    (Iterable<String>) call.getArgument(0),
                    code -> SilvFundSrceCodePostgresEntity.builder().code(code).build()));
  }

  private String errorOf(Request request) {
    CreateActivityRequestDto dto = request.build();
    ResponseStatusException exception =
        org.junit.jupiter.api.Assertions.assertThrows(
            ResponseStatusException.class,
            () ->
                service.validate(
                    dto,
                    request.openingGrossArea,
                    request.activityFile,
                    request.unitFileIndexes));
    assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    return exception.getReason();
  }

  private void assertValid(Request request) {
    CreateActivityRequestDto dto = request.build();
    assertThatCode(
            () ->
                service.validate(
                    dto,
                    request.openingGrossArea,
                    request.activityFile,
                    request.unitFileIndexes))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("Accepts a valid planned activity")
  void validate_validPlanned_passes() {
    assertValid(new Request());
  }

  @Test
  @DisplayName("Accepts a valid completed activity with technique, method and costs")
  void validate_validCompleted_passes() {
    Request request = new Request();
    request.status = ActivityStatus.COMPLETED;
    request.completionDate = DateUtil.todayInVancouver().minusYears(1);
    request.treatedArea = new BigDecimal("20.0");
    request.techniqueCode = "BU";
    request.methodCode = "MACH";
    request.plannedCost = new BigDecimal("1500");
    request.actualCost = new BigDecimal("1200");
    request.objectiveCodes = List.of("A", "B", "C", "D", "E");
    request.fundingSourceCodes = List.of("BCP", "BCT", "CBI", "CF", "FIP");

    assertValid(request);
  }

  @Test
  @DisplayName("Completed activity does not need planned date, area or cost, and accepts any date")
  void validate_completedWithoutPlannedFields_passes() {
    Request request = new Request();
    request.status = ActivityStatus.COMPLETED;
    request.completionDate = DateUtil.todayInVancouver().plusDays(10);
    request.treatedArea = new BigDecimal("20.0");
    request.plannedDate = null;
    request.plannedArea = null;
    request.plannedCost = null;
    assertValid(request);

    request.plannedDate = DateUtil.todayInVancouver().minusYears(2);
    assertValid(request);
    request.plannedDate = DateUtil.todayInVancouver().plusYears(2);
    assertValid(request);
  }

  @Test
  @DisplayName("Accepts areas up to the opening gross area")
  void validate_areasWithinGrossArea_passes() {
    Request request = new Request();
    request.openingGrossArea = new BigDecimal("10.5000");
    assertValid(request);

    request.status = ActivityStatus.COMPLETED;
    request.completionDate = DateUtil.todayInVancouver();
    request.treatedArea = new BigDecimal("10.5");
    assertValid(request);
  }

  @Test
  @DisplayName("Rejects planned and treated areas above the opening gross area")
  void validate_areasAboveGrossArea_rejected() {
    Request request = new Request();
    request.status = ActivityStatus.COMPLETED;
    request.completionDate = DateUtil.todayInVancouver();
    request.plannedArea = new BigDecimal("12.6");
    request.treatedArea = new BigDecimal("12.6");
    request.openingGrossArea = new BigDecimal("12.5000");

    assertThat(errorOf(request))
        .contains("plannedArea: must not exceed the opening gross area of 12.5 ha")
        .contains("treatedArea: must not exceed the opening gross area of 12.5 ha");
  }

  @Test
  @DisplayName("Planned activity requires planned date and planned area")
  void validate_plannedWithoutDateAndArea_rejected() {
    Request request = new Request();
    request.plannedDate = null;
    request.plannedArea = null;

    assertThat(errorOf(request))
        .contains("plannedDate: must not be null")
        .contains("plannedArea: must not be null");
  }

  @Test
  @DisplayName("Reports list element violations with the plain field path")
  void validate_blankListElement_reportedWithoutListElementSuffix() {
    Request request = new Request();
    request.objectiveCodes = List.of(" ");

    assertThat(errorOf(request))
        .contains("objectiveCodes[0]: must not be blank")
        .doesNotContain("<list element>");
  }

  @Test
  @DisplayName("Accepts every basic base code")
  void validate_everyBasicBase_passes() {
    for (String base : CreateActivityValidationService.BASIC_BASE_CODES) {
      Request request = new Request();
      request.baseCode = base;
      assertValid(request);
    }
    assertThat(CreateActivityValidationService.BASIC_BASE_CODES)
        .containsExactlyInAnyOrder(
            "AU", "BR", "CC", "CM", "EP", "FE", "HC", "HI", "JS", "LB", "PC", "PR", "RC", "RD",
            "SP", "ST", "SU", "SX");
  }

  @Test
  @DisplayName("Rejects a technique that cannot be used with the base")
  void validate_techniqueNotForBase_rejected() {
    Request request = new Request();
    request.techniqueCode = "BU";
    when(xrefRepository.existsBaseTechniqueMethod("HC", "BU", null)).thenReturn(false);
    when(xrefRepository.existsBaseTechnique("HC", "BU")).thenReturn(false);

    assertThat(errorOf(request)).contains("techniqueCode: 'BU' is not valid for base HC");
  }

  @Test
  @DisplayName("Rejects a method that cannot be used with the base and technique")
  void validate_methodNotForTechnique_rejected() {
    Request request = new Request();
    request.techniqueCode = "BU";
    request.methodCode = "MACH";
    when(xrefRepository.existsBaseTechniqueMethod("HC", "BU", "MACH")).thenReturn(false);

    assertThat(errorOf(request))
        .contains("methodCode: 'MACH' is not valid for base HC and technique BU");
  }

  @Test
  @DisplayName("Rejects a method given without a technique when the base has no such combination")
  void validate_methodWithoutTechnique_rejected() {
    Request request = new Request();
    request.methodCode = "MACH";
    when(xrefRepository.existsBaseTechniqueMethod("HC", null, "MACH")).thenReturn(false);

    assertThat(errorOf(request))
        .contains("methodCode: 'MACH' is not valid for base HC without a technique");
  }

  @Test
  @DisplayName("Requires a method when the base and technique are only valid with one")
  void validate_techniqueWithoutRequiredMethod_rejected() {
    Request request = new Request();
    request.techniqueCode = "BU";
    when(xrefRepository.existsBaseTechniqueMethod("HC", "BU", null)).thenReturn(false);

    assertThat(errorOf(request))
        .contains("methodCode: must not be null for base HC and technique BU");
  }

  @Test
  @DisplayName("Rejects objectives and funding sources that cannot be used with the base")
  void validate_objectiveAndFundingNotForBase_rejected() {
    Request request = new Request();
    request.objectiveCodes = List.of("A", "B");
    request.fundingSourceCodes = List.of("BCP", "FIP");
    when(xrefRepository.findObjectivesForBase("HC", request.objectiveCodes))
        .thenReturn(java.util.Set.of("A"));
    when(xrefRepository.findFundingSourcesForBase("HC", request.fundingSourceCodes))
        .thenReturn(java.util.Set.of("BCP"));

    assertThat(errorOf(request))
        .contains("objectiveCodes: 'B' is not valid for base HC")
        .contains("fundingSourceCodes: 'FIP' is not valid for base HC")
        .doesNotContain("'A'")
        .doesNotContain("'BCP'");
  }

  @Test
  @DisplayName("Does not check combinations for codes that are already invalid")
  void validate_invalidCodes_combinationsNotChecked() {
    Request request = new Request();
    request.techniqueCode = "BU";
    request.objectiveCodes = List.of("A", "A");
    when(xrefRepository.existsBaseTechniqueMethod(any(), any(), any())).thenReturn(false);
    when(xrefRepository.existsBaseTechnique(any(), any())).thenReturn(false);
    org.mockito.Mockito.doReturn(List.of()).when(techniqueCodeRepository).findAllById(any());

    assertThat(errorOf(request))
        .contains("techniqueCode: 'BU' is not a valid code currently in effect")
        .contains("objectiveCodes: duplicate values are not allowed")
        .doesNotContain("is not valid for base");
  }

  @Test
  @DisplayName("Rejects non-basic and unknown base codes")
  void validate_nonBasicBase_rejected() {
    for (String base : List.of("DS", "DN", "ZZ")) {
      Request request = new Request();
      request.baseCode = base;
      assertThat(errorOf(request)).contains("baseCode: must be one of");
    }
  }

  @Test
  @DisplayName("Reports every field violation together")
  void validate_manyViolations_reportedTogether() {
    Request request = new Request();
    request.status = null;
    request.fundingSourceCodes = List.of();
    request.objectiveCodes = List.of("A", "B", "C", "D", "E", "F");
    request.plannedArea = new BigDecimal("0");
    request.plannedCost = new BigDecimal("10.5");

    String error = errorOf(request);

    assertThat(error)
        .contains("status: must not be null")
        .contains("fundingSourceCodes: must not be empty")
        .contains("objectiveCodes: size must be between 0 and 5")
        .contains("plannedArea: must be greater than 0")
        .contains("plannedCost: must be a whole number of dollars");
  }

  @Test
  @DisplayName("Reports a missing base code without failing the other checks")
  void validate_missingBaseCode_reportedWithoutFailing() {
    Request request = new Request();
    request.baseCode = null;
    request.plannedArea = new BigDecimal("900.0");

    assertThat(errorOf(request)).contains("baseCode: must not be blank");
  }

  @Test
  @DisplayName("Rejects negative costs, and areas with more than one decimal")
  void validate_numericBounds_rejected() {
    Request request = new Request();
    request.plannedArea = new BigDecimal("10.55");
    request.plannedCost = new BigDecimal("-1");

    assertThat(errorOf(request))
        .contains("plannedArea:")
        .contains("plannedCost: must be greater than or equal to 0");
  }

  @Test
  @DisplayName("Requires completion date and treated area for completed activities")
  void validate_completedWithoutFields_rejected() {
    Request request = new Request();
    request.status = ActivityStatus.COMPLETED;

    assertThat(errorOf(request))
        .contains("completionDate: must not be null")
        .contains("treatedArea: must not be null");
  }

  @Test
  @DisplayName("Rejects completed-only fields on a planned activity")
  void validate_plannedWithCompletedFields_rejected() {
    Request request = new Request();
    request.completionDate = DateUtil.todayInVancouver();
    request.treatedArea = new BigDecimal("5.0");
    request.actualCost = new BigDecimal("100");

    assertThat(errorOf(request))
        .contains("completionDate: only allowed when the status is COMPLETED")
        .contains("treatedArea: only allowed when the status is COMPLETED")
        .contains("actualCost: only allowed when the status is COMPLETED");
  }

  @Test
  @DisplayName("Planned date must be later than the current date")
  void validate_plannedDate_mustBeInTheFuture() {
    Request today = new Request();
    today.plannedDate = DateUtil.todayInVancouver();
    Request past = new Request();
    past.plannedDate = DateUtil.todayInVancouver().minusDays(1);

    assertThat(errorOf(today)).contains("plannedDate: must be later than the current date");
    assertThat(errorOf(past)).contains("plannedDate: must be later than the current date");
  }

  @Test
  @DisplayName("Rejects codes that do not exist or are not currently in effect")
  void validate_codesNotInEffect_rejected() {
    SilvTechniqueCodePostgresEntity expired =
        inEffect(SilvTechniqueCodePostgresEntity.builder().code("BU").build());
    expired.setExpiryDate(DateUtil.todayInVancouver().minusDays(1));
    SilvObjectiveCodePostgresEntity notStarted =
        inEffect(SilvObjectiveCodePostgresEntity.builder().code("A").build());
    notStarted.setEffectiveDate(DateUtil.todayInVancouver().plusDays(1));
    doReturn(List.of(expired)).when(techniqueCodeRepository).findAllById(any());
    doReturn(List.of(notStarted)).when(objectiveCodeRepository).findAllById(any());
    doReturn(List.of()).when(fundSrceCodeRepository).findAllById(any());

    Request request = new Request();
    request.techniqueCode = "BU";
    request.objectiveCodes = List.of("A");

    assertThat(errorOf(request))
        .contains("techniqueCode: 'BU' is not a valid code currently in effect")
        .contains("objectiveCodes: 'A' is not a valid code currently in effect")
        .contains("fundingSourceCodes: 'BCP' is not a valid code currently in effect");
  }

  @Test
  @DisplayName("Rejects duplicate objectives and funding sources")
  void validate_duplicateCodes_rejected() {
    Request request = new Request();
    request.objectiveCodes = List.of("A", "A");
    request.fundingSourceCodes = List.of("BCP", "BCP");

    assertThat(errorOf(request))
        .contains("objectiveCodes: duplicate values are not allowed")
        .contains("fundingSourceCodes: duplicate values are not allowed");
  }

  private static CreatePlantingStockDto stock(
      PlantingStockIdentificationMethod method,
      String seedlotNumber,
      String requestId,
      Long numberPlanted,
      Long numberBeyondTransferLimit) {
    return new CreatePlantingStockDto(
        method, seedlotNumber, requestId, numberPlanted, numberBeyondTransferLimit);
  }

  private static CreatePlantingStockDto seedlotStock(long numberPlanted) {
    return stock(PlantingStockIdentificationMethod.SEEDLOT, "63155", null, numberPlanted, null);
  }

  private static CreatePlantingUnitDto unit(Integer fileIndex, CreatePlantingStockDto... stocks) {
    return new CreatePlantingUnitDto(new BigDecimal("1.0"), fileIndex, List.of(stocks));
  }

  private static Request planting(CreatePlantingUnitDto... units) {
    Request request = new Request();
    request.baseCode = "PL";
    request.plantingUnits = List.of(units);
    return request;
  }

  @Test
  @DisplayName("Accepts a Planting activity with planting units, stocks and unit maps")
  void validate_planting_passes() {
    Request request =
        planting(
            unit(0, seedlotStock(500)),
            unit(
                null,
                stock(
                    PlantingStockIdentificationMethod.REQUEST_ID, null, "2010DCR0001", 10L, 10L)));
    request.unitFileIndexes = Set.of(0);

    assertValid(request);
  }

  @Test
  @DisplayName("Requires at least one planting unit for a Planting activity")
  void validate_plantingWithoutUnits_rejected() {
    Request request = planting();

    assertThat(errorOf(request)).contains("plantingUnits: must contain at least one planting unit");

    request.plantingUnits = null;
    assertThat(errorOf(request)).contains("plantingUnits: must contain at least one planting unit");
  }

  @ParameterizedTest
  @CsvSource({"SE,", "CG,", ",LAYOT", ",BAGS", ",VEXAR"})
  @DisplayName("Planting activities that plant no trees need no units, stocks or trees planted")
  void validate_plantingWithoutTrees_unitsAndTreesOptional(String technique, String method) {
    Request request = planting();
    request.techniqueCode = technique;
    request.methodCode = method;
    assertValid(request);

    request.plantingUnits = List.of(unit(null), unit(null, seedlotStock(0)));
    assertValid(request);
  }

  @Test
  @DisplayName("Requires at least one stock in each planting unit")
  void validate_unitWithoutStocks_rejected() {
    assertThat(errorOf(planting(unit(null, seedlotStock(10)), unit(null))))
        .contains("plantingUnits[1].stocks: must contain at least one planting stock")
        .doesNotContain("plantingUnits[0]");
  }

  @Test
  @DisplayName("Checks the number planted and the lot fields of each stock")
  void validate_stockRules_rejected() {
    Request request =
        planting(
            unit(
                null,
                seedlotStock(0),
                stock(PlantingStockIdentificationMethod.SEEDLOT, "63155", null, 100L, 101L),
                stock(PlantingStockIdentificationMethod.SEEDLOT, " ", "2010DCR0001", 1L, null),
                stock(PlantingStockIdentificationMethod.REQUEST_ID, "63155", null, 1L, null),
                stock(PlantingStockIdentificationMethod.SEEDLOT, "63155", null, null, 5L)));

    assertThat(errorOf(request))
        .contains("plantingUnits[0].stocks[0].numberPlanted: must be greater than 0")
        .contains(
            "plantingUnits[0].stocks[1].numberBeyondTransferLimit: must not exceed the number"
                + " planted")
        .contains(
            "plantingUnits[0].stocks[2].seedlotNumber: must not be blank when the method is"
                + " SEEDLOT")
        .contains("plantingUnits[0].stocks[2].requestId: not allowed when the method is SEEDLOT")
        .contains(
            "plantingUnits[0].stocks[3].seedlotNumber: not allowed when the method is REQUEST_ID")
        .contains(
            "plantingUnits[0].stocks[3].requestId: must not be blank when the method is"
                + " REQUEST_ID")
        .contains("plantingUnits[0].stocks[4].numberPlanted: must not be null")
        .doesNotContain("stocks[4].numberBeyondTransferLimit");
  }

  @Test
  @DisplayName("Rejects planting units and unit maps for other bases")
  void validate_plantingPartsOnOtherBase_rejected() {
    Request request = new Request();
    request.plantingUnits = List.of(unit(0, seedlotStock(10)));
    request.unitFileIndexes = Set.of(0);

    assertThat(errorOf(request))
        .contains("plantingUnits: only allowed when the base is PL")
        .contains("unitFiles: only allowed when the base is PL");
  }

  @Test
  @DisplayName("Rejects the activity spatial file for a Planting activity")
  void validate_plantingWithActivityFile_rejected() {
    Request request = planting(unit(null, seedlotStock(10)));
    request.activityFile = true;

    assertThat(errorOf(request))
        .contains(
            "file: not allowed when the base is PL, upload the map of each planting unit in"
                + " unitFiles");
  }

  @Test
  @DisplayName("Checks that each unit map is uploaded, used by one unit, and every map is used")
  void validate_unitFileReferences_rejected() {
    Request request =
        planting(
            unit(2, seedlotStock(10)), unit(0, seedlotStock(10)), unit(0, seedlotStock(10)));
    request.unitFileIndexes = Set.of(0, 1);

    assertThat(errorOf(request))
        .contains("plantingUnits[0].fileIndex: no unit file was uploaded at index 2")
        .contains("plantingUnits[2].fileIndex: unit file 0 is already used by plantingUnits[1]")
        .contains("unitFiles[1]: is not used by any planting unit");
  }

  @Test
  @DisplayName("Rejects a planting unit larger than the opening gross area")
  void validate_unitAreaAboveGrossArea_rejected() {
    Request request = planting(unit(null, seedlotStock(10)));
    request.plannedArea = new BigDecimal("0.5");
    request.openingGrossArea = new BigDecimal("0.5000");

    assertThat(errorOf(request))
        .isEqualTo(
            "plantingUnits[0].plantedArea: must not exceed the opening gross area of 0.5 ha");
  }
}
