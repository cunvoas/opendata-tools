package com.github.cunvoas.geoserviceisochrone.controller.mvc;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.github.cunvoas.geoserviceisochrone.model.admin.Contributeur;
import com.github.cunvoas.geoserviceisochrone.model.admin.ContributeurRole;

import lombok.extern.slf4j.Slf4j;

/**
 * Contrôleur de gestion des erreurs (advice).
 * <p>
 * Cette classe permet d'intercepter les exceptions non gérées dans l'application MVC
 * et d'afficher une page d'erreur personnalisée avec le message d'erreur et le statut HTTP.
 * </p>
 */
@ControllerAdvice
@Slf4j
public class ErrorController  extends ResponseEntityExceptionHandler{

    @Value("${application.feature-flipping.show-stacktrace-on-error:false}")
    private boolean showStacktraceOnError;

    private final MessageSource messageSource;

    /**
     * Constructeur d'injection du gestionnaire d'erreurs.
     * @param messageSource source des libellés de statut HTTP
     */
    public ErrorController(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

	/**
	 * Affiche la page d'erreur 403 pour un accès refusé.
	 * @param throwable exception levée
	 * @param model modèle de la vue
	 * @return nom de la vue d'erreur
	 */
	@ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
	@ResponseStatus(HttpStatus.FORBIDDEN)
	public String accessDenied(final Throwable throwable, final Model model) {
		log.warn("Access denied: {}", throwable.getMessage());
		HttpStatus status = HttpStatus.FORBIDDEN;
		String statusLabel = messageSource.getMessage("http.status." + status.value(),
			null, "HTTP " + status.value(), LocaleContextHolder.getLocale()
		);
		model.addAttribute("errorMessage", statusLabel);
		model.addAttribute("exception", throwable.getClass().getName());
		model.addAttribute("trace", "");
		model.addAttribute("httpStatus", status);
		model.addAttribute("status", status.value());
		model.addAttribute("httpStatusLabel", statusLabel);
		model.addAttribute("showStacktrace", false);
		return "error";
	}

	/**
	 * Gestionnaire d'exception générique.
	 * <p>
	 * Capture toute exception non gérée et affiche la page d'erreur avec le message associé.
	 * </p>
	 * @param throwable l'exception levée
	 * @param model le modèle pour la vue
	 * @return la vue "error"
	 */
	@ExceptionHandler(Throwable.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String exception(final Throwable throwable, final Model model) {
        log.error("Exception during execution of SpringSecurity application", throwable);
        String errorMessage = (throwable != null ? throwable.getMessage() : "Unknown error");
        String stackTrace = getStackTrace(throwable);

        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        String statusLabel = messageSource.getMessage("http.status." + status.value(),
            null, "HTTP " + status.value(), LocaleContextHolder.getLocale()
        );

        boolean isAdmin = false;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Contributeur contrib) {
            isAdmin = ContributeurRole.ADMINISTRATOR.equals(contrib.getRole());
        }

        boolean showDetails = showStacktraceOnError && isAdmin;
        model.addAttribute("errorMessage", showDetails ? errorMessage : statusLabel);
        model.addAttribute("exception", showDetails && throwable != null ? throwable.getClass().getName() : "");
        model.addAttribute("trace", showDetails ? stackTrace : "");
        model.addAttribute("httpStatus", status);
        model.addAttribute("status", status.value());
        model.addAttribute("httpStatusLabel", statusLabel);
        model.addAttribute("showStacktrace", showDetails);

        return "error";
    }
    
    /**
     * Convertit une exception en sa représentation sous forme de string (stack trace).
     * @param throwable l'exception
     * @return la stack trace en string
     */
    private String getStackTrace(Throwable throwable) {
        if (throwable == null) {
            return "";
        }
        StringWriter sw = new StringWriter();
        throwable.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

}