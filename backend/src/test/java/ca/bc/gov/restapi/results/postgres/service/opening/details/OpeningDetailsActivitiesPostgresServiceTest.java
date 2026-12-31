package ca.bc.gov.restapi.results.postgres.service.opening.details;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityBaseDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDetailsDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDto;
import ca.bc.gov.restapi.results.common.repository.ActivityTreatmentUnitRepository;
import ca.bc.gov.restapi.results.common.repository.SilvicultureCommentRepository;
import ca.bc.gov.restapi.results.common.service.ForestClientService;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingUnitEntity;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuFundSrcePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuObjectivePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingRsltPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitStockProjection;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | OpeningDetailsActivitiesPostgresService | Planting units")
class OpeningDetailsActivitiesPostgresServiceTest {

  @Mock private ActivityTreatmentUnitRepository activityRepository;
  @Mock private ForestClientService forestClientService;
  @Mock private SilvicultureCommentRepository commentRepository;
  @Mock private ActivityTuObjectivePostgresRepository objectiveRepository;
  @Mock private ActivityTuFundSrcePostgresRepository fundSrceRepository;
  @Mock private PlantingUnitPostgresRepository plantingUnitRepository;
  @Mock private PlantingRsltPostgresRepository plantingRsltRepository;

  private OpeningDetailsActivitiesPostgresService service;

  @BeforeEach
  void setUp() {
    service =
        new OpeningDetailsActivitiesPostgresService(
            activityRepository,
            forestClientService,
            commentRepository,
            objectiveRepository,
            fundSrceRepository,
            plantingUnitRepository,
            plantingRsltRepository);
  }

  private PlantingUnitStockProjection stock(
      Long unitId, String code, String name, Long planted, Long beyond, String reqId, String lot) {
    PlantingUnitStockProjection proj = mock(PlantingUnitStockProjection.class);
    when(proj.getPlantingUnitId()).thenReturn(unitId);
    when(proj.getSpeciesCode()).thenReturn(code);
    when(proj.getSpeciesName()).thenReturn(name);
    when(proj.getPlantedNumber()).thenReturn(planted);
    when(proj.getNumberBeyondTransferLimit()).thenReturn(beyond);
    when(proj.isCbst()).thenReturn(false);
    when(proj.getRequestId()).thenReturn(reqId);
    when(proj.getLot()).thenReturn(lot);
    when(proj.getBidPricePerTree()).thenReturn(null);
    return proj;
  }

  @Test
  @DisplayName("Groups planting stocks by planting unit and computes per-unit totals")
  void enrichActivityDetail_plantingWithUnits_groupsStocks() {
    OpeningActivitySpeciesDto dto = new OpeningActivitySpeciesDto(new OpeningActivityBaseDto());
    PlantingUnitEntity unit1 =
        PlantingUnitEntity.builder()
            .id(101L)
            .unitSeqNo(1)
            .plantedArea(new BigDecimal("3.5"))
            .featureArea(new BigDecimal("3.6000"))
            .build();
    PlantingUnitEntity unit2 =
        PlantingUnitEntity.builder()
            .id(102L)
            .unitSeqNo(2)
            .plantedArea(new BigDecimal("5.0"))
            .featureArea(new BigDecimal("5.1000"))
            .build();
    when(plantingUnitRepository.findActivityResultsInd(4187963L)).thenReturn(Optional.of("N"));
    when(plantingUnitRepository.findByActivityTreatmentUnitIdAndResultsIndOrderByUnitSeqNoAsc(
            4187963L, "N"))
        .thenReturn(List.of(unit1, unit2));
    List<PlantingUnitStockProjection> stocks =
        List.of(
            stock(101L, "PLI", "lodgepole pine", 100L, 10L, null, "00123"),
            stock(101L, "CW", "western redcedar", 50L, 0L, "2024DCR0001", "V1200"),
            stock(102L, "PLI", "lodgepole pine", 200L, 5L, null, "63155"));
    when(plantingRsltRepository.findPlantingUnitStocks(4187963L, "N")).thenReturn(stocks);

    OpeningActivitySpeciesDto result =
        (OpeningActivitySpeciesDto) service.enrichActivityDetail(2L, 4187963L, "PL", dto);

    assertThat(result.getPlantingUnits()).hasSize(2);
    assertThat(result.getPlantingUnits().get(0).getUnitSeqNo()).isEqualTo(1);
    assertThat(result.getPlantingUnits().get(0).getTotalPlanting()).isEqualTo(150L);
    assertThat(result.getPlantingUnits().get(0).getPlantedArea())
        .isEqualByComparingTo("3.5");
    assertThat(result.getPlantingUnits().get(0).getStocks()).hasSize(2);
    assertThat(result.getPlantingUnits().get(0).getStocks().get(0).lot()).isEqualTo("00123");
    assertThat(result.getPlantingUnits().get(0).getStocks().get(1).lot()).isEqualTo("V1200");
    assertThat(result.getPlantingUnits().get(1).getUnitSeqNo()).isEqualTo(2);
    assertThat(result.getPlantingUnits().get(1).getTotalPlanting()).isEqualTo(200L);
    assertThat(result.getPlantingUnits().get(1).getStocks()).hasSize(1);
  }

  @Test
  @DisplayName("Leaves plantingUnits unset when the activity has no Silva planting units")
  void enrichActivityDetail_legacyPlanting_leavesPlantingUnitsNull() {
    OpeningActivitySpeciesDto dto = new OpeningActivitySpeciesDto(new OpeningActivityBaseDto());
    when(plantingUnitRepository.findActivityResultsInd(55L)).thenReturn(Optional.of("Y"));
    when(plantingUnitRepository.findByActivityTreatmentUnitIdAndResultsIndOrderByUnitSeqNoAsc(
            55L, "Y"))
        .thenReturn(List.of());

    OpeningActivitySpeciesDto result =
        (OpeningActivitySpeciesDto) service.enrichActivityDetail(2L, 55L, "PL", dto);

    assertThat(result.getPlantingUnits()).isNull();
    verifyNoInteractions(plantingRsltRepository);
  }

  @Test
  @DisplayName("Ignores non-PL activities")
  void enrichActivityDetail_nonPlanting_leavesUnchanged() {
    OpeningActivitySpeciesDto dto = new OpeningActivitySpeciesDto(new OpeningActivityBaseDto());

    service.enrichActivityDetail(2L, 99L, "DS", dto);

    verifyNoInteractions(plantingUnitRepository, plantingRsltRepository);
  }

  @Test
  @DisplayName("Counts distinct species codes in totalSpecies")
  void totalSpecies_countsDistinctCodes() {
    OpeningActivitySpeciesDto dto = new OpeningActivitySpeciesDto(new OpeningActivityBaseDto());
    dto.setSpecies(
        List.of(
            new OpeningActivitySpeciesDetailsDto(
                new CodeDescriptionDto("PLI", "lodgepole pine"), 100L, 0L, false, null, "63155",
                null),
            new OpeningActivitySpeciesDetailsDto(
                new CodeDescriptionDto("PLI", "lodgepole pine"), 200L, 0L, false, null, "63155",
                null),
            new OpeningActivitySpeciesDetailsDto(
                new CodeDescriptionDto("CW", "western redcedar"), 50L, 0L, false, null, "63156",
                null),
            new OpeningActivitySpeciesDetailsDto(null, 10L, 0L, false, null, null, null)));

    assertThat(dto.getTotalSpecies()).isEqualTo(2L);
  }
}
