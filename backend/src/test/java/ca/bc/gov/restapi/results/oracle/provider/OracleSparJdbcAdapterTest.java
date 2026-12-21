package ca.bc.gov.restapi.results.oracle.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.exception.ExternalServiceErrorCode;
import ca.bc.gov.restapi.results.common.exception.ExternalServiceException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | OracleSparJdbcAdapter")
class OracleSparJdbcAdapterTest {

  @Mock private NamedParameterJdbcTemplate externalOracleJdbcTemplate;

  private OracleSparJdbcAdapter adapter;

  @BeforeEach
  void setUp() {
    adapter = new OracleSparJdbcAdapter(externalOracleJdbcTemplate);
  }

  private static ResultSet lotRow(String lotNumber, String vegetationCode) throws SQLException {
    ResultSet rs = mock(ResultSet.class);
    when(rs.getString("LOT_NUMBER")).thenReturn(lotNumber);
    when(rs.getString("VEGETATION_CODE")).thenReturn(vegetationCode);
    return rs;
  }

  @SuppressWarnings("unchecked")
  private void givenRows(ResultSet... rows) {
    when(externalOracleJdbcTemplate.query(
            anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
        .thenAnswer(
            invocation -> {
              RowMapper<Object> mapper = invocation.getArgument(2);
              List<Object> mapped = new ArrayList<>();
              for (int row = 0; row < rows.length; row++) {
                mapped.add(mapper.mapRow(rows[row], row));
              }
              return mapped;
            });
  }

  @SuppressWarnings("unchecked")
  private String executedSql(ArgumentCaptor<SqlParameterSource> params) {
    ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
    verify(externalOracleJdbcTemplate).query(sql.capture(), params.capture(), any(RowMapper.class));
    return sql.getValue();
  }

  @Test
  @DisplayName("findLot reads a seedlot from THE.SEEDLOT and trims its values")
  void findLot_seedlot_queriesSeedlotTable() throws SQLException {
    givenRows(lotRow("63155", " PLI "));

    assertThat(adapter.findLot(SparLotType.SEEDLOT, " 63155 "))
        .contains(new SeedlotDetails("63155", SparLotType.SEEDLOT, "PLI"));

    ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
    assertThat(executedSql(params)).contains("FROM THE.SEEDLOT s").doesNotContain("VEG_LOT");
    MapSqlParameterSource bound = (MapSqlParameterSource) params.getValue();
    assertThat(bound.getValue("lotNumber")).isEqualTo("63155");
    assertThat(bound.getSqlType("lotNumber")).isEqualTo(Types.VARCHAR);
  }

  @Test
  @DisplayName("findLot reads a veg lot from THE.VEG_LOT")
  void findLot_vegLot_queriesVegLotTable() throws SQLException {
    givenRows(lotRow("V0001", "ACT"));

    assertThat(adapter.findLot(SparLotType.VEG_LOT, "V0001"))
        .contains(new SeedlotDetails("V0001", SparLotType.VEG_LOT, "ACT"));

    ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
    assertThat(executedSql(params)).contains("FROM THE.VEG_LOT v");
  }

  @Test
  @DisplayName("findLot returns empty when SPAR has no such lot")
  void findLot_noRow_returnsEmpty() {
    givenRows();

    assertThat(adapter.findLot(SparLotType.SEEDLOT, "99999")).isEmpty();
  }

  @Test
  @DisplayName("findLot does not query for a blank lot number")
  void findLot_blank_returnsEmptyWithoutQuerying() {
    assertThat(adapter.findLot(SparLotType.SEEDLOT, "  ")).isEmpty();
    verifyNoInteractions(externalOracleJdbcTemplate);
  }

  @Test
  @DisplayName("findRequest binds the request key and maps the first row")
  void findRequest_bindsKeyAndMapsFirstRow() throws SQLException {
    ResultSet first = mock(ResultSet.class);
    when(first.getLong("REQUEST_SKEY")).thenReturn(266432L);
    when(first.getString("ITEM_ID")).thenReturn("A");
    when(first.getString("SEEDLOT_NUMBER")).thenReturn("63155");
    when(first.getString("VEG_LOT_ID")).thenReturn(null);
    when(first.getString("VEGETATION_CODE")).thenReturn("PLI");
    ResultSet second = mock(ResultSet.class);
    givenRows(first, second);

    assertThat(adapter.findRequest(2010, " DCR ", 1, "A"))
        .contains(new SparRequestSummary(266432L, "A", "63155", null, "PLI"));

    ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
    assertThat(executedSql(params))
        .contains("FROM THE.SPAR_REQUEST r")
        .contains("JOIN THE.REQUEST_ITEM i")
        .contains("LEFT JOIN THE.REQUEST_SEEDLOT rs")
        .contains("LEFT JOIN THE.REQUEST_VEGLOT rv");
    MapSqlParameterSource bound = (MapSqlParameterSource) params.getValue();
    assertThat(bound.getValue("sowingYear")).isEqualTo(2010);
    assertThat(bound.getValue("orgUnitCode")).isEqualTo("DCR");
    assertThat(bound.getValue("requestSequence")).isEqualTo(1);
    assertThat(bound.getValue("itemId")).isEqualTo("A");
  }

  @Test
  @DisplayName("findRequest does not query without an org unit or item")
  void findRequest_blankKeyParts_returnsEmptyWithoutQuerying() {
    assertThat(adapter.findRequest(2010, " ", 1, "A")).isEmpty();
    assertThat(adapter.findRequest(2010, "DCR", 1, null)).isEmpty();
    verifyNoInteractions(externalOracleJdbcTemplate);
  }

  static Stream<Arguments> dataAccessFailures() {
    return Stream.of(
        Arguments.of(
            new QueryTimeoutException("timeout"),
            ExternalServiceErrorCode.EXTERNAL_SERVICE_TIMEOUT),
        Arguments.of(
            new CannotGetJdbcConnectionException("refused"),
            ExternalServiceErrorCode.EXTERNAL_SERVICE_UNAVAILABLE));
  }

  @ParameterizedTest
  @MethodSource("dataAccessFailures")
  @DisplayName("Translates Oracle failures to external service errors")
  @SuppressWarnings("unchecked")
  void dataAccessFailure_translatedToExternalServiceException(
      DataAccessException failure, ExternalServiceErrorCode expected) {
    when(externalOracleJdbcTemplate.query(
            anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
        .thenThrow(failure);

    assertThatThrownBy(() -> adapter.findLot(SparLotType.SEEDLOT, "63155"))
        .isInstanceOfSatisfying(
            ExternalServiceException.class,
            e -> {
              assertThat(e.getErrorCode()).isEqualTo(expected);
              assertThat(e.getServiceName()).isEqualTo("SPAR");
              assertThat(e.getCause()).isSameAs(failure);
            });
    assertThatThrownBy(() -> adapter.findRequest(2010, "DCR", 1, "A"))
        .isInstanceOfSatisfying(
            ExternalServiceException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
  }
}
