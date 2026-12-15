package ca.bc.gov.restapi.results.postgres.dto;

import ca.bc.gov.restapi.results.postgres.enums.PlantingStockIdentificationMethod;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * A planting stock of a planting unit. The species is not sent: it comes from the lot in SPAR.
 *
 * @param method whether the lot is identified by seedlot number or by SPAR request ID
 * @param seedlotNumber the seedlot number or veg lot ID; required when the method is SEEDLOT
 * @param requestId the SPAR request ID (e.g. 2006DCR0001A); required when the method is
 *     REQUEST_ID
 * @param numberPlanted the number of trees planted; greater than 0 unless the activity does not
 *     plant trees
 * @param numberBeyondTransferLimit optional number of trees planted beyond the seed transfer limit;
 *     at most the number planted
 */
public record CreatePlantingStockDto(
    @NotNull PlantingStockIdentificationMethod method,
    String seedlotNumber,
    String requestId,
    @NotNull @PositiveOrZero @Max(9_999_999_999L) Long numberPlanted,
    @PositiveOrZero @Max(9_999_999_999L) Long numberBeyondTransferLimit) {}
