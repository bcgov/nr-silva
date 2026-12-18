package ca.bc.gov.restapi.results.common.enums;

/** Kind of lot registered in SPAR that planting stock comes from. */
public enum SparLotType {
  /** Seed lot, identified by a numeric seedlot number (e.g. 63155). */
  SEEDLOT,
  /** Vegetative lot, identified by a veg lot ID starting with 'V' (e.g. V0012). */
  VEG_LOT
}
