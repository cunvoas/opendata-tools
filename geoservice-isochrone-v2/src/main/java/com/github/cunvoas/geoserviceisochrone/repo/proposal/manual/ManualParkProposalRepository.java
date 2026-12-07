package com.github.cunvoas.geoserviceisochrone.repo.proposal.manual;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.proposal.manual.ManualParkProposal;

/**
 * Accès aux propositions de parc manuelles.
 */
@Repository
public interface ManualParkProposalRepository extends JpaRepository<ManualParkProposal, Long> {

    /**
     * Retourne les propositions d'une méta-proposition, les plus récentes en premier.
     *
     * @param idMeta identifiant de la méta-proposition
     * @return liste des propositions triées par date de création décroissante
     */
    List<ManualParkProposal> findByIdMetaOrderByCreatedDateDesc(Long idMeta);

    /**
     * Retourne les propositions ayant un contour géométrique renseigné.
     *
     * @return liste des propositions avec contour
     */
    List<ManualParkProposal> findByContourNotNull();

    /**
     * Retourne les propositions sans contour géométrique.
     *
     * @return liste des propositions sans contour
     */
    List<ManualParkProposal> findByContourIsNull();
}
