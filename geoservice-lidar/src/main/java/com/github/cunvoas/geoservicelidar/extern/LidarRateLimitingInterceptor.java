package com.github.cunvoas.geoservicelidar.extern;

import java.io.IOException;

import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import com.google.common.util.concurrent.RateLimiter;

/**
 * Limitation de débit vis-à-vis de l'API publique IGN Géoplateforme ({@code data.geopf.fr}).
 *
 * <p>Les en-têtes observés sur {@code data.geopf.fr/wms-r} annoncent notamment
 * {@code x-ratelimit-limit-second: 1}. Ce limiteur régule le débit sortant et rejoue
 * une seule fois en cas de HTTP 429 en respectant {@code Retry-After}.</p>
 */
public class LidarRateLimitingInterceptor implements ClientHttpRequestInterceptor {

	private static final double DEFAULT_PERMITS_PER_SECOND = 1.0;
	private static final long MAX_RETRY_WAIT_MS = 10_000L;

	private final RateLimiter rateLimiter;

	/**
	 * Seam de test avec {@link RateLimiter} injecté.
	 * @param rateLimiter limiteur de débit
	 */
	LidarRateLimitingInterceptor(RateLimiter rateLimiter) {
		this.rateLimiter = rateLimiter;
	}

	/**
	 * Construit un limiteur au débit configuré (borné à au moins 0,1 req/s).
	 * @param permitsPerSecond nombre maximal de requêtes par seconde
	 */
	public LidarRateLimitingInterceptor(double permitsPerSecond) {
		this(RateLimiter.create(permitsPerSecond > 0 ? permitsPerSecond : DEFAULT_PERMITS_PER_SECOND));
	}

	/**
	 * @return débit configuré en requêtes par seconde
	 */
	double getRate() {
		return rateLimiter.getRate();
	}

	@Override
	public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
			throws IOException {
		rateLimiter.acquire();
		ClientHttpResponse response = execution.execute(request, body);

		if (HttpStatus.TOO_MANY_REQUESTS.equals(response.getStatusCode())) {
			long waitMs = parseRetryAfterMs(response.getHeaders().getFirst("retry-after"));
			if (waitMs > 0) {
				response.close();
				try {
					Thread.sleep(Math.min(waitMs + 50L, MAX_RETRY_WAIT_MS));
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return execution.execute(request, body);
				}
				return execution.execute(request, body);
			}
		}

		return response;
	}

	/**
	 * Interprète l'en-tête {@code Retry-After} (secondes RFC HTTP par défaut, borné).
	 */
	static long parseRetryAfterMs(String headerValue) {
		if (headerValue == null || headerValue.isBlank()) {
			return 0L;
		}
		try {
			long seconds = Long.parseLong(headerValue.trim());
			if (seconds <= 0) {
				return 0L;
			}
			// Si un proxy renvoie exceptionnellement des millisecondes (> 120), traiter comme ms.
			long millis = seconds > 120 ? seconds : seconds * 1000L;
			return Math.min(millis, MAX_RETRY_WAIT_MS);
		} catch (NumberFormatException e) {
			return 0L;
		}
	}
}
