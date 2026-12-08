package ca.bc.gov.restapi.results.postgres.endpoint;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.bc.gov.restapi.results.extensions.AbstractTestContainerIntegrationTest;
import ca.bc.gov.restapi.results.extensions.WithMockJwt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@DisplayName("Integration Test | Activity options endpoint")
@AutoConfigureMockMvc
@WithMockJwt
class ActivityEndpointOptionsIntegrationTest extends AbstractTestContainerIntegrationTest {

  private static final String PATH = "/api/codes/silv-base/{baseCode}/activity-options";

  @Autowired private MockMvc mockMvc;

  @Test
  @DisplayName("Returns the combinations, objectives and funding sources of the base")
  void getActivityOptions_returnsBaseOptions() throws Exception {
    mockMvc
        .perform(get(PATH, "DN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.techniqueMethods[0].technique").value(nullValue()))
        .andExpect(jsonPath("$.techniqueMethods[0].method").value(nullValue()))
        .andExpect(jsonPath("$.objectives[*].code", hasItem("A")))
        .andExpect(jsonPath("$.fundingSources[*].code", hasItem("BCP")))
        .andExpect(jsonPath("$.fundingSources[*].code", not(hasItem("FIP"))));
  }

  @Test
  @DisplayName("Returns empty lists for an unknown base")
  void getActivityOptions_unknownBase_returnsEmptyLists() throws Exception {
    mockMvc
        .perform(get(PATH, "ZZ"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.techniqueMethods").isEmpty())
        .andExpect(jsonPath("$.objectives").isEmpty())
        .andExpect(jsonPath("$.fundingSources").isEmpty());
  }
}
