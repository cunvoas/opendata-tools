package com.github.cunvoas.geoserviceisochrone.repo.proposal.manual;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.proposal.manual.ManualParkProposalMeta;

/**
 * Accès aux méta-propositions de parc manuelles.
 */
@Repository
public interface ManualParkProposalMetaRepository extends JpaRepository<ManualParkProposalMeta, Long> {

    /**
     * Recherche la méta-proposition d'une année pour une commune.
     *
     * @param annee année de la proposition
     * @param insee code INSEE de la commune
     * @return la méta-proposition trouvée, ou null
     */
    ManualParkProposalMeta findByAnneeAndInsee(Integer annee, String insee);
}
