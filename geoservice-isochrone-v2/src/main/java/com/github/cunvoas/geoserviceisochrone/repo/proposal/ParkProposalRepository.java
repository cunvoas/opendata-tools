package com.github.cunvoas.geoserviceisochrone.repo.proposal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.isochrone.InseeCarre200mComputedId;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposal;
import com.github.cunvoas.geoserviceisochrone.service.solver.helper.ProposalComputationTypeAlgo;

/**
 * Spring JPA repository.
 */
@Repository
public interface ParkProposalRepository extends JpaRepository<ParkProposal, InseeCarre200mComputedId>{

	/** 
	 * Liste les propositions de parcs pour un meta.
	 * @param meta identifiant de la proposition
	 * @return liste des propositions de parcs
	 */
	public List<ParkProposal> findParkProposalByIdMeta(Long meta);	
	/**
	 * Supprime les propositions de parcs associées à un meta.
	 * @param meta identifiant de la proposition
	 */
	@Query("DELETE FROM park_proposal pp WHERE idMeta=?1")
	public void deleteByIdMeta(Long meta);
	
	/** 
	 * findParkProposalInMapArea.
	 * @return list of ParkArea
	 */
	@Query(nativeQuery = true, 
			   value = "SELECT pp.* FROM park_proposal pp WHERE annee=?1 and ST_Intersects(pp.centre, ?2) and id_meta in (SELECT pm.id from park_proposal_meta WHERE pa.annne=?1 AND pa.type_algo=?3)")
	public List<ParkProposal> findParkProposalInMapArea(Integer annee, String sPolygon, ProposalComputationTypeAlgo meta );
	
}
