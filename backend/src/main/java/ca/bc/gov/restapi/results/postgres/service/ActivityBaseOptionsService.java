package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.common.util.DateUtil;
import ca.bc.gov.restapi.results.postgres.dto.ActivityBaseOptionsDto;
import ca.bc.gov.restapi.results.postgres.repository.ActivityCodeXrefPostgresRepository;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Lists the codes currently in effect that can be used with an activity base. */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class ActivityBaseOptionsService {

  private final ActivityCodeXrefPostgresRepository xrefRepository;

  /**
   * Returns the technique and method combinations, objectives and funding sources of the base.
   * Unknown bases have no options.
   *
   * @param baseCode the base code
   * @return the options in effect today
   */
  public ActivityBaseOptionsDto getOptions(String baseCode) {
    LocalDate today = DateUtil.todayInVancouver();
    return new ActivityBaseOptionsDto(
        xrefRepository.findTechniqueMethodsInEffect(baseCode, today),
        xrefRepository.findObjectivesInEffect(baseCode, today),
        xrefRepository.findFundingSourcesInEffect(baseCode, today));
  }
}
