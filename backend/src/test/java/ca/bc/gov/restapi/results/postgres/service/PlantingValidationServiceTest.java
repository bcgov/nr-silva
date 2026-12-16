package ca.bc.gov.restapi.results.postgres.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.LookupResult;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.ResolvedLot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | PlantingValidationService | SPAR lots")
class PlantingValidationServiceTest {

  private static final ResolvedLot SEEDLOT_63155 =
      new ResolvedLot("63155", SparLotType.SEEDLOT, "PLI", "lodgepole pine", null, null, null);
  private static final ResolvedLot REQUEST_63155 =
      new ResolvedLot(
          "63155", SparLotType.SEEDLOT, "PLI", "lodgepole pine", "2010DCR0001A", 266432L, "A");
  private static final ResolvedLot VEG_LOT_V0001 =
      new ResolvedLot("V0001", SparLotType.VEG_LOT, "ACT", "black cottonwood", null, null, null);

  @Mock private PlantingLotService lotService;

  private PlantingValidationService service;

  @BeforeEach
  void setUp() {
    service = new PlantingValidationService(lotService);
  }

  private static CreatePlantingStockDto bySeedlot(String lot) {
    return new CreatePlantingStockDto(
        PlantingStockIdentificationMethod.SEEDLOT, lot, null, 100L, null);
  }

  private static CreatePlantingStockDto byRequest(String requestId) {
    return new CreatePlantingStockDto(
        PlantingStockIdentificationMethod.REQUEST_ID, null, requestId, 100L, null);
  }

  private static CreatePlantingUnitDto unit(CreatePlantingStockDto... stocks) {
    return new CreatePlantingUnitDto(BigDecimal.ONE, null, List.of(stocks));
  }

  private static CreateActivityRequestDto planting(List<CreatePlantingUnitDto> units) {
    return new CreateActivityRequestDto(
        ActivityStatus.PLANNED,
        "PL",
        null,
        null,
        null,
        List.of("BCP"),
        null,
        null,
        null,
        LocalDate.of(2999, 1, 1),
        BigDecimal.TEN,
        null,
        null,
        null,
        null,
        units);
  }

  @Test
  @DisplayName("Resolves every stock by its method, in request order")
  void resolveLots_returnsLotsByUnitAndStock() {
    when(lotService.findLot("63155")).thenReturn(LookupResult.found(SEEDLOT_63155));
    when(lotService.findLot("V0001")).thenReturn(LookupResult.found(VEG_LOT_V0001));
    when(lotService.findRequest("2010DCR0001")).thenReturn(LookupResult.found(REQUEST_63155));

    List<List<ResolvedLot>> lots =
        service.resolveLots(
            planting(
                List.of(
                    unit(bySeedlot("63155"), bySeedlot("V0001")),
                    unit(byRequest("2010DCR0001")))));

    assertThat(lots)
        .containsExactly(List.of(SEEDLOT_63155, VEG_LOT_V0001), List.of(REQUEST_63155));
  }

  @Test
  @DisplayName("Allows the same lot in different units and looks each input up once")
  void resolveLots_sameLotInOtherUnit_allowedAndLookedUpOnce() {
    when(lotService.findLot("63155")).thenReturn(LookupResult.found(SEEDLOT_63155));

    List<List<ResolvedLot>> lots =
        service.resolveLots(
            planting(List.of(unit(bySeedlot("63155")), unit(bySeedlot(" 63155 ")))));

    assertThat(lots).containsExactly(List.of(SEEDLOT_63155), List.of(SEEDLOT_63155));
    verify(lotService, times(1)).findLot("63155");
  }

  @Test
  @DisplayName("Rejects a lot used twice in a unit, also when given once by request ID")
  void resolveLots_sameLotInUnit_rejected() {
    when(lotService.findLot("63155")).thenReturn(LookupResult.found(SEEDLOT_63155));
    when(lotService.findRequest("2010DCR0001")).thenReturn(LookupResult.found(REQUEST_63155));
    CreateActivityRequestDto request =
        planting(List.of(unit(bySeedlot("63155"), byRequest("2010DCR0001"))));

    assertThatThrownBy(() -> service.resolveLots(request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason())
                  .isEqualTo(
                      "plantingUnits[0].stocks[1].requestId: lot 63155 is already used by "
                          + "plantingUnits[0].stocks[0] of the same planting unit");
            });
  }

  @Test
  @DisplayName("Lists every stock that cannot be resolved against its field")
  void resolveLots_lookupErrors_listedTogether() {
    when(lotService.findLot("99999"))
        .thenReturn(LookupResult.notFound("seedlot 99999 was not found in SPAR"));
    when(lotService.findRequest("BAD")).thenReturn(LookupResult.invalid("'BAD' is not valid"));
    CreateActivityRequestDto request =
        planting(List.of(unit(bySeedlot("99999")), unit(byRequest("BAD"))));

    assertThatThrownBy(() -> service.resolveLots(request))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e ->
                assertThat(e.getReason())
                    .isEqualTo(
                        "plantingUnits[0].stocks[0].seedlotNumber: seedlot 99999 was not found in"
                            + " SPAR, plantingUnits[1].stocks[0].requestId: 'BAD' is not valid"));
  }

  @Test
  @DisplayName("Resolves nothing when there are no planting units")
  void resolveLots_withoutUnits_returnsEmpty() {
    assertThat(service.resolveLots(planting(null))).isEmpty();
  }
}
