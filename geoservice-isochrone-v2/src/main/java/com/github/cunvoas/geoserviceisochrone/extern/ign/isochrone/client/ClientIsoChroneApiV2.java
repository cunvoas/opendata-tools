package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

import com.github.cunvoas.geoserviceisochrone.model.Coordinate;

import lombok.extern.slf4j.Slf4j;

/**
 * <b>ClientIsoChroneApiV2</b> : Client pour l'appel à l'API isochrone v2 de l'IGN (GéoPlateforme).<br>
 * <br>
 * <b>Fonctionnalités principales :</b>
 * <ul>
 *   <li>Construit et exécute une requête HTTP vers l'API isochrone IGN (v2) pour obtenir une isochrone à partir d'une coordonnée et d'une durée.</li>
 *   <li>Gère la construction de l'URL avec tous les paramètres nécessaires (clé API, ressource, point, durée, profil, etc.).</li>
 *   <li>Utilise RestClient (Spring) pour l'appel HTTP et gère les en-têtes attendus par l'API IGN.</li>
 *   <li>Retourne la réponse brute JSON de l'API.</li>
 * </ul>
 *
 * <b>Dépendances :</b>
 * <ul>
 *   <li>{@link Coordinate} : Coordonnées du point de départ.</li>
 *   <li>RestClient (Spring) : Client HTTP pour Java.</li>
 *   <li>Spring (@Component, @ConditionalOnProperty) pour l'injection et l'activation conditionnelle.</li>
 * </ul>
 *
 * <b>Ressources externes :</b>
 * <ul>
 *   <li>Documentation API isochrone IGN v2 :
 *     <a href="https://geoservices.ign.fr/documentation/services/services-geoplateforme/itineraire#72786">https://geoservices.ign.fr/documentation/services/services-geoplateforme/itineraire#72786</a>
 *     <a href="https://geoservices.ign.fr/documentation/services/services-geoplateforme/isochrone">https://geoservices.ign.fr/documentation/services/services-geoplateforme/isochrone</a>
 *   </li>
 *   <li>Exemple d'utilisation :
 *     <a href="https://geoservices.ign.fr/documentation/services/utilisation-web/exemples/bibiotheque-dacces-calcul-disochrones-et">https://geoservices.ign.fr/documentation/services/utilisation-web/exemples/bibiotheque-dacces-calcul-disochrones-et</a>
 *   </li>
 *   <!-- OkHttp n'est plus utilisé -->
 * </ul>
 *
 * <b>Utilisation :</b>
 * <pre>
 *   ClientIsoChroneApiV2 client = new ClientIsoChroneApiV2();
 *   String json = client.getIsoChrone(new Coordinate(2.337306, 48.849319), "300");
 * </pre>
 *
 * <b>Remarques :</b>
 * <ul>
 *   <li>Le client est activé uniquement si la propriété <code>application.feature-flipping.isochrone-impl</code> vaut <code>ign-api-v2</code>.</li>
 *   <li>La réponse est retournée telle quelle (JSON brut).</li>
 *   <li>En cas d'erreur réseau, la pile d'exception est affichée dans les logs.</li>
 * </ul>
 */
@Component
@Slf4j
@ConditionalOnProperty(
		name="application.feature-flipping.isochrone-impl", 
		havingValue="ign-api-v2")
public class ClientIsoChroneApiV2 implements IsoChroneClientService {

	private static final String URL = "https://data.geopf.fr/navigation/isochrone";
	private static final String USER_AGENT = "geoservice-isochrone-v2";

	private final RestClient restClient;

	/**
	 * Construit le client avec le RestClient Spring.
	 * @param restClient client HTTP Spring
	 */
	@Autowired
	public ClientIsoChroneApiV2(RestClient restClient) {
		this.restClient = restClient;
	}

	@Override
	public String getIsoChrone(Coordinate coordinate, String duration) {
		URI uri = UriComponentsBuilder.fromUriString(URL)
				.queryParam("gp-access-lib", "3.4.1")
				.queryParam("apiKey", "calcul")
				.queryParam("resource", "bdtopo-valhalla")
				.queryParam("point", coordinate.getLongitude() + "," + coordinate.getLatitude())
				.queryParam("costValue", duration)
				.queryParam("direction", "departure")
				.queryParam("costType", "time")
				.queryParam("profile", "pedestrian")
				.queryParam("timeUnit", "second")
				.queryParam("distanceUnit", "meter")
				.queryParam("crs", "EPSG:4326")
				.queryParam("constraints", "")
				.build()
				.toUri();
		String url = uri.toString();
		log.debug(url);

		try {
			String response = restClient.get()
					.uri(uri)
					.accept(MediaType.APPLICATION_JSON)
					.header(HttpHeaders.USER_AGENT, USER_AGENT)
					.retrieve()
					.body(String.class);
			return response;
		} catch (org.springframework.web.client.HttpStatusCodeException e) {
			log.error("HTTP error {} for URL {}: {}", e.getStatusCode(), url, e.getResponseBodyAsString());
			return null;
		} catch (Exception e) {
			log.error("Exception for URL {}: {}", url, e.getMessage(), e);
			return null;
		}
	}

}