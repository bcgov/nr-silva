package ca.bc.gov.restapi.results.postgres.entity.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.With;

/**
 * Entity for silva.planting_rslt — a planting stock of a Planting activity. {@code resultsInd} is
 * 'N' for the planned set and 'Y' for the actual set.
 *
 * <p>Silva does not record the climate based seed transfer (CBST) flag nor a bid price, so {@code
 * climate_based_seed_xfer_ind} and {@code bid_price_per_tree} are not mapped and keep their
 * database defaults.
 */
@Data
@Builder
@With
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(schema = "silva", name = "planting_rslt")
@IdClass(PlantingRsltEntityId.class)
public class PlantingRsltEntity {

  @Id
  @Column(name = "activity_treatment_unit_id")
  private Long activityTreatmentUnitId;

  @Id
  @Column(name = "results_ind", length = 1)
  private String resultsInd;

  @Id
  @Column(name = "plant_rslt_seq_no")
  private Integer plantRsltSeqNo;

  @Column(name = "planting_unit_id")
  private Long plantingUnitId;

  @Column(name = "silv_tree_species_code", length = 8, nullable = false)
  private String silvTreeSpeciesCode;

  @Column(name = "number_planted")
  private Long numberPlanted;

  @Column(name = "planted_no_beyond_xfer_limit")
  private Long plantedNoBeyondXferLimit;

  @Column(name = "seedlot_number", length = 5)
  private String seedlotNumber;

  @Column(name = "veg_lot_id", length = 5)
  private String vegLotId;

  @Column(name = "request_skey")
  private Long requestSkey;

  @Column(name = "item_id", length = 1)
  private String itemId;

  @Column(name = "entry_userid", length = 30, nullable = false)
  private String entryUserId;

  @Column(name = "entry_timestamp", nullable = false)
  private LocalDateTime entryTimestamp;

  @Column(name = "update_userid", length = 30, nullable = false)
  private String updateUserId;

  @Column(name = "update_timestamp", nullable = false)
  private LocalDateTime updateTimestamp;

  @Column(name = "revision_count", nullable = false)
  private Integer revisionCount;
}
