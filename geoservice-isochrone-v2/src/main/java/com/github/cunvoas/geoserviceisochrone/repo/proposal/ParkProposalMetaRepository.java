package com.github.cunvoas.geoserviceisochrone.repo.proposal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalMeta;
import com.github.cunvoas.geoserviceisochrone.service.solver.helper.ProposalComputationTypeAlgo;

/**
 * Spring JPA repository.
 */
@Repository 
public interface ParkProposalMetaRepository extends JpaRepository<ParkProposalMeta, Long>{

	/**
	 * Méta-proposition d'une année, commune et algorithme.
	 * @param annee année de la proposition
	 * @param insee code INSEE de la commune
	 * @param typeAlgo type d'algorithme de calcul
	 * @return la méta-proposition trouvée, ou null
	 */
	public ParkProposalMeta findByAnneeAndInseeAndTypeAlgo(Integer annee, String insee, ProposalComputationTypeAlgo typeAlgo);

	/**
	 * Méta-propositions d'une année pour une commune.
	 * @param annee année de la proposition
	 * @param insee code INSEE de la commune
	 * @return liste des méta-propositions
	 */
	public List<ParkProposalMeta> findByAnneeAndInsee(Integer annee, String insee);

	/**
	 * Méta-propositions d'une commune, toutes années confondues.
	 * @param insee code INSEE de la commune
	 * @return liste des méta-propositions
	 */
	public List<ParkProposalMeta> findByInsee(String insee);
	
}
