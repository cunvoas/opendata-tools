package com.github.cunvoas.geoserviceisochrone.service.solver.compute;

import java.util.List;
import java.util.Map;

import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposal;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalWork;

/**
 * Strategy interface to compute park proposals.
 */
public interface ProposalComputationStrategy {
	
    /**
     * @param squaresOnTerritoryMap carreaux du territoire indexés par identifiant
     * @param minSquareMeterPerCapita surface minimale par habitant (m²)
     * @param recoSquareMeterPerCapita surface recommandée par habitant (m²)
     * @param urbanDistance distance OMS en zone urbaine (m)
     * @return propositions de parc calculées
     */
    List<ParkProposal> compute(Map<String, ParkProposalWork> squaresOnTerritoryMap,
                               Double minSquareMeterPerCapita,
                               Double recoSquareMeterPerCapita,
                               Integer urbanDistance);
    
    
    
}
