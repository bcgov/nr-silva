package ca.bc.gov.restapi.results.common.configuration;

import static org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.ExternalCutBlockDetails;
import ca.bc.gov.restapi.results.common.dto.ExternalTenureSummary;
import ca.bc.gov.restapi.results.common.dto.ForestClientAutocompleteResultDto;
import ca.bc.gov.restapi.results.common.dto.ForestClientDto;
import ca.bc.gov.restapi.results.common.dto.ForestClientLocationDto;
import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.dto.StandardUnitSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.StandardUnitSearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.StockingStandardsSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.StockingStandardsSearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.activity.ActivitySearchFiltersDto;
import ca.bc.gov.restapi.results.common.dto.activity.ActivitySearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.activity.DisturbanceSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.activity.DisturbanceSearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityBaseDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityJuvenileDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityPruningDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySitePrepDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivityPlantingUnitDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDetailsDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySpeciesDto;
import ca.bc.gov.restapi.results.common.dto.activity.OpeningActivitySurveyDto;
import ca.bc.gov.restapi.results.common.dto.comment.CommentDto;
import ca.bc.gov.restapi.results.common.dto.comment.CommentSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.comment.CommentSearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.cover.ForestCoverSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.cover.ForestCoverSearchResponseDto;
import ca.bc.gov.restapi.results.common.dto.opening.*;
import ca.bc.gov.restapi.results.common.dto.stockingstandards.StockingStandardsCommentSearchFilterDto;
import ca.bc.gov.restapi.results.common.dto.stockingstandards.StockingStandardsCommentSearchResponseDto;
import ca.bc.gov.restapi.results.common.enums.AuditActionCodeEnum;
import ca.bc.gov.restapi.results.common.enums.ForestClientStatusEnum;
import ca.bc.gov.restapi.results.common.enums.ForestClientTypeEnum;
import ca.bc.gov.restapi.results.common.enums.OpeningCategoryEnum;
import ca.bc.gov.restapi.results.common.enums.OpeningStatusEnum;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.enums.YesNoEnum;
import ca.bc.gov.restapi.results.common.exception.ExternalServiceErrorCode;
import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivityBaseProjection;
import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivityJuvenileProjection;
import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivityPruningProjection;
import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivitySpeciesProjection;
import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivitySurveyProjection;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitStockProjection;
import ca.bc.gov.restapi.results.common.projection.comment.CommentProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningActivitiesActivitiesProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningActivitiesDisturbanceProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningStockingDetailsProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningStockingLayerProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningStockingSpeciesProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningTenureProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningTombstoneOverviewMilestoneProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningTombstoneOverviewOpeningProjection;
import ca.bc.gov.restapi.results.common.projection.opening.OpeningTombstoneProjection;
import ca.bc.gov.restapi.results.oracle.entity.ClientAcronymEntity;
import ca.bc.gov.restapi.results.oracle.entity.CutBlockOpenAdminEntity;
import ca.bc.gov.restapi.results.oracle.entity.OrgUnitEntity;
import ca.bc.gov.restapi.results.oracle.entity.ResultsElectronicSubmissionEntity;
import ca.bc.gov.restapi.results.oracle.entity.code.OpenCategoryCodeOracleEntity;
import ca.bc.gov.restapi.results.oracle.entity.code.OpeningStatusCodeOracleEntity;
import ca.bc.gov.restapi.results.oracle.entity.opening.OpeningAttachmentEntity;
import ca.bc.gov.restapi.results.oracle.entity.opening.OpeningEntity;
import ca.bc.gov.restapi.results.postgres.dto.ActivitySpatialUploadResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.BecDataDto;
import ca.bc.gov.restapi.results.postgres.dto.BecDuplicateConflictDto;
import ca.bc.gov.restapi.results.postgres.dto.BecValidationErrorDto;
import ca.bc.gov.restapi.results.postgres.dto.BecValidationResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.BecValidationResultDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateOpeningRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateOpeningResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateStockingStandardRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateStockingStandardResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.DashboardFiltersDto;
import ca.bc.gov.restapi.results.postgres.dto.DuplicateConflictDto;
import ca.bc.gov.restapi.results.postgres.dto.ExtractedGeoDataDto;
import ca.bc.gov.restapi.results.postgres.dto.MapsheetDto;
import ca.bc.gov.restapi.results.postgres.dto.MyRecentActionsRequestsDto;
import ca.bc.gov.restapi.results.postgres.dto.OpeningsPerYearDto;
import ca.bc.gov.restapi.results.postgres.dto.SparLotDto;
import ca.bc.gov.restapi.results.postgres.dto.SparRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.SpeciesDuplicateConflictDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingLayerDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingSpeciesDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingSpeciesLayerValidationRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingSpeciesLayerValidationResultDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingSpeciesValidationResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.StockingSpeciesValidationResultDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureRemovalValidationResultDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureUpdateItemDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureUpdateValidationResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureValidationResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.TenureValidationResultDto;
import ca.bc.gov.restapi.results.postgres.dto.UserRecentOpeningDto;
import ca.bc.gov.restapi.results.postgres.entity.UserOpeningEntity;
import ca.bc.gov.restapi.results.postgres.entity.UserOpeningEntityId;
import ca.bc.gov.restapi.results.postgres.entity.UserRecentOpeningEntity;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.enums.BecValidationErrorCode;
import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import ca.bc.gov.restapi.results.postgres.enums.SpeciesValidationErrorCode;
import ca.bc.gov.restapi.results.postgres.enums.StockingLayerType;
import ca.bc.gov.restapi.results.postgres.enums.StockingSpeciesType;
import ca.bc.gov.restapi.results.postgres.enums.StockingStandardAuthorityType;
import ca.bc.gov.restapi.results.postgres.enums.StockingType;
import ca.bc.gov.restapi.results.postgres.enums.TenureValidationErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.geojson.Crs;
import org.geojson.Feature;
import org.geojson.FeatureCollection;
import org.geojson.GeoJsonObject;
import org.geojson.GeoJsonObjectVisitor.Adapter;
import org.geojson.Geometry;
import org.geojson.GeometryCollection;
import org.geojson.LineString;
import org.geojson.LngLatAlt;
import org.geojson.MultiLineString;
import org.geojson.MultiPoint;
import org.geojson.MultiPolygon;
import org.geojson.Point;
import org.geojson.Polygon;
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

