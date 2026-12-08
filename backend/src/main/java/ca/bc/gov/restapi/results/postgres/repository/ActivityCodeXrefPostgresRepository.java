package ca.bc.gov.restapi.results.postgres.repository;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.postgres.dto.ActivityTechniqueMethodDto;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads the cross-reference tables that say which technique, method, objectives and funding
 * sources can be used with an activity base.
 */
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class ActivityCodeXrefPostgresRepository {

  private final JdbcTemplate jdbcTemplate;

  /**
   * Checks whether the base, technique and method combination is valid. A null technique or method
   * only matches a combination defined without one.
   *
   * @param baseCode the base code
   * @param techniqueCode the technique code, or null
   * @param methodCode the method code, or null
   * @return true if the combination exists
   */
  public boolean existsBaseTechniqueMethod(
      String baseCode, String techniqueCode, String methodCode) {
    return exists(
        """
        SELECT EXISTS (
          SELECT 1 FROM silva.silv_activity_xref
          WHERE silv_base_code = ?
            AND silv_technique_code IS NOT DISTINCT FROM ?
            AND silv_method_code IS NOT DISTINCT FROM ?)
        """,
        baseCode,
        techniqueCode,
        methodCode);
  }

  /**
   * Checks whether the technique can be used with the base, whatever the method.
   *
   * @param baseCode the base code
   * @param techniqueCode the technique code
   * @return true if the base and technique are part of at least one combination
   */
  public boolean existsBaseTechnique(String baseCode, String techniqueCode) {
    return exists(
        """
        SELECT EXISTS (
          SELECT 1 FROM silva.silv_activity_xref
          WHERE silv_base_code = ? AND silv_technique_code = ?)
        """,
        baseCode,
        techniqueCode);
  }

  /**
   * Returns the objectives, among the given ones, that can be used with the base.
   *
   * @param baseCode the base code
   * @param objectiveCodes the objective codes to check
   * @return the objective codes allowed for the base
   */
  public Set<String> findObjectivesForBase(String baseCode, Collection<String> objectiveCodes) {
    return findAllowed(
        "silva.silv_base_objective_xref", "silv_objective_code", baseCode, objectiveCodes);
  }

  /**
   * Returns the funding sources, among the given ones, that can be used with the base.
   *
   * @param baseCode the base code
   * @param fundingSourceCodes the funding source codes to check
   * @return the funding source codes allowed for the base
   */
  public Set<String> findFundingSourcesForBase(
      String baseCode, Collection<String> fundingSourceCodes) {
    return findAllowed(
        "silva.silv_base_funding_xref", "silv_fund_srce_code", baseCode, fundingSourceCodes);
  }

  /**
   * Lists the technique and method combinations of the base whose codes are in effect on the date.
   *
   * @param baseCode the base code
   * @param date the date the codes must be in effect on
   * @return the combinations, ordered by technique then method, without a code first
   */
  public List<ActivityTechniqueMethodDto> findTechniqueMethodsInEffect(
      String baseCode, LocalDate date) {
    return jdbcTemplate.query(
        """
        SELECT x.silv_technique_code, t.description AS technique_description,
               x.silv_method_code, m.description AS method_description
        FROM silva.silv_activity_xref x
        LEFT JOIN silva.silv_technique_code t ON t.silv_technique_code = x.silv_technique_code
        LEFT JOIN silva.silv_method_code m ON m.silv_method_code = x.silv_method_code
        WHERE x.silv_base_code = ?
          AND (x.silv_technique_code IS NULL
               OR (t.effective_date::date <= ? AND t.expiry_date::date >= ?))
          AND (x.silv_method_code IS NULL
               OR (m.effective_date::date <= ? AND m.expiry_date::date >= ?))
        ORDER BY x.silv_technique_code NULLS FIRST, x.silv_method_code NULLS FIRST
        """,
        (rs, rowNum) ->
            new ActivityTechniqueMethodDto(
                codeOrNull(rs, "silv_technique_code", "technique_description"),
                codeOrNull(rs, "silv_method_code", "method_description")),
        baseCode,
        date,
        date,
        date,
        date);
  }

  /**
   * Lists the objectives of the base whose codes are in effect on the date.
   *
   * @param baseCode the base code
   * @param date the date the codes must be in effect on
   * @return the objectives, ordered by code
   */
  public List<CodeDescriptionDto> findObjectivesInEffect(String baseCode, LocalDate date) {
    return findCodesInEffect(
        "silva.silv_base_objective_xref",
        "silva.silv_objective_code",
        "silv_objective_code",
        baseCode,
        date);
  }

  /**
   * Lists the funding sources of the base whose codes are in effect on the date.
   *
   * @param baseCode the base code
   * @param date the date the codes must be in effect on
   * @return the funding sources, ordered by code
   */
  public List<CodeDescriptionDto> findFundingSourcesInEffect(String baseCode, LocalDate date) {
    return findCodesInEffect(
        "silva.silv_base_funding_xref",
        "silva.silv_fund_srce_code",
        "silv_fund_srce_code",
        baseCode,
        date);
  }

  private boolean exists(String sql, Object... args) {
    return Boolean.TRUE.equals(jdbcTemplate.queryForObject(sql, Boolean.class, args));
  }

  // Table and column are constants of this class, only the values are bound
  private Set<String> findAllowed(
      String table, String codeColumn, String baseCode, Collection<String> codes) {
    if (codes.isEmpty()) {
      return Set.of();
    }
    String placeholders = String.join(",", java.util.Collections.nCopies(codes.size(), "?"));
    Object[] args = new Object[codes.size() + 1];
    args[0] = baseCode;
    int index = 1;
    for (String code : codes) {
      args[index++] = code;
    }
    return new HashSet<>(
        jdbcTemplate.queryForList(
            "SELECT "
                + codeColumn
                + " FROM "
                + table
                + " WHERE silv_base_code = ? AND "
                + codeColumn
                + " IN ("
                + placeholders
                + ")",
            String.class,
            args));
  }

  // Tables and column are constants of this class, only the values are bound
  private List<CodeDescriptionDto> findCodesInEffect(
      String xrefTable, String codeTable, String codeColumn, String baseCode, LocalDate date) {
    return jdbcTemplate.query(
        "SELECT c."
            + codeColumn
            + ", c.description FROM "
            + xrefTable
            + " x JOIN "
            + codeTable
            + " c ON c."
            + codeColumn
            + " = x."
            + codeColumn
            + " WHERE x.silv_base_code = ? AND c.effective_date::date <= ?"
            + " AND c.expiry_date::date >= ? ORDER BY c."
            + codeColumn,
        (rs, rowNum) -> new CodeDescriptionDto(rs.getString(1), rs.getString(2)),
        baseCode,
        date,
        date);
  }

  private static CodeDescriptionDto codeOrNull(ResultSet rs, String codeColumn, String descColumn)
      throws SQLException {
    String code = rs.getString(codeColumn);
    return code == null ? null : new CodeDescriptionDto(code, rs.getString(descColumn));
  }
}
