package ca.bc.gov.restapi.results.postgres.entity.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.With;
import org.locationtech.jts.geom.Geometry;

/**
 * Entity for silva.planting_unit — a planting unit of a Planting activity, grouping its planting
 * stock with the planted area and the optional unit polygon. {@code resultsInd} is 'N' for the
 * planned set and 'Y' for the actual set.
 */
@Data
@Builder
@With
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(schema = "silva", name = "planting_unit")
public class PlantingUnitEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "planting_unit_id")
  private Long id;

  @Column(name = "activity_treatment_unit_id", nullable = false)
  private Long activityTreatmentUnitId;

  @Column(name = "results_ind", length = 1, nullable = false)
  private String resultsInd;

  @Column(name = "unit_seq_no", nullable = false)
  private Integer unitSeqNo;

  @Column(name = "planted_area", precision = 11, scale = 1, nullable = false)
  private BigDecimal plantedArea;

  @Column(name = "geometry", columnDefinition = "geometry(geometry, 3005)")
  private Geometry geometry;

  @Column(name = "feature_area", precision = 11, scale = 4)
  private BigDecimal featureArea;

  @Column(name = "feature_perimeter", precision = 11, scale = 4)
  private BigDecimal featurePerimeter;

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
