package ca.bc.gov.restapi.results.common.service.opening.details.impl;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.activity.*;
import ca.bc.gov.restapi.results.common.dto.comment.CommentDto;
import ca.bc.gov.restapi.results.common.dto.opening.OpeningDetailsActivitiesActivitiesDto;
import ca.bc.gov.restapi.results.common.dto.opening.OpeningDetailsActivitiesDisturbanceDto;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningActivitiesActivitiesProjection;
import ca.bc.gov.restapi.results.common.repository.ActivityTreatmentUnitRepository;
import ca.bc.gov.restapi.results.common.repository.SilvicultureCommentRepository;
import ca.bc.gov.restapi.results.common.service.ForestClientService;
import ca.bc.gov.restapi.results.common.service.opening.conversion.OpeningDetailsCommentConverter;
import ca.bc.gov.restapi.results.common.service.opening.details.OpeningDetailsActivitiesService;
import ca.bc.gov.restapi.results.common.util.PaginationUtil;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class AbstractOpeningDetailsActivitiesService
    implements OpeningDetailsActivitiesService {
  protected final ActivityTreatmentUnitRepository activityRepository;
  protected final ForestClientService forestClientService;
  protected final SilvicultureCommentRepository commentRepository;

  protected static final Map<String, String> DISTURBANCE_SORT_FIELDS =
      Map.of(
          "atuId", "ACTIVITY_TREATMENT_UNIT_ID",
          "disturbance", "DISTURBANCE_CODE",
          "variant", "SILV_SYSTEM_VARIANT_CODE",
          "system", "SILV_SYSTEM_CODE",
          "cutPhase", "SILV_CUT_PHASE_CODE",
          "disturbanceArea", "TREATMENT_AMOUNT",
          "startDate", "ATU_START_DATE",
          "endDate", "ATU_COMPLETION_DATE",
          "lastUpdate", "UPDATE_TIMESTAMP");

  protected static final Map<String, String> ACTIVITIES_SORT_FIELDS =
      Map.ofEntries(
          Map.entry("atuId", "ACTIVITY_TREATMENT_UNIT_ID"),
          Map.entry("base", "SILV_BASE_CODE"),
          Map.entry("tech", "SILV_TECHNIQUE_CODE"),
          Map.entry("method", "SILV_METHOD_CODE"),
          Map.entry("area", "TREATMENT_AMOUNT"),
          Map.entry("funding", "SILV_FUND_SRCE_CODE"),
          Map.entry("projectId", "SILVICULTURE_PROJECT_ID"),
          Map.entry("startDate", "ATU_START_DATE"),
          Map.entry("endDate", "ATU_COMPLETION_DATE"),
          Map.entry("lastUpdate", "UPDATE_TIMESTAMP"),
          Map.entry("objective1", "SILV_OBJECTIVE_CODE_1"),
          Map.entry("status", "status_code"),
          Map.entry("plannedDate", "PLANNED_DATE"));

  @Override
  public Page<OpeningDetailsActivitiesDisturbanceDto> getOpeningActivitiesDisturbances(
      Long openingId, Pageable pageable) {
    return activityRepository
        .getOpeningActivitiesDisturbanceByOpeningId(
            openingId,
            PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                PaginationUtil.resolveSort(
                    pageable.getSort(), "ACTIVITY_TU_SEQ_NO", DISTURBANCE_SORT_FIELDS)))
        .map(
            projection ->
                new OpeningDetailsActivitiesDisturbanceDto(
                    projection.getAtuId(),
                    new CodeDescriptionDto(
                        projection.getDisturbanceCode(), projection.getDisturbanceName()),
                    new CodeDescriptionDto(projection.getSystemCode(), projection.getSystemName()),
                    new CodeDescriptionDto(
                        projection.getVariantCode(), projection.getVariantName()),
                    new CodeDescriptionDto(
                        projection.getCutPhaseCode(), projection.getCutPhaseName()),
                    projection.getDisturbanceArea(),
                    projection.getLastUpdate(),
                    projection.getStartDate(),
                    projection.getEndDate(),
                    projection.getLicenseeActivityId(),
                    forestClientService
                        .getClientByNumber(projection.getDisturbanceLocationClient())
                        .orElse(null),
                    forestClientService
                        .getClientLocation(
                            projection.getDisturbanceLocationClient(),
                            projection.getDisturbanceLocationCode())
                        .orElse(null),
                    projection.getLicenceNumber(),
                    projection.getCuttingPermitId(),
                    projection.getCutBlock(),
                    List.of()))
        .map(dto -> dto.withComments(getComments(dto.atuId())));
  }

  @Override
  public Page<OpeningDetailsActivitiesActivitiesDto> getOpeningActivitiesActivities(
      Long openingId, String mainSearchTerm, Pageable pageable) {
    Page<OpeningDetailsActivitiesActivitiesDto> page =
        activityRepository
            .getOpeningActivitiesActivitiesByOpeningId(
                openingId,
                Optional.ofNullable(mainSearchTerm).map(String::toUpperCase).orElse(null),
                PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    PaginationUtil.resolveSort(
                        pageable.getSort(), "ACTIVITY_TU_SEQ_NO", activitiesSortFields())))
            .map(this::toActivitiesDto);
    return new PageImpl<>(
        addAdditionalActivityCodes(page.getContent()), page.getPageable(), page.getTotalElements());
  }

  /**
   * Maps the sortable activity properties to the database fields. Implementations whose activity
   * values are not fully held by the legacy columns override it so the sort follows the values
   * displayed.
   */
  protected Map<String, String> activitiesSortFields() {
    return ACTIVITIES_SORT_FIELDS;
  }

  private OpeningDetailsActivitiesActivitiesDto toActivitiesDto(
      OpeningActivitiesActivitiesProjection projection) {
    var objective1 =
        new CodeDescriptionDto(projection.getObjective1Code(), projection.getObjective1Name());
    var objective2 =
        new CodeDescriptionDto(projection.getObjective2Code(), projection.getObjective2Name());
    var objective3 =
        new CodeDescriptionDto(projection.getObjective3Code(), projection.getObjective3Name());
    var funding = new CodeDescriptionDto(projection.getFundingCode(), projection.getFundingName());
    return new OpeningDetailsActivitiesActivitiesDto(
        projection.getAtuId(),
        new CodeDescriptionDto(
            projection.getStatusCode(), getStatusDescription(projection.getStatusCode())),
        new CodeDescriptionDto(projection.getBaseCode(), projection.getBaseName()),
        new CodeDescriptionDto(projection.getTechCode(), projection.getTechName()),
        new CodeDescriptionDto(projection.getMethodCode(), projection.getMethodName()),
        objective1,
        objective2,
        objective3,
        projection.getArea(),
        funding,
        projection.getProjectId(),
        projection.getLastUpdate(),
        projection.getPlannedDate(),
        projection.getEndDate(),
        Stream.of(objective1, objective2, objective3).filter(code -> code.code() != null).toList(),
        Stream.of(funding).filter(code -> code.code() != null).toList());
  }

  /**
   * Hook to add objectives and funding sources stored outside the legacy activity columns. The
   * default keeps the values read from the legacy columns.
   */
  protected List<OpeningDetailsActivitiesActivitiesDto> addAdditionalActivityCodes(
      List<OpeningDetailsActivitiesActivitiesDto> activities) {
    return activities;
  }

  @Override
  public OpeningActivityBaseDto getOpeningActivitiesActivity(Long openingId, Long atuId) {

    var baseProjection = activityRepository.getOpeningActivitiesBase(openingId, atuId);
    var baseDto =
        new OpeningActivityBaseDto(
            baseProjection.getLicenseeActivityId(),
            baseProjection.getIntraAgencyNumber(),
            forestClientService.getClientByNumber(baseProjection.getActivityClient()).orElse(null),
            forestClientService
                .getClientLocation(
                    baseProjection.getActivityClient(), baseProjection.getActivityLocation())
                .orElse(null),
            baseProjection.getPlannedAmount(),
            baseProjection.getTreatedAmount(),
            baseProjection.getPlannedCost(),
            baseProjection.getActualCost(),
            baseProjection.getTotalPlanting(),
            getComments(atuId));

    OpeningActivityBaseDto detail =
        switch (baseProjection.getKind()) {
      case "DS" -> {
        var dto = new OpeningActivitySpeciesDto(baseDto);
        dto.setSpecies(
            activityRepository.getOpeningActivitySpecies(openingId, atuId).stream()
                .map(
                    projection ->
                        new OpeningActivitySpeciesDetailsDto(
                            new CodeDescriptionDto(
                                projection.getSpeciesCode(), projection.getSpeciesName()),
                            projection.getPlantedNumber(),
                            projection.getNumberBeyondTransferLimit(),
                            projection.isCbst(),
                            null,
                            projection.getLot(),
                            null))
                .toList());
        yield dto;
      }

      case "JS" -> {
        var dto = new OpeningActivityJuvenileDto(baseDto);
        dto.setTotalPlanting(null);
        activityRepository
            .getOpeningActivityJS(openingId, atuId)
            .ifPresent(
                projection -> {
                  dto.setTargetIntertreeDistance(projection.getTargetIntertreeDistance());
                  dto.setAllowableVariationDistance(projection.getAllowableVariationDistance());
                  dto.setAllowableTreePerLot(projection.getAllowableTreePerLot());
                  dto.setSpacingPerHa(projection.getSpacingPerHa());
                });
        yield dto;
      }

      case "PL" -> {
        var dto = new OpeningActivitySpeciesDto(baseDto);
        dto.setSpecies(
            activityRepository.getOpeningActivitySpecies(openingId, atuId).stream()
                .map(
                    projection ->
                        new OpeningActivitySpeciesDetailsDto(
                            new CodeDescriptionDto(
                                projection.getSpeciesCode(), projection.getSpeciesName()),
                            projection.getPlantedNumber(),
                            projection.getNumberBeyondTransferLimit(),
                            projection.isCbst(),
                            projection.getRequestId(),
                            projection.getLot(),
                            projection.getBidPricePerTree()))
                .toList());
        yield dto;
      }

      case "PR" -> {
        var dto = new OpeningActivityPruningDto(baseDto);
        dto.setTotalPlanting(null);
        activityRepository
            .getOpeningActivityPR(openingId, atuId)
            .ifPresent(
                projection -> {
                  dto.setTotalStemsPerHa(projection.getTotalStemsPerHa());
                  dto.setStemsPerHaToPrune(projection.getStemsPerHaToPrune());
                  dto.setTargetIntertreeDistance(projection.getTargetIntertreeDistance());
                  dto.setMinimumIntertreeDistance(projection.getMinimumIntertreeDistance());
                  dto.setHeightAboveGround(projection.getHeightAboveGround());
                  dto.setMinimumLiveCrown(projection.getMinimumLiveCrown());
                });
        yield dto;
      }

      case "SP" -> {
        var dto = new OpeningActivitySitePrepDto(baseDto);
        dto.setTotalPlanting(null);
        activityRepository.getOpeningActivitySP(openingId, atuId).ifPresent(dto::setTargetSpot);
        yield dto;
      }

      case "SU" -> {
        var dto = new OpeningActivitySurveyDto(baseDto);
        dto.setTotalPlanting(null);
        activityRepository
            .getOpeningActivitySU(openingId, atuId)
            .ifPresent(
                projection -> {
                  dto.setPlotsCount(projection.getPlotsCount());
                  dto.setSurveyMinPlotsPerStratum(projection.getSurveyMinPlotsPerStratum());
                });
        yield dto;
      }

      default -> {
        baseDto.setTotalPlanting(null);
        yield baseDto;
      }
    };
    return enrichActivityDetail(openingId, atuId, baseProjection.getKind(), detail);
  }

  /**
   * Hook to add activity detail data stored outside the shared legacy queries (for example,
   * Silva-only planting units). The default returns the detail unchanged.
   */
  protected OpeningActivityBaseDto enrichActivityDetail(
      Long openingId, Long atuId, String kind, OpeningActivityBaseDto detail) {
    return detail;
  }

  protected String getStatusDescription(String statusCode) {
    return switch (statusCode) {
      case "CPT" -> "Complete";
      case "PLN" -> "Planned";
      default -> "Invalid";
    };
  }

  protected List<CommentDto> getComments(Long atuId) {
    return commentRepository.getCommentById(null, atuId, null, null, null).stream()
        .map(OpeningDetailsCommentConverter.mapComments())
        .toList();
  }
}
