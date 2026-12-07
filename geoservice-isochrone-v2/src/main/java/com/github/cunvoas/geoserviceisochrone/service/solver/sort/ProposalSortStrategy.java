package com.github.cunvoas.geoserviceisochrone.service.solver.sort;

import java.util.List;
import java.util.Map;

import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalWork;

/**
 * Strategy interface to sort park proposals.
 */
public interface ProposalSortStrategy {
    /**
     * Trie les propositions selon la stratégie.
     * @param carreMap propositions indexées par identifiant de carré
     * @return propositions triées
     */
    List<ParkProposalWork> sort(Map<String, ParkProposalWork> carreMap);
}
