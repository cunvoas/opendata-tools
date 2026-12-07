package com.github.cunvoas.geoserviceisochrone.extern.gouv.adress;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.github.cunvoas.geoserviceisochrone.extern.gouv.adress.dto.AdressBo;
import com.github.cunvoas.geoserviceisochrone.util.LogSanitizer;

import lombok.extern.slf4j.Slf4j;

/**
 * Implémentation du service de recherche d'adresses utilisant l'API adresse.data.gouv.fr.
 * <p>
 * Cette classe interroge l'API publique française pour obtenir des suggestions d'adresses
 * et les transforme en objets métier via le parseur GeoJSON.
 *
 * @see <a href="https://adresse.data.gouv.fr/api-doc/adresse">Documentation API adresse.data.gouv.fr</a>
 */
@Component
@Slf4j
public class AdresseClientServiceGouvImpl implements AdresseClientService {

	private final AdressGeoJsonParser adressGeoJsonParser;
	private final RestClient restClient;
	private static final String URL = "https://api-adresse.data.gouv.fr/";

	/**
	 * Construit le client avec le parseur d'adresses et le RestClient.
	 * @param adressGeoJsonParser parseur des réponses GeoJSON
	 * @param restClient client HTTP Spring
	 */
	@Autowired
	public AdresseClientServiceGouvImpl(AdressGeoJsonParser adressGeoJsonParser, RestClient restClient) {
		this.adressGeoJsonParser = adressGeoJsonParser;
		this.restClient = restClient;
	}
	
	/**
     * Recherche les adresses via l'API adresse.data.gouv.fr et parse la réponse.
     *
     * @param insee   le code INSEE de la commune
     * @param requete la requête d'adresse
     * @return un ensemble d'adresses trouvées ou null en cas d'erreur de parsing
     */
	@Override
	public Set<AdressBo> getAdresses(String insee, String requete) {
		log.info("insee={}, q={}", LogSanitizer.sanitize(insee), LogSanitizer.sanitize(requete));
		
		//FIX because select2 send an array
		if (requete.indexOf(',')>0) {
			requete = requete.split(",")[1];
		}
		String strResp = this.search(insee, requete);
		
		try {
			log.info("strResp={}",strResp);
			return adressGeoJsonParser.parse(strResp);
			
		} catch (Exception e) {
			log.error("adress not parsable", e);
			return Set.of();
		}
	}
	
	/**
	 * Construit l'URL de recherche d'adresse dans une commune et exécute la requête.
	 * @param insee code INSEE de la commune
	 * @param requete texte de l'adresse
	 * @return réponse JSON brute, ou chaîne vide en cas d'erreur
	 */
	protected String search(String insee, String requete) {
		StringBuilder sb = new StringBuilder(URL);
		sb.append("search/?citycode=").append(insee);
		sb.append("&q=").append(encodeValue(requete));
		log.debug(LogSanitizer.sanitize(sb.toString()));

		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
		headers.set("authority", "data.gouv.fr");
		headers.set(HttpHeaders.USER_AGENT, "curl");

		return this.request(sb.toString(), headers);
	}
	
	/**
	 * Recherche inverse : adresse la plus proche d'un point.
	 * @param lon longitude
	 * @param lat latitude
	 * @return réponse JSON brute, ou chaîne vide en cas d'erreur
	 */
	protected String reverse(String lon, String lat) {
		StringBuilder sb = new StringBuilder(URL);
		sb.append("reverse/?lon=").append(lon);
		sb.append("&lat=").append(lat);
		log.debug(sb.toString());

		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
		headers.set("authority", "data.gouv.fr");
		headers.set(HttpHeaders.USER_AGENT, "curl");

		return this.request(sb.toString(), headers);
	}
	
	
	/**
	 * Exécute une requête GET et retourne le corps en texte.
	 * @param url URL complète
	 * @param headers en-têtes HTTP à envoyer
	 * @return corps de la réponse, ou chaîne vide en cas d'erreur
	 */
	private String request(String url, HttpHeaders headers) {
		try {
			return restClient.get()
					.uri(url)
					.headers(httpHeaders -> httpHeaders.addAll(headers))
					.retrieve()
					.body(String.class);
		} catch (Exception e) {
			log.error("Request failed for url: {}", LogSanitizer.sanitize(url), e);
			return "";
		}
	}
	
	/**
	 * Encode une valeur pour l'inclure dans une URL (UTF-8).
	 * @param value valeur à encoder
	 * @return valeur encodée
	 */
	private String encodeValue(String value) {
	    try {
			return URLEncoder.encode(value, StandardCharsets.UTF_8.toString());
		} catch (UnsupportedEncodingException e) {
			return value.replaceAll(" ", "%20");
		}
	}

}