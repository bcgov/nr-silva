package ca.bc.gov.restapi.results.common.provider.mock;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.provider.SparProvider;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Offline mock adapter implementing {@link SparProvider} for local development and tests.
 *
 * <p>Fixtures reuse seedlots, sowing requests and species found in the PostgreSQL dev seed data:
 *
 * <ul>
 *   <li>Seedlots: 45014 (CW), 60641 (FDC), 61076 (FDC), 61101 (CW), 63121 (SX), 63136 (SX), 63155
 *       (PLI), 63599 (PLI)
 *   <li>Veg lots: V0001 (ACT), V0002 (AC)
 *   <li>Requests: 2010DCR0001A (seedlot 63155), 2010DCR0002A (seedlot 63121), 2011DCR0003A (veg lot
 *       V0001)
 * </ul>
 *
 * <p>Anything else is not found.
 */
@Component("mockSparAdapter")
public class MockSparAdapter implements SparProvider {

  private static final String ORG_UNIT_DCR = "DCR";
  private static final String ITEM_A = "A";

  private static final List<SeedlotDetails> LOTS =
      List.of(
          new SeedlotDetails("45014", SparLotType.SEEDLOT, "CW"),
          new SeedlotDetails("60641", SparLotType.SEEDLOT, "FDC"),
          new SeedlotDetails("61076", SparLotType.SEEDLOT, "FDC"),
          new SeedlotDetails("61101", SparLotType.SEEDLOT, "CW"),
          new SeedlotDetails("63121", SparLotType.SEEDLOT, "SX"),
          new SeedlotDetails("63136", SparLotType.SEEDLOT, "SX"),
          new SeedlotDetails("63155", SparLotType.SEEDLOT, "PLI"),
          new SeedlotDetails("63599", SparLotType.SEEDLOT, "PLI"),
          new SeedlotDetails("V0001", SparLotType.VEG_LOT, "ACT"),
          new SeedlotDetails("V0002", SparLotType.VEG_LOT, "AC"));

  private static final Map<String, SparRequestSummary> REQUESTS =
      Map.of(
          requestKey(2010, ORG_UNIT_DCR, 1, ITEM_A),
          new SparRequestSummary(266432L, ITEM_A, "63155", null, "PLI"),
          requestKey(2010, ORG_UNIT_DCR, 2, ITEM_A),
          new SparRequestSummary(266434L, ITEM_A, "63121", null, "SX"),
          requestKey(2011, ORG_UNIT_DCR, 3, ITEM_A),
          new SparRequestSummary(300003L, ITEM_A, null, "V0001", "ACT"));

  private final Map<String, SeedlotDetails> lotsByKey =
      LOTS.stream()
          .collect(
              Collectors.toUnmodifiableMap(
                  lot -> lotKey(lot.lotType(), lot.lotNumber()), Function.identity()));

  @Override
  public Optional<SeedlotDetails> findLot(SparLotType lotType, String lotNumber) {
    if (lotType == null || lotNumber == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(lotsByKey.get(lotKey(lotType, lotNumber)));
  }

  @Override
  public Optional<SparRequestSummary> findRequest(
      int sowingYear, String orgUnitCode, int requestSequence, String itemId) {
    if (orgUnitCode == null || itemId == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(
        REQUESTS.get(requestKey(sowingYear, orgUnitCode, requestSequence, itemId)));
  }

  private static String lotKey(SparLotType lotType, String lotNumber) {
    return lotType + ":" + lotNumber.trim().toUpperCase(Locale.ROOT);
  }

  private static String requestKey(
      int sowingYear, String orgUnitCode, int requestSequence, String itemId) {
    return String.format(
        Locale.ROOT,
        "%04d%s%04d%s",
        sowingYear,
        orgUnitCode.trim().toUpperCase(Locale.ROOT),
        requestSequence,
        itemId.trim().toUpperCase(Locale.ROOT));
  }
}
