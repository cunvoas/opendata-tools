package com.github.cunvoas.geoserviceisochrone.extern.vegetation;

/**
 * Quota mensuel d'appels à l'API Statistical CDSE épuisé.
 */
public class NdviQuotaExceededException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Construit l'exception avec le quota mensuel atteint.
     * @param monthlyQuota quota mensuel configuré
     */
    public NdviQuotaExceededException(int monthlyQuota) {
        super("Quota mensuel NDVI atteint (" + monthlyQuota + " requêtes)");
    }
}
