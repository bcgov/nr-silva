package ca.bc.gov.restapi.results.postgres.dto;

import ca.bc.gov.restapi.results.common.enums.SparLotType;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * An item of a SPAR sowing request, with the lot it is grown from and the species it gives.
 *
 * @param requestId the normalized request ID, including the item
 * @param lotNumber the seedlot number or veg lot ID of the request
 * @param lotType whether the lot is a seedlot or a veg lot
 * @param speciesCode the tree species of the lot
 * @param speciesDescription the description of the species
 */
public record SparRequestDto(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2010DCR0001A")
        String requestId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "63155") String lotNumber,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SparLotType lotType,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "PLI") String speciesCode,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "lodgepole pine")
        String speciesDescription) {}
