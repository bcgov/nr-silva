package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.LookupResult;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.ResolvedLot;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Validates the planting units and stocks of a create-activity request. Errors use the same {@code
 * "<field>: <message>"} format as {@link CreateActivityValidationService}.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class PlantingValidationService {

  /** The Planting activity base, the only one with planting units. */
  public static final String PLANTING_BASE_CODE = "PL";

  // Planting activities that do not plant trees, see is_plant_stock_mandatory in RESULTS
  private static final Set<String> NON_PLANTING_TECHNIQUES = Set.of("CG", "SE");
  private static final Set<String> NON_PLANTING_METHODS = Set.of("BAGS", "LAYOT", "VEXAR");

  private static final String PLANTING_UNITS = "plantingUnits";
  private static final String UNIT_FILES = "unitFiles";
  private static final String NUMBER_PLANTED = ".numberPlanted";
  private static final String SEEDLOT_NUMBER = ".seedlotNumber";
  private static final String REQUEST_ID = ".requestId";

  private final PlantingLotService lotService;

  /**
   * Checks the planting units, stocks and unit files without calling SPAR, and adds every
   * violation to {@code errors}.
   *
   * @param dto the request
   * @param hasActivityFile whether an activity-level spatial file was uploaded
   * @param unitFileIndexes positions of the uploaded unit files that are not empty
   * @param openingGrossArea gross area of the opening in hectares, or null to skip the area check
   * @param errors the violations found so far; a field that already has one is not checked again
   */
  public void validateStructure(
      CreateActivityRequestDto dto,
      boolean hasActivityFile,
      Set<Integer> unitFileIndexes,
      BigDecimal openingGrossArea,
      List<String> errors) {
    List<CreatePlantingUnitDto> units = unitsOf(dto);
    if (!PLANTING_BASE_CODE.equals(dto.baseCode())) {
      if (!units.isEmpty()) {
        errors.add(PLANTING_UNITS + ": only allowed when the base is " + PLANTING_BASE_CODE);
      }
      if (!unitFileIndexes.isEmpty()) {
        errors.add(UNIT_FILES + ": only allowed when the base is " + PLANTING_BASE_CODE);
      }
      return;
    }
    if (hasActivityFile) {
      errors.add(
          "file: not allowed when the base is "
              + PLANTING_BASE_CODE
              + ", upload the map of each planting unit in "
              + UNIT_FILES);
    }
    boolean plantsTrees = plantsTrees(dto);
    if (units.isEmpty() && plantsTrees && !hasError(errors, PLANTING_UNITS)) {
      errors.add(PLANTING_UNITS + ": must contain at least one planting unit");
    }

    Map<Integer, Integer> unitByFileIndex = new HashMap<>();
    for (int unitIndex = 0; unitIndex < units.size(); unitIndex++) {
      CreatePlantingUnitDto unit = units.get(unitIndex);
      if (unit != null) {
        String path = unitPath(unitIndex);
        validateUnitFile(unit, unitIndex, unitFileIndexes, unitByFileIndex, errors);
        validateUnitArea(unit, path, openingGrossArea, errors);
        validateStocks(unit, path, plantsTrees, errors);
      }
    }
    for (Integer fileIndex : new TreeSet<>(unitFileIndexes)) {
      if (!unitByFileIndex.containsKey(fileIndex)) {
        errors.add(UNIT_FILES + "[" + fileIndex + "]: is not used by any planting unit");
      }
    }
  }

  /**
   * Resolves the lot and species of every planting stock in SPAR. Run once {@link
   * #validateStructure} passed.
   *
   * @param dto the request
   * @return the resolved lots, by unit and stock in request order
   * @throws ResponseStatusException with status 400 listing every stock that cannot be resolved
   */
  public List<List<ResolvedLot>> resolveLots(CreateActivityRequestDto dto) {
    List<CreatePlantingUnitDto> units = unitsOf(dto);
    List<String> errors = new ArrayList<>();
    // Requests often repeat a lot, so each distinct input is looked up once
    Map<String, LookupResult> lookups = new HashMap<>();
    List<List<ResolvedLot>> resolved = new ArrayList<>();
    for (int unitIndex = 0; unitIndex < units.size(); unitIndex++) {
      resolved.add(resolveUnitLots(unitIndex, stocksOf(units.get(unitIndex)), lookups, errors));
    }
    if (!errors.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, String.join(", ", errors));
    }
    return resolved;
  }

  // A lot can only be used once in a unit; a request counts as the lot it is grown from
  private List<ResolvedLot> resolveUnitLots(
      int unitIndex,
      List<CreatePlantingStockDto> stocks,
      Map<String, LookupResult> lookups,
      List<String> errors) {
    List<ResolvedLot> unitLots = new ArrayList<>();
    Map<String, Integer> stockByLot = new HashMap<>();
    for (int stockIndex = 0; stockIndex < stocks.size(); stockIndex++) {
      CreatePlantingStockDto stock = stocks.get(stockIndex);
      boolean bySeedlot = stock.method() == PlantingStockIdentificationMethod.SEEDLOT;
      String field = stockPath(unitIndex, stockIndex) + (bySeedlot ? SEEDLOT_NUMBER : REQUEST_ID);
      LookupResult result = lookUp(stock, bySeedlot, lookups);
      ResolvedLot lot = result.lot();
      if (!result.isFound()) {
        errors.add(field + ": " + result.error());
      } else {
        Integer sameLot =
            stockByLot.putIfAbsent(lot.lotType() + ":" + lot.lotNumber(), stockIndex);
        if (sameLot != null) {
          errors.add(
              field
                  + ": lot "
                  + lot.lotNumber()
                  + " is already used by "
                  + stockPath(unitIndex, sameLot)
                  + " of the same planting unit");
        }
      }
      unitLots.add(lot);
    }
    return unitLots;
  }

  private LookupResult lookUp(
      CreatePlantingStockDto stock, boolean bySeedlot, Map<String, LookupResult> lookups) {
    String input = bySeedlot ? stock.seedlotNumber() : stock.requestId();
    return lookups.computeIfAbsent(
        stock.method() + ":" + input.trim().toUpperCase(Locale.ROOT),
        key -> bySeedlot ? lotService.findLot(input) : lotService.findRequest(input));
  }

  /**
   * Returns false for Planting activities that do not plant trees (seedling protection, cone
   * collection, layout, ...); their units and stocks are optional and may record 0 planted.
   */
  private boolean plantsTrees(CreateActivityRequestDto dto) {
    boolean nonPlantingTechnique =
        dto.techniqueCode() != null && NON_PLANTING_TECHNIQUES.contains(dto.techniqueCode());
    boolean nonPlantingMethod =
        dto.methodCode() != null && NON_PLANTING_METHODS.contains(dto.methodCode());
    return !nonPlantingTechnique && !nonPlantingMethod;
  }

  private void validateUnitFile(
      CreatePlantingUnitDto unit,
      int unitIndex,
      Set<Integer> unitFileIndexes,
      Map<Integer, Integer> unitByFileIndex,
      List<String> errors) {
    String field = unitPath(unitIndex) + ".fileIndex";
    Integer fileIndex = unit.fileIndex();
    if (fileIndex == null || hasError(errors, field)) {
      return;
    }
    if (!unitFileIndexes.contains(fileIndex)) {
      errors.add(field + ": no unit file was uploaded at index " + fileIndex);
      return;
    }
    Integer otherUnit = unitByFileIndex.putIfAbsent(fileIndex, unitIndex);
    if (otherUnit != null) {
      errors.add(
          field + ": unit file " + fileIndex + " is already used by " + unitPath(otherUnit));
    }
  }

  private void validateUnitArea(
      CreatePlantingUnitDto unit, String path, BigDecimal openingGrossArea, List<String> errors) {
    String field = path + ".plantedArea";
    if (unit.plantedArea() == null || openingGrossArea == null || hasError(errors, field)) {
      return;
    }
    if (unit.plantedArea().compareTo(openingGrossArea) > 0) {
      errors.add(
          field
              + ": must not exceed the opening gross area of "
              + openingGrossArea.stripTrailingZeros().toPlainString()
              + " ha");
    }
  }

  private void validateStocks(
      CreatePlantingUnitDto unit, String path, boolean plantsTrees, List<String> errors) {
    List<CreatePlantingStockDto> stocks = stocksOf(unit);
    String stocksField = path + ".stocks";
    if (stocks.isEmpty() && plantsTrees && !hasError(errors, stocksField)) {
      errors.add(stocksField + ": must contain at least one planting stock");
    }
    for (int stockIndex = 0; stockIndex < stocks.size(); stockIndex++) {
      CreatePlantingStockDto stock = stocks.get(stockIndex);
      if (stock != null) {
        validateStock(stock, stocksField + "[" + stockIndex + "]", plantsTrees, errors);
      }
    }
  }

  private void validateStock(
      CreatePlantingStockDto stock, String path, boolean plantsTrees, List<String> errors) {
    if (stock.method() == PlantingStockIdentificationMethod.SEEDLOT) {
      requireForMethod(stock.seedlotNumber(), path + SEEDLOT_NUMBER, stock.method(), errors);
      rejectForMethod(stock.requestId(), path + REQUEST_ID, stock.method(), errors);
    } else if (stock.method() == PlantingStockIdentificationMethod.REQUEST_ID) {
      requireForMethod(stock.requestId(), path + REQUEST_ID, stock.method(), errors);
      rejectForMethod(stock.seedlotNumber(), path + SEEDLOT_NUMBER, stock.method(), errors);
    }
    Long planted = stock.numberPlanted();
    if (plantsTrees
        && planted != null
        && planted <= 0
        && !hasError(errors, path + NUMBER_PLANTED)) {
      errors.add(path + NUMBER_PLANTED + ": must be greater than 0");
    }
    String beyondField = path + ".numberBeyondTransferLimit";
    Long beyond = stock.numberBeyondTransferLimit();
    if (planted != null
        && beyond != null
        && beyond > planted
        && !hasError(errors, beyondField)
        && !hasError(errors, path + NUMBER_PLANTED)) {
      errors.add(beyondField + ": must not exceed the number planted");
    }
  }

  private void requireForMethod(
      String value,
      String field,
      PlantingStockIdentificationMethod method,
      List<String> errors) {
    if (StringUtils.isBlank(value)) {
      errors.add(field + ": must not be blank when the method is " + method);
    }
  }

  private void rejectForMethod(
      String value,
      String field,
      PlantingStockIdentificationMethod method,
      List<String> errors) {
    if (StringUtils.isNotBlank(value)) {
      errors.add(field + ": not allowed when the method is " + method);
    }
  }

  private static List<CreatePlantingUnitDto> unitsOf(CreateActivityRequestDto dto) {
    return dto.plantingUnits() == null ? List.of() : dto.plantingUnits();
  }

  private static List<CreatePlantingStockDto> stocksOf(CreatePlantingUnitDto unit) {
    return unit.stocks() == null ? List.of() : unit.stocks();
  }

  private static String unitPath(int unitIndex) {
    return PLANTING_UNITS + "[" + unitIndex + "]";
  }

  private static String stockPath(int unitIndex, int stockIndex) {
    return unitPath(unitIndex) + ".stocks[" + stockIndex + "]";
  }

  private static boolean hasError(List<String> errors, String field) {
    return errors.stream()
        .anyMatch(error -> error.startsWith(field + ":") || error.startsWith(field + "["));
  }
}
