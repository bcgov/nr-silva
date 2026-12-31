package ca.bc.gov.restapi.results.postgres.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.provider.TenureProvider;
import ca.bc.gov.restapi.results.postgres.entity.CutBlockOpenAdminEntity;
import ca.bc.gov.restapi.results.postgres.repository.CutBlockClientPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.CutBlockOpenAdminPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ForestFileClientPostgresRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | OpeningClientResolver")
class OpeningClientResolverTest {

  private static final Long OPENING_ID = 1004185L;

  @Mock private CutBlockOpenAdminPostgresRepository cboaRepository;
  @Mock private TenureProvider tenureProvider;
  @Mock private CutBlockClientPostgresRepository cutBlockClientRepository;
  @Mock private ForestFileClientPostgresRepository forestFileClientRepository;

  private OpeningClientResolver resolver;

  @BeforeEach
  void setUp() {
    resolver =
        new OpeningClientResolver(
            cboaRepository,
            tenureProvider,
            cutBlockClientRepository,
            forestFileClientRepository);
  }

  private void givenPrimaryTenure() {
    CutBlockOpenAdminEntity cboa =
        CutBlockOpenAdminEntity.builder()
            .openingId(OPENING_ID)
            .openingPrimeLicenceInd("Y")
            .forestFileId("TFL47")
            .cuttingPermitId("12K")
            .cutBlockId("12-11")
            .build();
    when(cboaRepository.findFirstByOpeningIdAndOpeningPrimeLicenceInd(OPENING_ID, "Y"))
        .thenReturn(Optional.of(cboa));
  }

  @Test
  @DisplayName("Denies access without falling back locally when provider returns authoritative empty")
  void clientNumbersOf_authoritativeEmptyFromProvider_doesNotFallback() {
    givenPrimaryTenure();
    when(tenureProvider.findAuthorizedClientNumbers("TFL47", "12K", "12-11"))
        .thenReturn(Optional.of(Set.of()));

    assertThat(resolver.clientNumbersOf(OPENING_ID)).isEmpty();
    verifyNoInteractions(cutBlockClientRepository, forestFileClientRepository);
  }

  @Test
  @DisplayName("Falls back to local tables when cut block is absent from provider")
  void clientNumbersOf_missingFromProvider_fallsBackToLocal() {
    givenPrimaryTenure();
    when(tenureProvider.findAuthorizedClientNumbers("TFL47", "12K", "12-11"))
        .thenReturn(Optional.empty());
    when(cutBlockClientRepository.findClientNumbersByOpeningIdAndType(OPENING_ID, "R"))
        .thenReturn(List.of("00010005"));

    assertThat(resolver.clientNumbersOf(OPENING_ID)).containsExactly("00010005");
  }
}
