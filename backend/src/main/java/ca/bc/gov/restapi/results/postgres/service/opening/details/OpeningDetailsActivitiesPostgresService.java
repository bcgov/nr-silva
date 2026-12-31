package ca.bc.gov.restapi.results.postgres.service.opening.details;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityBaseDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityPlantingUnitDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDetailsDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDto;
import ca.bc.gov.restapi.results.common.dto.opening.OpeningDetailsActivitiesActivitiesDto;
import ca.bc.gov.restapi.results.common.repository.ActivityTreatmentUnitRepository;
import ca.bc.gov.restapi.results.common.repository.SilvicultureCommentRepository;
import ca.bc.gov.restapi.results.common.service.ForestClientService;
import ca.bc.gov.restapi.results.common.service.opening.details.impl.AbstractOpeningDetailsActivitiesService;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingUnitEntity;
import ca.bc.gov.restapi.results.postgres.repository.ActivityAdditionalCodeProjection;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuFundSrcePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuObjectivePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingRsltPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitStockProjection;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Slf4j
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
@Service
public class OpeningDetailsActivitiesPostgresService extends
    AbstractOpeningDetailsActivitiesService {

  private static final String COMPLETE_STATUS = "CPT";
  private static final String ACTUAL_SET = "Y";
  private static final String PLANNED_SET = "N";

  // The list query exposes these aliases with the values shown: the planned or actual column, and
  // the first child table value for activities created in Silva. Sorting by the legacy columns
  // would ignore them, and the child values are only added after the page is read.
  private static final Map<String, String> POSTGRES_ACTIVITIES_SORT_FIELDS =
      overrides(
          Map.of(
              "tech", "tech_code",
              "method", "method_code",
              "area", "area",
              "funding", "funding_sort",
              "objective1", "objective1_sort"));

  private final ActivityTuObjectivePostgresRepository objectiveRepository;
  private final ActivityTuFundSrcePostgresRepository fundSrceRepository;
  private final PlantingUnitPostgresRepository plantingUnitRepository;
  private final PlantingRsltPostgresRepository plantingRsltRepository;

  private static Map<String, String> overrides(Map<String, String> replacements) {
    Map<String, String> fields = new HashMap<>(ACTIVITIES_SORT_FIELDS);
    fields.putAll(replacements);
    return Map.copyOf(fields);
  }

  @Override
  protected Map<String, String> activitiesSortFields() {
    return POSTGRES_ACTIVITIES_SORT_FIELDS;
  }

  public OpeningDetailsActivitiesPostgresService(ActivityTreatmentUnitRepository activityRepository,
      ForestClientService forestClientService, SilvicultureCommentRepository commentRepository,
      ActivityTuObjectivePostgresRepository objectiveRepository,
      ActivityTuFundSrcePostgresRepository fundSrceRepository,
      PlantingUnitPostgresRepository plantingUnitRepository,
      PlantingRsltPostgresRepository plantingRsltRepository) {
    super(activityRepository, forestClientService, commentRepository);
    this.objectiveRepository = objectiveRepository;
    this.fundSrceRepository = fundSrceRepository;
    this.plantingUnitRepository = plantingUnitRepository;
    this.plantingRsltRepository = plantingRsltRepository;
  }

  /**
   * Loads Silva planting units for Planting (PL) activities so the read screen can group stock rows
   * by planting unit. Legacy RESULTS activities without planting units keep {@code plantingUnits}
   * unset and fall back to the flat {@code species} list.
   */
  @Override
  protected OpeningActivityBaseDto enrichActivityDetail(
      Long openingId, Long atuId, String kind, OpeningActivityBaseDto detail) {
    if (!"PL".equals(kind) || !(detail instanceof OpeningActivitySpeciesDto speciesDto)) {
      return detail;
    }
    var resultsInd = plantingUnitRepository.findActivityResultsInd(atuId);
    if (resultsInd.isEmpty()) {
      return detail;
    }
    List<PlantingUnitEntity> units =
        plantingUnitRepository.findByActivityTreatmentUnitIdAndResultsIndOrderByUnitSeqNoAsc(
            atuId, resultsInd.get());
    if (units.isEmpty()) {
      return detail;
    }
    Map<Long, List<OpeningActivitySpeciesDetailsDto>> stocksByUnit =
        plantingRsltRepository.findPlantingUnitStocks(atuId, resultsInd.get()).stream()
            .collect(
                Collectors.groupingBy(
                    PlantingUnitStockProjection::getPlantingUnitId,
                    Collectors.mapping(this::toSpeciesDetailDto, Collectors.toList())));
    speciesDto.setPlantingUnits(
        units.stream()
            .map(unit -> toPlantingUnitDto(unit, stocksByUnit.getOrDefault(unit.getId(), List.of())))
            .toList());
    return speciesDto;
  }

  private OpeningActivitySpeciesDetailsDto toSpeciesDetailDto(
      PlantingUnitStockProjection projection) {
    return new OpeningActivitySpeciesDetailsDto(
        new CodeDescriptionDto(projection.getSpeciesCode(), projection.getSpeciesName()),
        projection.getPlantedNumber(),
        projection.getNumberBeyondTransferLimit(),
        projection.isCbst(),
        projection.getRequestId(),
        projection.getLot(),
        projection.getBidPricePerTree());
  }

  private OpeningActivityPlantingUnitDto toPlantingUnitDto(
      PlantingUnitEntity unit, List<OpeningActivitySpeciesDetailsDto> stocks) {
    long totalPlanting =
        stocks.stream()
            .map(OpeningActivitySpeciesDetailsDto::plantedNumber)
            .filter(Objects::nonNull)
            .mapToLong(Long::longValue)
            .sum();
    return new OpeningActivityPlantingUnitDto(
        unit.getId(),
        unit.getUnitSeqNo(),
        unit.getPlantedArea(),
        unit.getFeatureArea(),
        totalPlanting,
        stocks);
  }

  /**
   * Activities created in Silva keep their objectives and funding sources in child tables. The
   * legacy activity columns win when they have a value, so migrated activities are untouched.
   */
  @Override
  protected List<OpeningDetailsActivitiesActivitiesDto> addAdditionalActivityCodes(
      List<OpeningDetailsActivitiesActivitiesDto> activities) {
    List<Long> withoutObjectives =
        activities.stream()
            .filter(activity -> activity.objectives().isEmpty())
            .map(OpeningDetailsActivitiesActivitiesDto::atuId)
            .toList();
    List<Long> withoutFunding =
        activities.stream()
            .filter(activity -> activity.fundingSources().isEmpty())
            .map(OpeningDetailsActivitiesActivitiesDto::atuId)
            .toList();

    Map<Long, List<ActivityAdditionalCodeProjection>> objectives =
        group(withoutObjectives, objectiveRepository::findCodesByActivityIds);
    Map<Long, List<ActivityAdditionalCodeProjection>> funding =
        group(withoutFunding, fundSrceRepository::findCodesByActivityIds);

    return activities.stream()
        .map(activity -> withObjectives(activity, objectives.get(activity.atuId())))
        .map(activity -> withFunding(activity, funding.get(activity.atuId())))
        .toList();
  }

  private Map<Long, List<ActivityAdditionalCodeProjection>> group(
      Collection<Long> activityIds,
      Function<Collection<Long>, List<ActivityAdditionalCodeProjection>> finder) {
    if (activityIds.isEmpty()) {
      return Map.of();
    }
    return finder.apply(activityIds).stream()
        .collect(
            Collectors.groupingBy(ActivityAdditionalCodeProjection::getActivityTreatmentUnitId));
  }

  private OpeningDetailsActivitiesActivitiesDto withObjectives(
      OpeningDetailsActivitiesActivitiesDto activity, List<ActivityAdditionalCodeProjection> rows) {
    List<CodeDescriptionDto> codes = codesOfActiveSet(activity, rows);
    if (codes.isEmpty()) {
      return activity;
    }
    return activity
        .withObjectives(codes)
        .withObjective1(codeAt(codes, 0))
        .withObjective2(codeAt(codes, 1))
        .withObjective3(codeAt(codes, 2));
  }

  private OpeningDetailsActivitiesActivitiesDto withFunding(
      OpeningDetailsActivitiesActivitiesDto activity, List<ActivityAdditionalCodeProjection> rows) {
    List<CodeDescriptionDto> codes = codesOfActiveSet(activity, rows);
    if (codes.isEmpty()) {
      return activity;
    }
    return activity.withFundingSources(codes).withFunding(codeAt(codes, 0));
  }

  private List<CodeDescriptionDto> codesOfActiveSet(
      OpeningDetailsActivitiesActivitiesDto activity, List<ActivityAdditionalCodeProjection> rows) {
    if (rows == null) {
      return List.of();
    }
    String resultsInd = COMPLETE_STATUS.equals(activity.status().code()) ? ACTUAL_SET : PLANNED_SET;
    return rows.stream()
        .filter(row -> resultsInd.equals(row.getResultsInd()))
        .map(row -> new CodeDescriptionDto(row.getCode(), row.getDescription()))
        .toList();
  }

  private CodeDescriptionDto codeAt(List<CodeDescriptionDto> codes, int index) {
    return index < codes.size() ? codes.get(index) : new CodeDescriptionDto(null, null);
  }
}
