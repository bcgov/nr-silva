package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.entity.GenericCodeEntity;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.provider.SparProvider;
import ca.bc.gov.restapi.results.postgres.repository.SilvTreeSpeciesCodePostgresRepository;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Resolves the seedlot, veg lot or SPAR sowing request of a planting stock and the species it
 * gives, with the same rules as RESULTS (Results317MntActRsltsForm and
 * RESULTS_PLANTING_RSLT.VALIDATE_SEEDLOT_AND_REQUEST):
 *
 * <ul>
 *   <li>A numeric lot number is a seedlot, left-padded with zeros to 5 characters (123 is 00123).
 *   <li>A lot number starting with V is a veg lot, right-padded with zeros to 5 characters (V12 is
 *       V1200).
 *   <li>A request ID is the sowing year, the org unit code, the request number and an optional
 *       item, which defaults to A (2006DCR0001A).
 * </ul>
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class PlantingLotService {

  private static final int LOT_NUMBER_LENGTH = 5;
  private static final String DEFAULT_ITEM_ID = "A";
  private static final Pattern SEEDLOT_NUMBER = Pattern.compile("\\d{1,5}");
  private static final Pattern VEG_LOT_ID = Pattern.compile("V[A-Z0-9]{0,4}");
  private static final Pattern REQUEST_ID =
      Pattern.compile("(\\d{4})([A-Z0-9]{3})(\\d{4})([A-Z])?");

  private final SparProvider sparProvider;
  private final SilvTreeSpeciesCodePostgresRepository speciesRepository;

  /**
   * A lot resolved in SPAR, with its species in Silva.
   *
   * @param lotNumber the normalized seedlot number or veg lot ID
   * @param lotType whether the lot is a seedlot or a veg lot
   * @param speciesCode the species of the lot
   * @param speciesDescription the description of the species
   * @param requestId the normalized request ID, when resolved from a request
   * @param requestSkey the SPAR key of the request, when resolved from a request
   * @param itemId the item of the request, when resolved from a request
   */
  public record ResolvedLot(
      String lotNumber,
      SparLotType lotType,
      String speciesCode,
      String speciesDescription,
      String requestId,
      Long requestSkey,
      String itemId) {}

  /**
   * Outcome of a lookup: the resolved lot, or why it could not be resolved.
   *
   * @param lot the resolved lot, or null when it could not be resolved
   * @param errorStatus 400 when the input or the lot is not valid, 404 when SPAR has no match
   * @param error why the lot could not be resolved
   */
  public record LookupResult(ResolvedLot lot, HttpStatus errorStatus, String error) {

    static LookupResult found(ResolvedLot lot) {
      return new LookupResult(lot, null, null);
    }

    static LookupResult invalid(String error) {
      return new LookupResult(null, HttpStatus.BAD_REQUEST, error);
    }

    static LookupResult notFound(String error) {
      return new LookupResult(null, HttpStatus.NOT_FOUND, error);
    }

    /** Returns true when the lot was resolved. */
    public boolean isFound() {
      return lot != null;
    }

    /**
     * Returns the resolved lot.
     *
     * @throws ResponseStatusException with the error status when the lot was not resolved
     */
    public ResolvedLot orElseThrow() {
      if (lot == null) {
        throw new ResponseStatusException(errorStatus, error);
      }
      return lot;
    }
  }

  /**
   * Finds a seedlot or veg lot in SPAR.
   *
   * @param rawLotNumber the lot number as entered
   * @return the lot with its species, or why it could not be resolved
   */
  public LookupResult findLot(String rawLotNumber) {
    String input = normalizeInput(rawLotNumber);
    if (input == null) {
      return LookupResult.invalid("must not be blank");
    }
    SparLotType lotType;
    String lotNumber;
    if (SEEDLOT_NUMBER.matcher(input).matches()) {
      lotType = SparLotType.SEEDLOT;
      lotNumber = StringUtils.leftPad(input, LOT_NUMBER_LENGTH, '0');
    } else if (VEG_LOT_ID.matcher(input).matches()) {
      lotType = SparLotType.VEG_LOT;
      lotNumber = StringUtils.rightPad(input, LOT_NUMBER_LENGTH, '0');
    } else {
      return LookupResult.invalid(
          "'"
              + rawLotNumber.trim()
              + "' is not a valid lot number, expected a seedlot number of up to 5 digits or a"
              + " veg lot ID starting with V");
    }
    Optional<SeedlotDetails> lot = sparProvider.findLot(lotType, lotNumber);
    String label = describe(lotType, lotNumber);
    if (lot.isEmpty()) {
      return LookupResult.notFound(label + " was not found in SPAR");
    }
    return withSpecies(label, lot.get().vegetationCode(), lotNumber, lotType, null, null, null);
  }

  /**
   * Finds an item of a SPAR sowing request and the lot it is grown from.
   *
   * @param rawRequestId the request ID as entered, e.g. 2006DCR0001A
   * @return the lot of the request with its species, or why it could not be resolved
   */
  public LookupResult findRequest(String rawRequestId) {
    String input = normalizeInput(rawRequestId);
    if (input == null) {
      return LookupResult.invalid("must not be blank");
    }
    Matcher matcher = REQUEST_ID.matcher(input);
    if (!matcher.matches()) {
      return LookupResult.invalid(
          "'"
              + rawRequestId.trim()
              + "' is not a valid request ID, expected the sowing year, the org unit code, the"
              + " request number and an optional item, e.g. 2006DCR0001A");
    }
    int sowingYear = Integer.parseInt(matcher.group(1));
    String orgUnitCode = matcher.group(2);
    int requestSequence = Integer.parseInt(matcher.group(3));
    String itemId = matcher.group(4) == null ? DEFAULT_ITEM_ID : matcher.group(4);
    String requestId = matcher.group(1) + orgUnitCode + matcher.group(3) + itemId;

    Optional<SparRequestSummary> found =
        sparProvider.findRequest(sowingYear, orgUnitCode, requestSequence, itemId);
    String label = "request " + requestId;
    if (found.isEmpty()) {
      return LookupResult.notFound(label + " was not found in SPAR");
    }
    SparRequestSummary request = found.get();
    if (request.seedlotNumber() == null && request.vegLotId() == null) {
      return LookupResult.invalid(label + " has no seedlot or veg lot in SPAR");
    }
    boolean seedlot = request.seedlotNumber() != null;
    return withSpecies(
        label,
        request.vegetationCode(),
        seedlot ? request.seedlotNumber() : request.vegLotId(),
        seedlot ? SparLotType.SEEDLOT : SparLotType.VEG_LOT,
        requestId,
        request.requestSkey(),
        request.itemId());
  }

  // planting_rslt.silv_tree_species_code references silv_tree_species_code
  private LookupResult withSpecies(
      String label,
      String vegetationCode,
      String lotNumber,
      SparLotType lotType,
      String requestId,
      Long requestSkey,
      String itemId) {
    if (StringUtils.isBlank(vegetationCode)) {
      return LookupResult.invalid(label + " has no species in SPAR");
    }
    Optional<String> description =
        speciesRepository.findById(vegetationCode).map(GenericCodeEntity::getDescription);
    if (description.isEmpty()) {
      return LookupResult.invalid(
          "species '" + vegetationCode + "' of " + label + " is not a valid tree species");
    }
    return LookupResult.found(
        new ResolvedLot(
            lotNumber,
            lotType,
            vegetationCode,
            description.get(),
            requestId,
            requestSkey,
            itemId));
  }

  private static String describe(SparLotType lotType, String lotNumber) {
    return (lotType == SparLotType.VEG_LOT ? "veg lot " : "seedlot ") + lotNumber;
  }

  private static String normalizeInput(String raw) {
    return StringUtils.isBlank(raw) ? null : raw.trim().toUpperCase(Locale.ROOT);
  }
}
