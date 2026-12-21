package ca.bc.gov.restapi.results.postgres.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.dto.SeedlotDetails;
import ca.bc.gov.restapi.results.common.dto.SparRequestSummary;
import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.provider.SparProvider;
import ca.bc.gov.restapi.results.postgres.entity.code.SilvTreeSpeciesCodePostgresEntity;
import ca.bc.gov.restapi.results.postgres.repository.SilvTreeSpeciesCodePostgresRepository;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.LookupResult;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.ResolvedLot;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfSystemProperty(named = "server.primary-db", matches = "postgres")
@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Test | PlantingLotService")
class PlantingLotServiceTest {

  @Mock private SparProvider sparProvider;
  @Mock private SilvTreeSpeciesCodePostgresRepository speciesRepository;

  private PlantingLotService service;

  @BeforeEach
  void setUp() {
    service = new PlantingLotService(sparProvider, speciesRepository);
  }

  private void givenSpecies(String code, String description) {
    when(speciesRepository.findById(code))
        .thenReturn(
            Optional.of(
                SilvTreeSpeciesCodePostgresEntity.builder()
                    .code(code)
                    .description(description)
                    .build()));
  }

  @Test
  @DisplayName("Pads a numeric lot number with leading zeros and finds the seedlot")
  void findLot_numeric_findsPaddedSeedlot() {
    when(sparProvider.findLot(SparLotType.SEEDLOT, "00123"))
        .thenReturn(Optional.of(new SeedlotDetails("00123", SparLotType.SEEDLOT, "PLI")));
    givenSpecies("PLI", "lodgepole pine");

    assertThat(service.findLot(" 123 ").orElseThrow())
        .isEqualTo(
            new ResolvedLot(
                "00123", SparLotType.SEEDLOT, "PLI", "lodgepole pine", null, null, null));
  }

  @Test
  @DisplayName("Upper-cases a veg lot ID and pads it with trailing zeros")
  void findLot_vegLot_findsPaddedVegLot() {
    when(sparProvider.findLot(SparLotType.VEG_LOT, "V1200"))
        .thenReturn(Optional.of(new SeedlotDetails("V1200", SparLotType.VEG_LOT, "ACT")));
    givenSpecies("ACT", "black cottonwood");

    ResolvedLot lot = service.findLot("v12").orElseThrow();

    assertThat(lot.lotNumber()).isEqualTo("V1200");
    assertThat(lot.lotType()).isEqualTo(SparLotType.VEG_LOT);
  }

  @ParameterizedTest
  @ValueSource(strings = {"123456", "AB123", "V12345", "12.5", "-1"})
  @DisplayName("Rejects a lot number that is neither a seedlot nor a veg lot without calling SPAR")
  void findLot_invalidFormat_rejected(String lotNumber) {
    LookupResult result = service.findLot(lotNumber);

    assertThat(result.isFound()).isFalse();
    assertThat(result.errorStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(result.error())
        .isEqualTo(
            "'"
                + lotNumber
                + "' is not a valid lot number, expected a seedlot number of up to 5 digits or a"
                + " veg lot ID starting with V");
    verifyNoInteractions(sparProvider);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  @DisplayName("Rejects a blank lot number or request ID")
  void blankInput_rejected(String input) {
    assertThat(service.findLot(input).error()).isEqualTo("must not be blank");
    assertThat(service.findRequest(input).error()).isEqualTo("must not be blank");
    verifyNoInteractions(sparProvider);
  }

  @Test
  @DisplayName("Reports a lot missing from SPAR as not found")
  void findLot_unknown_notFound() {
    when(sparProvider.findLot(SparLotType.SEEDLOT, "99999")).thenReturn(Optional.empty());

    LookupResult result = service.findLot("99999");

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(result.error()).isEqualTo("seedlot 99999 was not found in SPAR");
    assertThatThrownBy(result::orElseThrow)
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(e.getReason()).isEqualTo("seedlot 99999 was not found in SPAR");
            });
  }

