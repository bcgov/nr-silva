package ca.bc.gov.restapi.results.postgres.repository;

import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingRsltEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingRsltEntityId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for the {@code silva.planting_rslt} table. */
@Repository
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public interface PlantingRsltPostgresRepository
    extends JpaRepository<PlantingRsltEntity, PlantingRsltEntityId> {}
