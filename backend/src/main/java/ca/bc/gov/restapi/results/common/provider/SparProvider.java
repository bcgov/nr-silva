package ca.bc.gov.restapi.results.common.provider;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import java.util.Optional;

/**
 * Functional port for reading seedlots, veg lots and sowing requests from the Seed Planning and
 * Registry System (SPAR).
 *
 * <p>Implementations translate external data sources (Oracle DB, REST API, or Mock fixtures) into
 * clean Silva domain records. Inputs are already normalized by the caller.
 */
public interface SparProvider {

  /**
   * Finds a registered lot.
   *
   * @param lotType whether to look for a seedlot or a veg lot
   * @param lotNumber the seedlot number or veg lot ID, 5 characters
   * @return the lot, or empty when SPAR has no such lot
   */
  Optional<SeedlotDetails> findLot(SparLotType lotType, String lotNumber);

  /**
   * Finds an item of a sowing request, identified the same way as a request ID such as {@code
   * 2006DCR0001A}.
   *
   * @param sowingYear the sowing year (2006)
   * @param orgUnitCode the code of the org unit that made the request (DCR)
   * @param requestSequence the sequence number of the request (1)
   * @param itemId the item of the request (A)
   * @return the request item, or empty when SPAR has no such request item
   */
  Optional<SparRequestSummary> findRequest(
      int sowingYear, String orgUnitCode, int requestSequence, String itemId);
}
