package ca.bc.gov.restapi.results.common.dto;

/**
 * Domain record for an item of a SPAR sowing request and the lot it is grown from.
 *
 * @param requestSkey the SPAR surrogate key of the request
 * @param itemId the item of the request (A, B, ...)
 * @param seedlotNumber the seedlot of the item, or null when it is grown from a veg lot or none
 * @param vegLotId the veg lot of the item, or null when it is grown from a seedlot or none
 * @param vegetationCode the species of the lot (may be null)
 */
public record SparRequestSummary(
    Long requestSkey,
    String itemId,
    String seedlotNumber,
    String vegLotId,
    String vegetationCode) {}
