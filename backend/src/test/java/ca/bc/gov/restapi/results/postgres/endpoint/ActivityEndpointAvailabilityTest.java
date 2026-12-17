package ca.bc.gov.restapi.results.postgres.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import ca.bc.gov.restapi.results.common.clamav.VirusScanService;
import ca.bc.gov.restapi.results.postgres.service.ActivityBaseOptionsService;
import ca.bc.gov.restapi.results.postgres.service.ActivitySpatialUploadService;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Verifies database-mode isolation without starting either database. */
@DisplayName("Unit Test | ActivityEndpoint availability")
class ActivityEndpointAvailabilityTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withUserConfiguration(ActivityEndpoint.class)
          .withBean(
              ActivitySpatialUploadService.class, () -> mock(ActivitySpatialUploadService.class))
          .withBean(VirusScanService.class, () -> mock(VirusScanService.class))
          .withBean(CreateActivityService.class, () -> mock(CreateActivityService.class))
          .withBean(ObjectMapper.class, ObjectMapper::new)
          .withBean(
              ActivityBaseOptionsService.class, () -> mock(ActivityBaseOptionsService.class));

  @Test
  void registersInPostgresMode() {
    contextRunner
        .withPropertyValues("server.primary-db=postgres")
        .run(context -> assertThat(context).hasSingleBean(ActivityEndpoint.class));
  }

  @Test
  void doesNotRegisterInOracleMode() {
    contextRunner
        .withPropertyValues("server.primary-db=oracle")
        .run(context -> assertThat(context).doesNotHaveBean(ActivityEndpoint.class));
  }

  @Test
  void doesNotRegisterWithoutAnExplicitPostgresMode() {
    contextRunner
        .withPropertyValues("server.primary-db=")
        .run(context -> assertThat(context).doesNotHaveBean(ActivityEndpoint.class));
  }
}
