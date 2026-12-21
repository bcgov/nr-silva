package ca.bc.gov.restapi.results.postgres.endpoint;

import ca.bc.gov.restapi.results.postgres.dto.SparLotDto;
import ca.bc.gov.restapi.results.postgres.dto.SparRequestDto;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Looks up planting stock in SPAR, so a seedlot or request ID can be validated while an activity
 * is entered. The create activity endpoint validates them again.
 */
@RestController
@RequestMapping(value = "/api/spar", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class SparEndpoint {

  private final PlantingLotService plantingLotService;

  /** Finds a seedlot or veg lot and its species. */
  @GetMapping("/lots/{lotNumber}")
  @Operation(
      summary = "Find a seedlot or veg lot",
      description =
          "A numeric lot number is a seedlot, padded with leading zeros to 5 digits; a lot number "
              + "starting with V is a veg lot, padded with trailing zeros to 5 characters. Returns "
              + "the lot and the species it gives.")
  @ApiResponse(responseCode = "200", description = "Lot found")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid lot number, or the lot has no valid tree species",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Lot not found in SPAR",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "503",
      description = "SPAR is unavailable",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  public SparLotDto getLot(
      @Parameter(description = "Seedlot number or veg lot ID", example = "63155") @PathVariable
          String lotNumber) {
    PlantingLotService.ResolvedLot lot = plantingLotService.findLot(lotNumber).orElseThrow();
    return new SparLotDto(
        lot.lotNumber(), lot.lotType(), lot.speciesCode(), lot.speciesDescription());
  }

  /** Finds an item of a sowing request, the lot it is grown from and its species. */
  @GetMapping("/requests/{requestId}")
  @Operation(
      summary = "Find a sowing request",
      description =
          "The request ID is the sowing year, the org unit code, the request number and an "
              + "optional item, which defaults to A (e.g. 2006DCR0001A). Returns the lot of the "
              + "request and the species it gives.")
  @ApiResponse(responseCode = "200", description = "Request found")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid request ID, or the request has no lot with a valid tree species",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Request not found in SPAR",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "503",
      description = "SPAR is unavailable",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  public SparRequestDto getRequest(
      @Parameter(description = "SPAR request ID", example = "2006DCR0001A") @PathVariable
          String requestId) {
    PlantingLotService.ResolvedLot lot = plantingLotService.findRequest(requestId).orElseThrow();
    return new SparRequestDto(
        lot.requestId(),
        lot.lotNumber(),
        lot.lotType(),
        lot.speciesCode(),
        lot.speciesDescription());
  }
}