@Configuration
@RegisterReflectionForBinding({
  ForestClientAutocompleteResultDto.class,
  ForestClientDto.class,
  ForestClientLocationDto.class,
  ForestClientStatusEnum.class,
  ForestClientTypeEnum.class,
  YesNoEnum.class,
  CodeDescriptionDto.class,
  OpeningSearchExactFiltersDto.class,
  OpeningSearchResponseDto.class,
  OpeningTombstoneDto.class,
  ClientAcronymEntity.class,
  CutBlockOpenAdminEntity.class,
  OpenCategoryCodeOracleEntity.class,
  OpeningAttachmentEntity.class,
  OpeningEntity.class,
  OrgUnitEntity.class,
  ResultsElectronicSubmissionEntity.class,
  AuditActionCodeEnum.class,
  DashboardFiltersDto.class,
  MyRecentActionsRequestsDto.class,
  OpeningsPerYearDto.class,
  UserRecentOpeningDto.class,
  UserOpeningEntity.class,
  UserOpeningEntityId.class,
  UserRecentOpeningEntity.class,
  FeatureCollection.class,
  Feature.class,
  Polygon.class,
  MultiPolygon.class,
  Point.class,
  MultiPoint.class,
  LineString.class,
  MultiLineString.class,
  LngLatAlt.class,
  Geometry.class,
  GeometryCollection.class,
  GeoJsonObject.class,
  Crs.class,
  Adapter.class,
  OpeningActivitiesActivitiesProjection.class,
  OpeningActivitiesDisturbanceProjection.class,
  OpeningStockingDetailsProjection.class,
  OpeningStockingLayerProjection.class,
  OpeningStockingSpeciesProjection.class,
  OpeningTenureProjection.class,
  OpeningTombstoneOverviewMilestoneProjection.class,
  OpeningTombstoneOverviewOpeningProjection.class,
  OpeningTombstoneProjection.class,
  CommentProjection.class,
  OpeningActivityBaseProjection.class,
  OpeningActivityJuvenileProjection.class,
  OpeningActivityPruningProjection.class,
  OpeningActivitySpeciesProjection.class,
  OpeningActivitySurveyProjection.class,
  PlantingUnitStockProjection.class,
  OpeningDetailsActivitiesActivitiesDto.class,
  OpeningDetailsActivitiesDisturbanceDto.class,
  OpeningDetailsBecDto.class,
  OpeningDetailsOverviewDto.class,
  OpeningDetailsOverviewMilestoneDto.class,
  OpeningDetailsOverviewOpeningDto.class,
  OpeningDetailsStockingDetailsDto.class,
  OpeningDetailsStockingDto.class,
  OpeningDetailsStockingLayerDto.class,
  OpeningDetailsStockingSpeciesDto.class,
  OpeningDetailsTenureDto.class,
  OpeningDetailsTenuresDto.class,
  OpeningDetailsTombstoneDto.class,
  OpeningDetailsTombstoneOverviewDto.class,
  OpeningSearchResponseDto.class,
  OpeningTombstoneDto.class,
  CommentDto.class,
  OpeningActivityBaseDto.class,
  OpeningActivityJuvenileDto.class,
  OpeningActivityPruningDto.class,
  OpeningActivitySitePrepDto.class,
  OpeningActivityPlantingUnitDto.class,
  OpeningActivitySpeciesDetailsDto.class,
  OpeningActivitySpeciesDto.class,
  OpeningActivitySurveyDto.class,
  OpeningCategoryEnum.class,
  OpeningStatusEnum.class,
  OpenCategoryCodeOracleEntity.class,
  OpeningStatusCodeOracleEntity.class,
  ActivitySearchFiltersDto.class,
  ActivitySearchResponseDto.class,
  DisturbanceSearchFilterDto.class,
  DisturbanceSearchResponseDto.class,
  ForestCoverSearchFilterDto.class,
  ForestCoverSearchResponseDto.class,
  StandardUnitSearchFilterDto.class,
  StandardUnitSearchResponseDto.class,
  CommentSearchFilterDto.class,
  CommentSearchResponseDto.class,
  StockingStandardsSearchFilterDto.class,
  StockingStandardsSearchResponseDto.class,
  StockingStandardsCommentSearchFilterDto.class,
  StockingStandardsCommentSearchResponseDto.class,
  CreateActivityRequestDto.class,
  CreateActivityResponseDto.class,
  CreatePlantingUnitDto.class,
  CreatePlantingStockDto.class,
  PlantingStockIdentificationMethod.class,
  ActivitySpatialUploadResponseDto.class,
  ActivityStatus.class,
  CreateOpeningRequestDto.class,
  CreateOpeningResponseDto.class,
  ExtractedGeoDataDto.class,
  MapsheetDto.class,
  TenureRequestDto.class,
  TenureDto.class,
  TenureValidationResultDto.class,
  DuplicateConflictDto.class,
  TenureValidationResponseDto.class,
  TenureValidationErrorCode.class,
  ExternalCutBlockDetails.class,
  ExternalTenureSummary.class,
  ExternalServiceErrorCode.class,
  SeedlotDetails.class,
  SparRequestSummary.class,
  SparLotType.class,
  SparLotDto.class,
  SparRequestDto.class,
  TenureUpdateItemDto.class,
  TenureUpdateValidationResponseDto.class,
  TenureRemovalValidationResultDto.class,
  CreateStockingStandardRequestDto.class,
  CreateStockingStandardResponseDto.class,
  BecDataDto.class,
  BecValidationResultDto.class,
  BecDuplicateConflictDto.class,
  BecValidationErrorDto.class,
  BecValidationResponseDto.class,
  BecValidationErrorCode.class,
  StockingSpeciesDto.class,
  StockingSpeciesLayerValidationRequestDto.class,
  StockingSpeciesValidationResultDto.class,
  StockingSpeciesLayerValidationResultDto.class,
  SpeciesDuplicateConflictDto.class,
  StockingSpeciesValidationResponseDto.class,
  SpeciesValidationErrorCode.class,
  StockingLayerDto.class,
  StockingStandardAuthorityType.class,
  StockingSpeciesType.class,
  StockingType.class,
  StockingLayerType.class
})
@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)
public class SilvaGlobalConfiguration {

  @Bean
  public ObjectMapper objectMapper(Jackson2ObjectMapperBuilder builder) {
    return builder.build();
  }
}
