package com.github.cunvoas.geoserviceisochrone.service.solver.helper;

import java.util.List;

import com.github.cunvoas.geoserviceisochrone.service.solver.compute.Genetic1Strategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.IterativeComputationDBSCANStrategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.IterativeComputationDeficit2Strategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.IterativeComputationPopulation1Strategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.LeastSquaresNeighbour2Strategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.ProposalComputationStrategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.Solver3ComputationStrategy;

/**
 * Abstract factory to create computation strategy (iterative or solver).
 */
public final class ProposalComputationStrategyFactory {

    /**
	 * Interdit l'instanciation de la fabrique.
	 */
	private ProposalComputationStrategyFactory() {}

    
    /**
	 * Types d'algorithmes proposés à l'utilisateur.
	 * @return liste des types disponibles
	 */
	public static List<ProposalComputationTypeAlgo> getAvailableTypes() {
        return List.of(
            ProposalComputationTypeAlgo.ITERATIVE_2,
            ProposalComputationTypeAlgo.ITERATIVE_3,
            ProposalComputationTypeAlgo.ITERATIVE_DBSCAN,
            ProposalComputationTypeAlgo.PPC_3,
            ProposalComputationTypeAlgo.CHI2_6,
            ProposalComputationTypeAlgo.GENETIC_7
        );
    }
    
    /**
	 * Crée la stratégie de calcul correspondant au type demandé.
	 * @param type type d'algorithme
	 * @param minParkSurface surface minimale d'un parc (m²)
	 * @return stratégie de calcul
	 * @throws IllegalArgumentException si le type est inconnu
	 */
	public static ProposalComputationStrategy create(ProposalComputationTypeAlgo type, double minParkSurface) {
        switch (type) {
            case ITERATIVE_2:
                return new IterativeComputationDeficit2Strategy(minParkSurface);
            case ITERATIVE_3:
                return new IterativeComputationPopulation1Strategy(minParkSurface);
            case ITERATIVE_DBSCAN:
                return new IterativeComputationDBSCANStrategy(minParkSurface);
            case PPC_3:
                return new Solver3ComputationStrategy();
            case CHI2_6:
                return new LeastSquaresNeighbour2Strategy();
            case GENETIC_7:
                return new Genetic1Strategy(minParkSurface);
             default:
                throw new IllegalArgumentException("Unknown computation strategy type: " + type);
        }
    }
}
