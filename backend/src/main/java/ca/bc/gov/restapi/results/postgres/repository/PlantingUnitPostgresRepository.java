package ca.bc.gov.restapi.results.postgres.repository;

import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingUnitEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository for the {@code silva.planting_unit} table. */
@Repository
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public interface PlantingUnitPostgresRepository extends JpaRepository<PlantingUnitEntity, Long> {

  /** Returns the planting units of an activity for its active set, ordered by unit number. */
  List<PlantingUnitEntity> findByActivityTreatmentUnitIdAndResultsIndOrderByUnitSeqNoAsc(
      Long activityTreatmentUnitId, String resultsInd);

  /** Returns the {@code results_ind} of an activity, used to select its active planting units. */
  @Query("select atu.resultsInd from ActivityTreatmentUnitEntity atu where atu.id = :atuId")
  Optional<String> findActivityResultsInd(@Param("atuId") Long atuId);

  /**
   * Returns [activity, planting unit] pairs for Planting activities of the opening whose active
   * planting units carry a geometry.
   */
  @Query(
      "select atu, pu from ActivityTreatmentUnitEntity atu, PlantingUnitEntity pu "
          + "where pu.activityTreatmentUnitId = atu.id "
          + "and atu.openingId = :openingId "
          + "and atu.resultsInd = pu.resultsInd "
          + "and atu.silvBaseCode = 'PL' "
          + "and pu.geometry is not null "
          + "order by atu.id, pu.unitSeqNo")
  List<Object[]> findWithGeometryByOpeningId(@Param("openingId") Long openingId);
}
