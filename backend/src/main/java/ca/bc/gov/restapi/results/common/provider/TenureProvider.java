package ca.bc.gov.restapi.results.common.provider;

import ca.bc.gov.restapi.results.common.dto.ExternalCutBlockDetails;
import ca.bc.gov.restapi.results.common.dto.ExternalTenureSummary;
import java.util.Optional;
import java.util.Set;

/**
 * Functional port for retrieving and validating external tenure and cut block data.
 *
 * <p>Implementations translate external data sources (Oracle DB, REST API, or Mock fixtures) into
 * clean Silva domain records.
 */
public interface TenureProvider {

  /**
   * Validates cut block existence and licensee authorization against the external authority.
   *
   * @param forestFileId tenure file ID (e.g. TFL001)
   * @param cuttingPermitId cutting permit (may be null)
   * @param cutBlockId cut block ID
   * @param clientNumber client number claiming licensee rights
   * @return external cut block verification details
   */
  ExternalCutBlockDetails verifyCutBlock(
      String forestFileId,
      String cuttingPermitId,
      String cutBlockId,
      String clientNumber);

  /**
   * Retrieves summary tenure details for a cut block.
   *
   * @param forestFileId tenure file ID
   * @param cuttingPermitId cutting permit (may be null)
   * @param cutBlockId cut block ID
   * @return optional containing the tenure summary if found, or empty if not found
   */
  Optional<ExternalTenureSummary> getTenureSummary(
      String forestFileId,
      String cuttingPermitId,
      String cutBlockId);

  /**
   * Returns all client numbers authorized for the cut block under the legacy RESULTS {@code R > O >
   * A} priority hierarchy (responsibility holders on the cut block; if none, obligation holders; if
   * none, licensees on the forest file).
   *
   * @param forestFileId tenure file ID
   * @param cuttingPermitId cutting permit (may be null)
   * @param cutBlockId cut block ID
   * @return client numbers at the winning priority tier, empty set when the cut block exists with
   *     no authorized clients, or {@link Optional#empty()} when the cut block is not found
   */
  Optional<Set<String>> findAuthorizedClientNumbers(
      String forestFileId, String cuttingPermitId, String cutBlockId);
}

