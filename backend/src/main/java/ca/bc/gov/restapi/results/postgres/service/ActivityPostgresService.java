package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.activity.ActivitySearchResponseDto;
import ca.bc.gov.restapi.results.common.service.ForestClientService;
import ca.bc.gov.restapi.results.common.service.impl.AbstractActivityService;
import ca.bc.gov.restapi.results.postgres.repository.ActivityAdditionalCodeProjection;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTreatmentUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuFundSrcePostgresRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class ActivityPostgresService extends AbstractActivityService {

  private static final String ACTUAL_SET = "Y";
  private static final String PLANNED_SET = "N";

  private final ActivityTuFundSrcePostgresRepository fundSrceRepository;

  public ActivityPostgresService(
      ActivityTreatmentUnitPostgresRepository activityTreatmentUnitRepository,
      ForestClientService forestClientService,
      ActivityTuFundSrcePostgresRepository fundSrceRepository) {
    super(activityTreatmentUnitRepository, forestClientService);
    this.fundSrceRepository = fundSrceRepository;
  }

  /**
   * Activities created in Silva keep their funding sources in a child table. The search query
   * already returns the first one, unless the legacy column has a value, which then wins; the
   * child list is only used when the search returned its first entry.
   */
  @Override
  protected List<ActivitySearchResponseDto> addAdditionalFundingSources(
      List<ActivitySearchResponseDto> activities) {
    if (activities.isEmpty()) {
      return activities;
    }
    Map<Long, List<ActivityAdditionalCodeProjection>> rowsByActivity =
        fundSrceRepository
            .findCodesByActivityIds(
                activities.stream().map(ActivitySearchResponseDto::activityId).toList())
            .stream()
            .collect(
                Collectors.groupingBy(ActivityAdditionalCodeProjection::getActivityTreatmentUnitId));

    return activities.stream()
        .map(activity -> withFundingSources(activity, rowsByActivity.get(activity.activityId())))
        .toList();
  }

  private ActivitySearchResponseDto withFundingSources(
      ActivitySearchResponseDto activity, List<ActivityAdditionalCodeProjection> rows) {
    if (rows == null || activity.fundingSource() == null) {
      return activity;
    }
    String resultsInd = activity.isComplete() ? ACTUAL_SET : PLANNED_SET;
    List<CodeDescriptionDto> codes =
        rows.stream()
            .filter(row -> resultsInd.equals(row.getResultsInd()))
            .map(row -> new CodeDescriptionDto(row.getCode(), row.getDescription()))
            .toList();
    if (codes.isEmpty() || !Objects.equals(codes.get(0).code(), activity.fundingSource().code())) {
      return activity;
    }
    return activity.withFundingSources(codes);
  }
}
