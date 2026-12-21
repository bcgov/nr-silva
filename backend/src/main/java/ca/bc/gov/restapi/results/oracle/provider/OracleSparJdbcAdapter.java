package ca.bc.gov.restapi.results.oracle.provider;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.exception.ExternalServiceErrorCode;
import ca.bc.gov.restapi.results.common.exception.ExternalServiceException;
import ca.bc.gov.restapi.results.common.provider.SparProvider;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Live Oracle JDBC adapter implementing {@link SparProvider} against the legacy SPAR tables ({@code
 * THE.SEEDLOT}, {@code THE.VEG_LOT}, {@code THE.SPAR_REQUEST}, {@code THE.REQUEST_ITEM}, {@code
 * THE.REQUEST_SEEDLOT}, {@code THE.REQUEST_VEGLOT} and {@code THE.ORG_UNIT}).
 *
 * <p>The queries mirror {@code RESULTS_PLANTING_RSLT.VALIDATE_SEEDLOT_AND_REQUEST} in RESULTS and
 * run on the read-only {@code externalOracleJdbcTemplate}.
 */
@Slf4j
@Component("oracleSparJdbcAdapter")
public class OracleSparJdbcAdapter implements SparProvider {

  private static final String SERVICE_NAME = "SPAR";
  private static final String PARAM_LOT_NUMBER = "lotNumber";
  private static final String PARAM_SOWING_YEAR = "sowingYear";
  private static final String PARAM_ORG_UNIT_CODE = "orgUnitCode";
  private static final String PARAM_REQUEST_SEQUENCE = "requestSequence";
  private static final String PARAM_ITEM_ID = "itemId";

  private static final String COL_LOT_NUMBER = "LOT_NUMBER";
  private static final String COL_VEGETATION_CODE = "VEGETATION_CODE";
  private static final String COL_REQUEST_SKEY = "REQUEST_SKEY";
  private static final String COL_ITEM_ID = "ITEM_ID";
  private static final String COL_SEEDLOT_NUMBER = "SEEDLOT_NUMBER";
  private static final String COL_VEG_LOT_ID = "VEG_LOT_ID";

  private static final String SQL_FIND_SEEDLOT =
      """
      SELECT s.SEEDLOT_NUMBER AS LOT_NUMBER, s.VEGETATION_CODE
      FROM THE.SEEDLOT s
      WHERE s.SEEDLOT_NUMBER = :lotNumber
      """;

  private static final String SQL_FIND_VEG_LOT =
      """
      SELECT v.VEG_LOT_ID AS LOT_NUMBER, v.VEGETATION_CODE
      FROM THE.VEG_LOT v
      WHERE v.VEG_LOT_ID = :lotNumber
      """;

  // An item is grown from a seedlot or a veg lot; ordered so the first row is deterministic
  private static final String SQL_FIND_REQUEST =
      """
      SELECT
        i.REQUEST_SKEY,
        i.ITEM_ID,
        s.SEEDLOT_NUMBER,
        v.VEG_LOT_ID,
        COALESCE(s.VEGETATION_CODE, v.VEGETATION_CODE) AS VEGETATION_CODE
      FROM THE.SPAR_REQUEST r
      JOIN THE.ORG_UNIT o ON o.ORG_UNIT_NO = r.ORG_UNIT_NO
      JOIN THE.REQUEST_ITEM i ON i.REQUEST_SKEY = r.REQUEST_SKEY
      LEFT JOIN THE.REQUEST_SEEDLOT rs
        ON rs.REQUEST_SKEY = i.REQUEST_SKEY AND rs.ITEM_ID = i.ITEM_ID
      LEFT JOIN THE.SEEDLOT s ON s.SEEDLOT_NUMBER = rs.SEEDLOT_NUMBER
      LEFT JOIN THE.REQUEST_VEGLOT rv
        ON rv.REQUEST_SKEY = i.REQUEST_SKEY AND rv.ITEM_ID = i.ITEM_ID
      LEFT JOIN THE.VEG_LOT v ON v.VEG_LOT_ID = rv.VEG_LOT_ID
      WHERE r.SOWING_YEAR = :sowingYear
        AND o.ORG_UNIT_CODE = :orgUnitCode
        AND r.REQUEST_SEQUENCE = :requestSequence
        AND i.ITEM_ID = :itemId
      ORDER BY i.REQUEST_SKEY, s.SEEDLOT_NUMBER, v.VEG_LOT_ID
      """;

