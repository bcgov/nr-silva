package ca.bc.gov.restapi.results.common.dto;

import ca.bc.gov.restapi.results.common.enums.SparLotType;

/**
 * Domain record for a seedlot or veg lot registered in SPAR.
 *
 * @param lotNumber the seedlot number or veg lot ID
 * @param lotType whether the lot is a seedlot or a veg lot
 * @param vegetationCode the species of the lot (may be null when SPAR does not record it)
 */
public record SeedlotDetails(String lotNumber, SparLotType lotType, String vegetationCode) {}
