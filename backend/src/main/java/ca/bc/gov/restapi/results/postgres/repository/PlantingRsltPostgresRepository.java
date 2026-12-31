package ca.bc.gov.restapi.results.postgres.repository;

import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingRsltEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingRsltEntityId;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository for the {@code silva.planting_rslt} table. */
@Repository
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public interface PlantingRsltPostgresRepository
    extends JpaRepository<PlantingRsltEntity, PlantingRsltEntityId> {

  /** Returns the planting stocks belonging to planting units for an activity's active set. */
  @Query(
      nativeQuery = true,
      value =
          """
          SELECT
            pr.planting_unit_id AS planting_unit_id,
            pr.silv_tree_species_code AS species_code,
            stsc.description AS species_name,
            pr.number_planted AS planted_number,
            COALESCE(pr.planted_no_beyond_xfer_limit, 0) AS number_beyond_transfer_limit,
            CASE
              WHEN pr.climate_based_seed_xfer_ind = 'Y' THEN 'true'
              ELSE 'false'
            END AS cbst,
            CASE
              WHEN pr.request_skey IS NOT NULL AND sr.request_skey IS NOT NULL
              THEN CAST(sr.sowing_year AS text) || ou.org_unit_code || LPAD(CAST(sr.request_sequence AS text), 4, '0') || COALESCE(pr.item_id, 'A')
              ELSE NULL
            END AS request_id,
            COALESCE(pr.seedlot_number, pr.veg_lot_id) AS lot,
            pr.bid_price_per_tree AS bid_price_per_tree
          FROM planting_rslt pr
          LEFT JOIN silv_tree_species_code stsc ON stsc.silv_tree_species_code = pr.silv_tree_species_code
          LEFT JOIN spar_request sr ON sr.request_skey = pr.request_skey
          LEFT JOIN org_unit ou ON ou.org_unit_no = sr.org_unit_no
          WHERE pr.activity_treatment_unit_id = :atuId
            AND pr.results_ind = :resultsInd
            AND pr.planting_unit_id IS NOT NULL
          ORDER BY pr.plant_rslt_seq_no
          """)
  List<PlantingUnitStockProjection> findPlantingUnitStocks(
      @Param("atuId") Long atuId, @Param("resultsInd") String resultsInd);
}
