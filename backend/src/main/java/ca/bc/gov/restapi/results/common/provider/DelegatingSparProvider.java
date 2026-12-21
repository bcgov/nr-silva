package ca.bc.gov.restapi.results.common.provider;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Primary {@link SparProvider} router that delegates calls to the configured adapter ({@code
 * oracle}, {@code mock}, or future {@code api}) at runtime.
 *
 * <p>Reads {@code silva.integrations.spar.provider} (configured in {@code application.yml} to
 * default to {@code mock}) via {@link DelegatingProviderRouter}.
 */
@Component
@Primary
public class DelegatingSparProvider extends AbstractDelegatingProvider<SparProvider>
    implements SparProvider {

  private static final String DOMAIN = "spar";

  /**
   * Creates a {@link DelegatingSparProvider} backed by all registered {@link SparProvider} adapter
   * beans.
   *
   * @param adapters candidate {@link SparProvider} beans indexed by Spring bean name
   * @param environment Spring environment used to resolve {@code silva.integrations.spar.provider}
   */
  public DelegatingSparProvider(Map<String, SparProvider> adapters, Environment environment) {
    super(DOMAIN, adapters, environment);
  }

  @Override
  public Optional<SeedlotDetails> findLot(SparLotType lotType, String lotNumber) {
    return getDelegate().findLot(lotType, lotNumber);
  }

  @Override
  public Optional<SparRequestSummary> findRequest(
      int sowingYear, String orgUnitCode, int requestSequence, String itemId) {
    return getDelegate().findRequest(sowingYear, orgUnitCode, requestSequence, itemId);
  }
}
