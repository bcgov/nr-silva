package ca.bc.gov.restapi.results.postgres.security;

import ca.bc.gov.restapi.results.postgres.repository.CutBlockClientPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ForestFileClientPostgresRepository;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Finds the clients that have access to an opening, following the RESULTS tombstone rule for the
 * cut block of the opening's primary tenure: its responsibility (R) holders; if none, its
 * obligation (O) holders; if none, the licensees (A) of its forest file.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class OpeningClientResolver {

  private final CutBlockClientPostgresRepository cutBlockClientRepository;
  private final ForestFileClientPostgresRepository forestFileClientRepository;

  /**
   * Returns the client numbers with access to the opening.
   *
   * @param openingId the opening
   * @return the client numbers; empty when the opening has none
   */
  public Set<String> clientNumbersOf(Long openingId) {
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
