package ca.bc.gov.restapi.results.postgres.enums;

/** How the lot of a planting stock is identified. */
public enum PlantingStockIdentificationMethod {
  /** By seedlot number or veg lot ID. */
  SEEDLOT,
  /** By SPAR sowing request ID, which gives the lot. */
  REQUEST_ID
}