  private final NamedParameterJdbcTemplate externalOracleJdbcTemplate;

  /**
   * Constructs an {@link OracleSparJdbcAdapter} using the dedicated external Oracle JDBC template.
   *
   * @param externalOracleJdbcTemplate the read-only template for external Oracle queries
   */
  public OracleSparJdbcAdapter(
      @Qualifier("externalOracleJdbcTemplate")
          NamedParameterJdbcTemplate externalOracleJdbcTemplate) {
    this.externalOracleJdbcTemplate = externalOracleJdbcTemplate;
  }

  @Override
  public Optional<SeedlotDetails> findLot(SparLotType lotType, String lotNumber) {
    String normalizedLotNumber = StringUtils.trimToNull(lotNumber);
    if (lotType == null || normalizedLotNumber == null) {
      return Optional.empty();
    }
    String sql = lotType == SparLotType.VEG_LOT ? SQL_FIND_VEG_LOT : SQL_FIND_SEEDLOT;
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue(PARAM_LOT_NUMBER, normalizedLotNumber, Types.VARCHAR);
    return executeQuery(
        () ->
            externalOracleJdbcTemplate
                .query(sql, params, (rs, rowNum) -> mapLot(rs, lotType))
                .stream()
                .findFirst(),
        "fetching lot");
  }

  @Override
  public Optional<SparRequestSummary> findRequest(
      int sowingYear, String orgUnitCode, int requestSequence, String itemId) {
    String normalizedOrgUnitCode = StringUtils.trimToNull(orgUnitCode);
    String normalizedItemId = StringUtils.trimToNull(itemId);
    if (normalizedOrgUnitCode == null || normalizedItemId == null) {
      return Optional.empty();
    }
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue(PARAM_SOWING_YEAR, sowingYear, Types.INTEGER)
            .addValue(PARAM_ORG_UNIT_CODE, normalizedOrgUnitCode, Types.VARCHAR)
            .addValue(PARAM_REQUEST_SEQUENCE, requestSequence, Types.INTEGER)
            .addValue(PARAM_ITEM_ID, normalizedItemId, Types.VARCHAR);
    return executeQuery(
        () ->
            externalOracleJdbcTemplate
                .query(SQL_FIND_REQUEST, params, (rs, rowNum) -> mapRequest(rs))
                .stream()
                .findFirst(),
        "fetching sowing request");
  }

  private <T> T executeQuery(Supplier<T> queryAction, String operation) {
    try {
      return queryAction.get();
    } catch (QueryTimeoutException e) {
      log.error("External Oracle query timed out while {}: {}", operation, e.getMessage());
      throw new ExternalServiceException(
          ExternalServiceErrorCode.EXTERNAL_SERVICE_TIMEOUT,
          SERVICE_NAME,
          "External SPAR service timed out while " + operation,
          e);
    } catch (DataAccessException e) {
      log.error("External Oracle query failed while {}: {}", operation, e.getMessage());
      throw new ExternalServiceException(
          ExternalServiceErrorCode.EXTERNAL_SERVICE_UNAVAILABLE,
          SERVICE_NAME,
          "External SPAR service is unavailable while " + operation,
          e);
    }
  }

  private static SeedlotDetails mapLot(ResultSet rs, SparLotType lotType) throws SQLException {
    return new SeedlotDetails(
        StringUtils.trimToNull(rs.getString(COL_LOT_NUMBER)),
        lotType,
        StringUtils.trimToNull(rs.getString(COL_VEGETATION_CODE)));
  }

  private static SparRequestSummary mapRequest(ResultSet rs) throws SQLException {
    long requestSkey = rs.getLong(COL_REQUEST_SKEY);
    return new SparRequestSummary(
        rs.wasNull() ? null : requestSkey,
        StringUtils.trimToNull(rs.getString(COL_ITEM_ID)),
        StringUtils.trimToNull(rs.getString(COL_SEEDLOT_NUMBER)),
        StringUtils.trimToNull(rs.getString(COL_VEG_LOT_ID)),
        StringUtils.trimToNull(rs.getString(COL_VEGETATION_CODE)));
  }
}
