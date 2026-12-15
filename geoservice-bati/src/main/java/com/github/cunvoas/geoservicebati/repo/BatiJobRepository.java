package com.github.cunvoas.geoservicebati.repo;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoservicebati.model.BatiJob;
import com.github.cunvoas.geoservicebati.model.BatiJobStatusEnum;

/**
 * File d'attente persistante du batch bâti, isolée dans le schéma {@code bati}.
 */
@Repository
public interface BatiJobRepository extends JpaRepository<BatiJob, Long> {

    List<BatiJob> findByStatusOrderByDemandAsc(BatiJobStatusEnum status, Pageable page);

    Optional<BatiJob> findByLotAndSource(String lot, String source);

    long countByStatus(BatiJobStatusEnum status);

    @Query(nativeQuery = true,
            value = "SELECT * FROM bati.bati_job WHERE status = 1 AND processed <= :processed")
    List<BatiJob> findOnStartUnfinishedProcessed(@Param("processed") Date processed);

    @Query(nativeQuery = true,
            value = "SELECT * FROM bati.bati_job WHERE status = 3 AND processed <= :processed")
    List<BatiJob> findOnErrorAndProcessed(@Param("processed") Date processed);

    @Query(nativeQuery = true,
            value = "SELECT lot, source,"
                    + " COUNT(CASE WHEN status = 0 THEN 1 END) AS to_process,"
                    + " COUNT(CASE WHEN status = 1 THEN 1 END) AS in_process,"
                    + " COUNT(CASE WHEN status = 2 THEN 1 END) AS processed,"
                    + " COUNT(CASE WHEN status = 3 THEN 1 END) AS in_error"
                    + " FROM bati.bati_job GROUP BY lot, source ORDER BY lot, source")
    List<Object[]> getProgressStats();
}