  @Test
  @DisplayName("Rejects a lot without a species in SPAR")
  void findLot_withoutSpecies_rejected() {
    when(sparProvider.findLot(SparLotType.SEEDLOT, "63155"))
        .thenReturn(Optional.of(new SeedlotDetails("63155", SparLotType.SEEDLOT, null)));

    LookupResult result = service.findLot("63155");

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(result.error()).isEqualTo("seedlot 63155 has no species in SPAR");
  }

  @Test
  @DisplayName("Rejects a lot whose species is not a Silva tree species")
  void findLot_unknownSpecies_rejected() {
    when(sparProvider.findLot(SparLotType.SEEDLOT, "63155"))
        .thenReturn(Optional.of(new SeedlotDetails("63155", SparLotType.SEEDLOT, "XX")));
    when(speciesRepository.findById("XX")).thenReturn(Optional.empty());

    LookupResult result = service.findLot("63155");

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(result.error())
        .isEqualTo("species 'XX' of seedlot 63155 is not a valid tree species");
  }

  @Test
  @DisplayName("Finds a request, item A by default, and its seedlot")
  void findRequest_withoutItem_findsItemA() {
    when(sparProvider.findRequest(2010, "DCR", 1, "A"))
        .thenReturn(Optional.of(new SparRequestSummary(266432L, "A", "63155", null, "PLI")));
    givenSpecies("PLI", "lodgepole pine");

    assertThat(service.findRequest(" 2010dcr0001 ").orElseThrow())
        .isEqualTo(
            new ResolvedLot(
                "63155",
                SparLotType.SEEDLOT,
                "PLI",
                "lodgepole pine",
                "2010DCR0001A",
                266432L,
                "A"));
  }

  @Test
  @DisplayName("Finds a request item grown from a veg lot")
  void findRequest_vegLot_findsVegLot() {
    when(sparProvider.findRequest(2011, "DCR", 3, "B"))
        .thenReturn(Optional.of(new SparRequestSummary(300003L, "B", null, "V0001", "ACT")));
    givenSpecies("ACT", "black cottonwood");

    ResolvedLot lot = service.findRequest("2011DCR0003B").orElseThrow();

    assertThat(lot.lotNumber()).isEqualTo("V0001");
    assertThat(lot.lotType()).isEqualTo(SparLotType.VEG_LOT);
    assertThat(lot.requestId()).isEqualTo("2011DCR0003B");
  }

  @ParameterizedTest
  @ValueSource(strings = {"2010DCR001", "DCR20100001A", "2010DCR0001AB", "2010-DCR-0001"})
  @DisplayName("Rejects a malformed request ID without calling SPAR")
  void findRequest_invalidFormat_rejected(String requestId) {
    LookupResult result = service.findRequest(requestId);

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(result.error()).startsWith("'" + requestId + "' is not a valid request ID");
    verifyNoInteractions(sparProvider);
  }

  @Test
  @DisplayName("Reports a request missing from SPAR as not found")
  void findRequest_unknown_notFound() {
    when(sparProvider.findRequest(2010, "DCR", 9, "A")).thenReturn(Optional.empty());

    LookupResult result = service.findRequest("2010DCR0009");

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(result.error()).isEqualTo("request 2010DCR0009A was not found in SPAR");
  }

  @Test
  @DisplayName("Rejects a request item without a seedlot or veg lot")
  void findRequest_withoutLot_rejected() {
    when(sparProvider.findRequest(2010, "DCR", 1, "A"))
        .thenReturn(Optional.of(new SparRequestSummary(266432L, "A", null, null, null)));

    LookupResult result = service.findRequest("2010DCR0001");

    assertThat(result.errorStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(result.error())
        .isEqualTo("request 2010DCR0001A has no seedlot or veg lot in SPAR");
    verifyNoInteractions(speciesRepository);
  }
}
