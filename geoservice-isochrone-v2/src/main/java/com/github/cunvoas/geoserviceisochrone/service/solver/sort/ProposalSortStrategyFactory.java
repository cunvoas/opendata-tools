package com.github.cunvoas.geoserviceisochrone.service.solver.sort;

/**
 * Abstract factory to obtain a sorting strategy for park proposals.
 */
public final class ProposalSortStrategyFactory {

    /**
     * Interdit l'instanciation de la fabrique.
     */
    private ProposalSortStrategyFactory() {}

    /**
     * Critère de tri des propositions.
     */
    public enum Type {
        DEFICIT,
        PERSONA,
        ACCESSING_SURFACE,
        /** Priorite sur manque de surface * population (impact humain total). */
        MISSING_POPULATION
    }

    /**
     * Crée la stratégie de tri correspondant au type demandé.
     * @param type critère de tri
     * @return stratégie de tri
     * @throws IllegalArgumentException si le type est inconnu
     */
    public static ProposalSortStrategy create(Type type) {
        switch (type) {
            case DEFICIT:
                return new DeficitProposalSortStrategy();
            case PERSONA:
                return new PersonaProposalSortStrategy();
            case ACCESSING_SURFACE:
                return new AccessingSurfaceSortStrategy();
            case MISSING_POPULATION:
                return new MissingPopulationProposalSortStrategy();
            default:
                throw new IllegalArgumentException("Unknown strategy type: " + type);
        }
    }
}
