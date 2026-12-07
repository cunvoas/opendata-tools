package com.github.cunvoas.geoserviceisochrone.exception;

/**
 * Exception levée lors d'erreurs liées aux refresh tokens JWT.
 */
public class JwtRefreshTokenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message description de l'erreur
     */
    public JwtRefreshTokenException(String message) {
        super(message);
    }

    /**
     * @param message description de l'erreur
     * @param cause exception d'origine
     */
    public JwtRefreshTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
