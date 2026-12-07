package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto.DtoConstraint;
import com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto.DtoCoordinate;
import com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto.DtoIsoChrone;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * json parser.
 */
@Component
@Slf4j
public class DtoIsoChroneParser {

	private final ObjectMapper objectMapper;
	
	/**
	 * Construit le parseur avec le mapper JSON Spring.
	 * @param objectMapper mapper JSON à utiliser
	 */
	@Autowired
	public DtoIsoChroneParser(ObjectMapper objectMapper) {
		super();
		this.objectMapper = objectMapper;
	}

	/**
	 * Désérialise une réponse isochrone JSON en DTO.
	 * @param json contenu JSON à lire
	 * @return DTO désérialisé
	 */
	public DtoIsoChrone parseIsoChrone(String json) {
		return objectMapper.readValue(json, DtoIsoChrone.class);
	}

	/**
	 * Sérialise un DTO isochrone en JSON.
	 * @param dto DTO à sérialiser
	 * @return représentation JSON
	 */
	public String format(DtoIsoChrone dto) {
		return objectMapper.writeValueAsString(dto);
	}

	/**
	 * Parse IGN response to DTO.
	 * @param json réponse JSON de l'API IGN
	 * @return DTO isochrone construit à partir du JSON
	 * @throws JsonMappingException
	 * @throws JsonProcessingException
	 */
	public DtoIsoChrone parseBasicIsoChrone(String json) {
		DtoIsoChrone dto = new DtoIsoChrone();

		JSONObject isochrone = new JSONObject(json);
		dto.setPoint(isochrone.getString("point"));
		dto.setResourceVersion(isochrone.getString("resourceVersion"));
		dto.setCostType(isochrone.getString("costType"));
		dto.setCostValue(isochrone.getInt("costValue"));
		dto.setTimeUnit(isochrone.getString("timeUnit"));
		dto.setProfile(isochrone.getString("profile"));

		JSONObject geometry = isochrone.getJSONObject("geometry");
		dto.getGeometry().setType(geometry.getString("type"));

		
		try {
			JSONArray coordinates = geometry.getJSONArray("coordinates");
			for (int i = 0; i < coordinates.length(); i++) {

				JSONArray sub = (JSONArray) coordinates.get(i);
				for (int j = 0; j < sub.length(); j++) {
					try {
						JSONArray coord = (JSONArray) sub.get(j);
						DtoCoordinate dtoCoord = new DtoCoordinate(coord.getDouble(0), coord.getDouble(1));
						dto.getGeometry().getCoordinates().add(dtoCoord);
					} catch (JSONException e) {
						log.debug("parse coords", e);
					}
				}
			}
		} catch (JSONException retry) {
			log.info("multi geometries", retry );
			
			// try to pase collections of geometries
			try {
				JSONArray geometries = geometry.getJSONArray("geometries");
				for (int i = 0; i < geometries.length(); i++) {

					JSONObject geoms = (JSONObject) geometries.get(i);
					if ("Polygon".equals(geoms.get("type"))) {
						JSONArray coordinates = geoms.getJSONArray("coordinates");
						for (int ii = 0; ii < coordinates.length(); ii++) {

							JSONArray sub = (JSONArray) coordinates.get(ii);
							for (int j = 0; j < sub.length(); j++) {
								try {
									JSONArray coord = (JSONArray) sub.get(j);
									DtoCoordinate dtoCoord = new DtoCoordinate(coord.getDouble(0), coord.getDouble(1));
									dto.getGeometry().getCoordinates().add(dtoCoord);
								} catch (JSONException e) {
									log.debug("parse coords", e);
								}
							}
						}
					}
				}
			} catch (JSONException ignore2) {
				log.info("multi geometries fails",ignore2);
			}
		}

		

		JSONArray constraints = isochrone.getJSONArray("constraints");
		if (constraints != null) {
			for (int i = 0; i < constraints.length(); i++) {
				JSONObject constraint = (JSONObject) constraints.get(i);

				DtoConstraint dtoConstraint = new DtoConstraint();
				dtoConstraint.setType(constraint.getString("type"));
				dtoConstraint.setKey(constraint.getString("key"));
				dtoConstraint.setOperator(constraint.getString("operator"));
				dtoConstraint.setValue(constraint.getString("value"));

				dto.getConstraints().add(dtoConstraint);
			}
		}

		return dto;
	}

}
