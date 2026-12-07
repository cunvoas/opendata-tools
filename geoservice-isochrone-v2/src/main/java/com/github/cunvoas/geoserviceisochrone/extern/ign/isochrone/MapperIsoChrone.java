package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto.DtoCoordinate;
import com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto.DtoIsoChrone;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntrance;
import com.github.cunvoas.geoserviceisochrone.util.NumberHelper;

/**
 * mapper.
 */
@Component
public class MapperIsoChrone {

	private static GeometryFactory factory = new GeometryFactory(new PrecisionModel(), 4326);

	private static DateFormat df = new SimpleDateFormat("yyyy-MM-dd");
	
	/**
	 * Convertit une isochrone IGN en polygone JTS.
	 * @param dto réponse isochrone IGN
	 * @return polygone de l'isochrone
	 */
	public Polygon map(DtoIsoChrone dto)  {
		Polygon geom=null;
				
		List<Coordinate> shape = map(dto.getGeometry().getCoordinates());
		geom = factory.createPolygon(shape.toArray(new Coordinate[0]));
		
		return geom;
	}
	
	/**
	 * Renseigne une entrée de parc à partir de la réponse isochrone IGN.
	 * @param model entrée existante, créée si nulle
	 * @param dto réponse isochrone IGN
	 * @return entrée renseignée, model inchangé si dto est nul
	 */
	public ParkEntrance map(ParkEntrance model, DtoIsoChrone dto)  {
		if (dto!=null) {
			if (model==null) {
				model = new ParkEntrance();
			}
			
			model.setUpdateDate(new Date());
			try {
				model.setIgnDate(df.parse(dto.getResourceVersion()));
			} catch (ParseException ignore) {
				model.setIgnDate(new Date());
			}
			
			
			String[] coords = dto.getPoint().split(",");
			Double lat = NumberHelper.toDouble(coords[0]);
			Double lon = NumberHelper.toDouble(coords[1]);
			
			Point point = lat != null && lon != null ? factory.createPoint(new Coordinate(lat, lon)) : null;
			model.setEntrancePoint(point);
			
			List<Coordinate> shape = map(dto.getGeometry().getCoordinates());
//			Polygon polygon = factory.createPolygon(shape.toArray(Coordinate[]::new));
			Polygon polygon = factory.createPolygon(shape.toArray(new Coordinate[0]));
			
			model.setPolygon(polygon);
		}
		
		
		return model;
	}
	
	/**
	 * Convertit une liste de coordonnées DTO en coordonnées JTS.
	 * @param coordinate coordonnées DTO
	 * @return coordonnées JTS dans le même ordre
	 */
	private List<Coordinate> map(List<DtoCoordinate> coordinate ) {
		List<Coordinate> shape = new ArrayList<>();
		
		for (DtoCoordinate coord : coordinate) {
			shape.add(new Coordinate(coord.lat, coord.lon));
		}
		
		return shape;
	}
}
