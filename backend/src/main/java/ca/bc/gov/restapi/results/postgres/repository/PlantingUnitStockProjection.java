package ca.bc.gov.restapi.results.postgres.repository;

import ca.bc.gov.restapi.results.common.projection.activity.OpeningActivitySpeciesProjection;

/** Planting stock projection linked to its owning Silva planting unit. */
public interface PlantingUnitStockProjection extends OpeningActivitySpeciesProjection {

  Long getPlantingUnitId();
}
