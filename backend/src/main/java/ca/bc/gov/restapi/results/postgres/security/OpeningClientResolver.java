package ca.bc.gov.restapi.results.postgres.security;

import ca.bc.gov.restapi.results.common.provider.TenureProvider;
import ca.bc.gov.restapi.results.postgres.entity.CutBlockOpenAdminEntity;
import ca.bc.gov.restapi.results.postgres.repository.CutBlockClientPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.CutBlockOpenAdminPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ForestFileClientPostgresRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Finds the clients that have access to an opening, following the legacy RESULTS tombstone rule for
 * the cut block of the opening's primary tenure: its responsibility (R) holders; if none, its
 * obligation (O) holders; if none, the licensees (A) of its forest file.
 *
 * <p>Resolves through {@link TenureProvider} first so openings created against external or mock
 * tenures authorize consistently with opening creation, then falls back to local PostgreSQL client
 * tables when the provider has no match (for example seeded dev openings not present in mock
 * fixtures).
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class OpeningClientResolver {

  private static final String PRIMARY_INDICATOR = "Y";

  private final CutBlockOpenAdminPostgresRepository cboaRepository;
  private final TenureProvider tenureProvider;
  private final CutBlockClientPostgresRepository cutBlockClientRepository;
  private final ForestFileClientPostgresRepository forestFileClientRepository;

  /**
   * Returns the client numbers with access to the opening.
   *
   * @param openingId the opening
   * @return the client numbers; empty when the opening has none
   */
  public Set<String> clientNumbersOf(Long openingId) {
    Optional<CutBlockOpenAdminEntity> primaryTenure =
        cboaRepository.findFirstByOpeningIdAndOpeningPrimeLicenceInd(openingId, PRIMARY_INDICATOR);
    if (primaryTenure.isEmpty()) {
      return Set.of();
    }

    CutBlockOpenAdminEntity cboa = primaryTenure.get();
    Optional<Set<String>> providerClients =
        tenureProvider.findAuthorizedClientNumbers(
            cboa.getForestFileId(), cboa.getCuttingPermitId(), cboa.getCutBlockId());
    if (providerClients.isPresent()) {
      return providerClients.get();
    }

    return localClientNumbersOf(openingId);
  }

  private Set<String> localClientNumbersOf(Long openingId) {
    List<String> responsibility =
        cutBlockClientRepository.findClientNumbersByOpeningIdAndType(openingId, "R");
    if (!responsibility.isEmpty()) {
      return new TreeSet<>(responsibility);
    }
    List<String> obligation =
        cutBlockClientRepository.findClientNumbersByOpeningIdAndType(openingId, "O");
    if (!obligation.isEmpty()) {
      return new TreeSet<>(obligation);
    }
    return new TreeSet<>(
        forestFileClientRepository.findLicenseeClientNumbersByOpeningId(openingId));
  }
}
