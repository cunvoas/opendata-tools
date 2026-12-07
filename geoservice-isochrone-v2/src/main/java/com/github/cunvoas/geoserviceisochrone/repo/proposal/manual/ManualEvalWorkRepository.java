package com.github.cunvoas.geoserviceisochrone.repo.proposal.manual;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.proposal.manual.ManualEvalWork;

/**
 * Accès aux évaluations de travaux des propositions manuelles.
 */
@Repository
public interface ManualEvalWorkRepository extends JpaRepository<ManualEvalWork, Long> {

    /**
     * Retourne les évaluations d'une méta-proposition, triées par identifiant Inspire.
     *
     * @param idMeta identifiant de la méta-proposition
     * @return liste des évaluations
     */
    List<ManualEvalWork> findByIdMetaOrderByIdInspire(Long idMeta);

    /**
     * Supprime les évaluations d'une méta-proposition.
     *
     * @param idMeta identifiant de la méta-proposition
     */
    void deleteByIdMeta(Long idMeta);
}
