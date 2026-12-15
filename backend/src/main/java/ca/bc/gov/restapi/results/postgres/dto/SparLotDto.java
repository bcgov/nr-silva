package ca.bc.gov.restapi.results.postgres.dto;

import ca.bc.gov.restapi.results.common.enums.SparLotType;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A seedlot or veg lot found in SPAR, with the species it gives.
 *
 * @param lotNumber the normalized seedlot number or veg lot ID
 * @param lotType whether the lot is a seedlot or a veg lot
 * @param speciesCode the tree species of the lot
 * @param speciesDescription the description of the species
 */
public record SparLotDto(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "63155") String lotNumber,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SparLotType lotType,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "PLI") String speciesCode,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "lodgepole pine")
        String speciesDescription) {}
