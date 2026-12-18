package ca.bc.gov.restapi.results.postgres.endpoint;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.bc.gov.restapi.results.extensions.AbstractTestContainerIntegrationTest;
import ca.bc.gov.restapi.results.extensions.WithMockJwt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@DisplayName("Integration Test | SPAR endpoint")
@AutoConfigureMockMvc
@WithMockJwt
class SparEndpointIntegrationTest extends AbstractTestContainerIntegrationTest {

  @Autowired private MockMvc mockMvc;

  @Test
  @DisplayName("Returns a seedlot with the description of its species")
  void getLot_seedlot_returnsLotAndSpecies() throws Exception {
    mockMvc
        .perform(get("/api/spar/lots/{lotNumber}", "63155"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lotNumber").value("63155"))
        .andExpect(jsonPath("$.lotType").value("SEEDLOT"))
        .andExpect(jsonPath("$.speciesCode").value("PLI"))
        .andExpect(jsonPath("$.speciesDescription").value("lodgepole pine"));
  }

  @Test
  @DisplayName("Returns a veg lot from a lower-case lot number")
  void getLot_vegLot_returnsNormalizedLot() throws Exception {
    mockMvc
        .perform(get("/api/spar/lots/{lotNumber}", "v0001"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lotNumber").value("V0001"))
        .andExpect(jsonPath("$.lotType").value("VEG_LOT"))
        .andExpect(jsonPath("$.speciesCode").value("ACT"));
  }

  @Test
  @DisplayName("Returns the lot and species of a sowing request")
  void getRequest_returnsLotAndSpecies() throws Exception {
    mockMvc
        .perform(get("/api/spar/requests/{requestId}", "2010dcr0002"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.requestId").value("2010DCR0002A"))
        .andExpect(jsonPath("$.lotNumber").value("63121"))
        .andExpect(jsonPath("$.lotType").value("SEEDLOT"))
        .andExpect(jsonPath("$.speciesCode").value("SX"))
        .andExpect(jsonPath("$.speciesDescription").value("spruce hybrid"));
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '"',
      value = {
        "/api/spar/lots/99999, 404, seedlot 99999 was not found in SPAR",
        "/api/spar/requests/2010DCR0009A, 404, request 2010DCR0009A was not found in SPAR",
        "/api/spar/lots/AB123, 400, 'AB123' is not a valid lot number",
        "/api/spar/requests/2010DCR1, 400, '2010DCR1' is not a valid request ID"
      })
  @DisplayName("Explains why a lot or request cannot be returned")
  void lookup_unknownOrInvalid_returnsProblem(String path, int status, String detail)
      throws Exception {
    mockMvc
        .perform(get(path))
        .andExpect(status().is(status))
        .andExpect(jsonPath("$.detail").value(containsString(detail)));
  }
}
