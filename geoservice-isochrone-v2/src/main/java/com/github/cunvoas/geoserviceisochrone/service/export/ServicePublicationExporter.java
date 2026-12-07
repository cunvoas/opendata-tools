package com.github.cunvoas.geoserviceisochrone.service.export;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.Polygonal;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.GeoJsonCadastreController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.NdviController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.NdviController.NdviSummaries;
import com.github.cunvoas.geoserviceisochrone.controller.rest.analytics.Stat;
import com.github.cunvoas.geoserviceisochrone.controller.rest.analytics.StatsSurfaceJson;
import com.github.cunvoas.geoserviceisochrone.model.geojson.GeoJsonRoot;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Cadastre;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.model.opendata.InseeDensiteCommune;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Region;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CadastreRepository;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.CityDto;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.CommunauteCommuneDto;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.RegionDto;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.TerritoiresIndex;
import com.github.cunvoas.geoserviceisochrone.service.map.GeoMapServiceV2;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.exc.StreamWriteException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;

/**
 * Service métier pour l'exportation des données de publication (GeoJSON, IRIS, etc.).
 * Permet de générer et d'écrire les fichiers nécessaires à la publication des données géographiques.
 */
@Service
@Slf4j
public class ServicePublicationExporter {

	private static GeometryFactory factory = new GeometryFactory(new PrecisionModel(), 4326);

	private ObjectMapper objectMapper;
	/**
	 * Constructeur du service d'exportation de publication.
	 * Initialise la configuration de l'ObjectMapper pour la sérialisation/désérialisation JSON.
	 */
	@Autowired
    public ServicePublicationExporter(ObjectMapper objectMapper,
            ApplicationBusinessProperties applicationBusinessProperties,
            ServiceReadReferences serviceReadReferences,
            CadastreRepository cadastreRepository,
            GeoJsonCadastreController geoJsonCadastreController,
            GeoMapServiceV2 geoMapServiceV2,
            NdviController ndviController) {
        this.objectMapper = objectMapper;
        this.applicationBusinessProperties = applicationBusinessProperties;
        this.serviceReadReferences = serviceReadReferences;
        this.cadastreRepository = cadastreRepository;
        this.geoJsonCadastreController = geoJsonCadastreController;
        this.geoMapServiceV2 = geoMapServiceV2;
        this.ndviController = ndviController;
    }

	private final ApplicationBusinessProperties applicationBusinessProperties;
	
	private final ServiceReadReferences serviceReadReferences;
	
    private final CadastreRepository cadastreRepository;
    
	private final GeoJsonCadastreController geoJsonCadastreController;
	
	private final GeoMapServiceV2 geoMapServiceV2;

	private final NdviController ndviController;
	


	/**
	 * Écrit les fichiers GeoJSON pour les IRIS INSEE de chaque communauté de communes et chaque année configurée.
	 * Crée les dossiers nécessaires et génère les fichiers à l'emplacement défini dans la configuration.
	 *
	 * @throws StreamWriteException en cas d'erreur d'écriture du flux
	 * @throws DatabindException en cas d'erreur de mapping des données
	 * @throws IOException en cas d'erreur d'entrée/sortie
	 */
	public void writeGeoJsonIris() throws StreamWriteException, DatabindException, IOException {

		Integer[] tAnnees = applicationBusinessProperties.getInseeAnnees();
		
		List<CommunauteCommune> lc2c = serviceReadReferences.getCommunauteCommune();
		for (CommunauteCommune com2co : lc2c) {

			for (int i = 0; i < tAnnees.length; i++) {
				Integer annee=tAnnees[i];
				this.writeGeoJsonIris(com2co, annee);
			}
		}
	}
	
	/**
	 * Écrit les IRIS d'un EPCI pour une année, si des contours existent.
	 * @param com2co communauté de communes
	 * @param annee année de référence
	 */
	public void writeGeoJsonIris(CommunauteCommune com2co, Integer annee) throws StreamWriteException, DatabindException, IOException {
		
		String path = applicationBusinessProperties.getJsonFileFolder()+"/geojson/iris/"+String.valueOf(com2co.getId());
		File file = new File(path);
		file.mkdirs();
		
		// check if park data was changed !
		// TODO
		
		GeoJsonRoot geojson = geoMapServiceV2.findAllIrisByCommunauteCommune(com2co, annee);
		if (geojson!=null && !geojson.getFeatures().isEmpty()) {
			file = new File(path+"/iris_"+String.valueOf(annee)+"_"+String.valueOf(com2co.getId())+".json");
			objectMapper.writeValue(file, geojson);
		}
	}
	
	/**
	 * Write INSEE files.
	 * @param com2co Communaute de Commune
	 * @param annee annee
	 * @throws StreamWriteException
	 * @throws DatabindException
	 * @throws IOException
	 */
	public void writeGeoJsonCarreaux(CommunauteCommune com2co, Integer annee) throws StreamWriteException, DatabindException, IOException {
		
		String path = applicationBusinessProperties.getJsonFileFolder()+"/geojson/carres/"+String.valueOf(com2co.getId());
		File file = new File(path);
		file.mkdirs();
		
		// check if park data are changed !
		// TODO
		
		GeoJsonRoot geojson = geoMapServiceV2.findAllCarreByCommunauteCommune(com2co, annee);
		if (geojson!=null && !geojson.getFeatures().isEmpty()) {
			file = new File(path+"/carre_"+String.valueOf(annee)+"_"+String.valueOf(com2co.getId())+".json");
			objectMapper.writeValue(file, geojson);
		}
	}
	
	
	/**
	 * Write INSEE files.
	 * @throws StreamWriteException ex
	 * @throws DatabindException ex
	 * @throws IOException ex
	 */
	public void writeGeoJsonCarreauxAll() throws StreamWriteException, DatabindException, IOException {
		File file = new File(applicationBusinessProperties.getJsonFileFolder()+"/geojson/carres");
		file.mkdirs();

		Integer[] tAnnees = applicationBusinessProperties.getInseeAnnees();
		
		List<CommunauteCommune> lc2c = serviceReadReferences.getCommunauteCommune();
		for (CommunauteCommune com2co : lc2c) {

			for (int i = 0; i < tAnnees.length; i++) {
				Integer annee=tAnnees[i];
				this.writeGeoJsonCarreaux(com2co, annee);
			}	
		}
	}
	
	/**
	 * Écrit les JSON NDVI publics d'un EPCI pour une année : un fichier pour l'EPCI et un par commune
	 * ayant des mesures (une commune sans fichier est affichée « NDVI non disponible » par le front).
	 * @param com2co communauté de communes
	 * @param annee année de référence
	 * @return les fichiers écrits : celui de l'EPCI, puis ceux des communes
	 * @throws IOException en cas d'erreur d'écriture
	 */
	public List<File> writeNdviJson(CommunauteCommune com2co, Integer annee) throws IOException {
		List<File> written = new ArrayList<>();
		String path = applicationBusinessProperties.getJsonFileFolder()+"/data/ndvi/"+String.valueOf(com2co.getId());
		File folder = new File(path);
		folder.mkdirs();

		NdviSummaries summaries = ndviController.summaries(annee, com2co.getId());
		File file = new File(folder, "ndvi_"+String.valueOf(annee)+"_"+String.valueOf(com2co.getId())+".json");
		objectMapper.writeValue(file, summaries);
		written.add(file);

		for (City city : com2co.getCities()) {
			NdviSummaries citySummaries = ndviController.summaries(annee, null, city.getInseeCode());
			if (citySummaries.withNdvi() == 0) {
				continue;
			}
			File cityFolder = new File(folder, city.getInseeCode());
			cityFolder.mkdirs();
			File cityFile = new File(cityFolder, "ndvi_"+String.valueOf(annee)+"_"+city.getInseeCode()+".json");
			objectMapper.writeValue(cityFile, citySummaries);
			written.add(cityFile);
		}
		return written;
	}

	/**
	 * Generate a square that contains the global shape of CommunauteCommune.
	 * fast select but slower after because too many item after.
	 * efficient for isochrones
	 * @param com2co CommunauteCommune
	 * @return Polygon
	 */
	Polygon getCom2CoSquareShape(CommunauteCommune com2co) {

		// get all insee code of CommunauteCommune
		List<String> ids = new ArrayList<>();
		for (City city : com2co.getCities()) {
			ids.add(city.getInseeCode());
		}

		// union all polys of Cadastre
		List<Cadastre> cadastres = cadastreRepository.findAllById(ids);
		
		// inverse extremum
		double minX=180;
		double maxX=-180;
		double minY=90;
		double maxY=-90;
		

		// extract envelope
		for (Cadastre cadastre : cadastres) {
			Geometry envel = cadastre.getGeoShape().getEnvelope();
			Coordinate[] coords = envel.getCoordinates();
			for (int i = 0; i < coords.length; i++) {
				Coordinate c = coords[i];
				
				if (c.getX()>maxX) {
					maxX = c.getX();
				}
				if (c.getX()<minX) {
					minX = c.getX();
				}
				if (c.getY()>maxY) {
					maxY = c.getY();
				}
				if (c.getY()<minY) {
					minY = c.getY();
				}
			}
			
		}
		
		List<Coordinate> lCoords = new ArrayList<>();
		lCoords.add( new Coordinate(minX,minY) );
		lCoords.add( new Coordinate(minX,maxY) );
		lCoords.add( new Coordinate(maxX,maxY) );
		lCoords.add( new Coordinate(maxX,minY) );
		lCoords.add( new Coordinate(minX,minY) );
    	
//    	Coordinate[] coords = lCoords.toArray(Coordinate[]::new);
    	Coordinate[] coords = lCoords.toArray(new Coordinate[0]);
    	
		
		return (Polygon)factory.createPolygon(coords).getEnvelope();
	}
	

    /**
	 * Write  ParkOutline files.
     * @throws StreamWriteException ex
     * @throws DatabindException ex
     * @throws IOException ex
     */
    public void writeGeoJsonParkOutline() throws StreamWriteException, DatabindException, IOException {

		Integer[] tAnnees = applicationBusinessProperties.getInseeAnnees();
		
    	List<CommunauteCommune> com2cos = serviceReadReferences.getCommunauteCommune();
    	for (CommunauteCommune com2co : com2cos) {
			
			for (int i = 0; i < tAnnees.length; i++) {
				Integer annee=tAnnees[i];
				this.writeGeoJsonParkOutline(com2co, annee);
			}
    	}
    }
    
    /**
     * Un parc est publiable s'il a une surface, c'est-à-dire un contour surfacique.
     * @param geometry géométrie du parc (polygone, point ou null)
     * @return true si la géométrie est un polygone non vide
     */
    static boolean hasSurface(Geometry geometry) {
    	return geometry instanceof Polygonal && !geometry.isEmpty();
    }

    /**
     * Écrit les contours de parcs d'un EPCI pour une année, en ne gardant que les géométries surfaciques.
     * @param com2co communauté de communes
     * @param annee année de référence
     * @throws StreamWriteException ex
     * @throws DatabindException ex
     * @throws IOException ex
     */
    public void writeGeoJsonParkOutline(CommunauteCommune com2co, Integer annee) throws StreamWriteException, DatabindException, IOException {
    	String path = applicationBusinessProperties.getJsonFileFolder()+"/geojson/parkOutline/"+String.valueOf(com2co.getId());
		File file = new File(path);
		file.mkdirs();
		
		Polygon polygon = getCom2CoSquareShape(com2co);
    	
		GeoJsonRoot geojson = geoMapServiceV2.findAllParkOutlineByArea(polygon, annee);
		// publication : un parc sans contour (point seul ou géométrie absente) n'a pas de surface à publier
		geojson.getFeatures().removeIf(f -> !hasSurface(f.getGeometry()));
		
		if (!geojson.getFeatures().isEmpty()) {
			file = new File(path+"/parkOutline_"+String.valueOf(annee)+"_"+String.valueOf(com2co.getId())+".json");
			objectMapper.writeValue(file, geojson);
		}
    }
    
    /**
	 * Write Isochrone files.
     * @throws StreamWriteException ex
     * @throws DatabindException ex
     * @throws IOException ex
     */
    public void writeGeoJsonIsochrone() throws StreamWriteException, DatabindException, IOException {

		Integer[] tAnnees = applicationBusinessProperties.getInseeAnnees();
		
    	List<CommunauteCommune> com2cos = serviceReadReferences.getCommunauteCommune();
    	for (CommunauteCommune com2co : com2cos) {

			for (int i = 0; i < tAnnees.length; i++) {
				Integer annee=tAnnees[i];
				this.writeGeoJsonIsochrone(com2co, annee);

			}
    	}
    }
    
    /**
     * Écrit les isochrones d'un EPCI pour une année.
     * @param com2co communauté de communes
     * @param annee année de référence
     * @throws StreamWriteException ex
     * @throws DatabindException ex
     * @throws IOException ex
     */
    public void writeGeoJsonIsochrone(CommunauteCommune com2co, Integer annee) throws StreamWriteException, DatabindException, IOException {
		String path = applicationBusinessProperties.getJsonFileFolder()+"/geojson/isochrones/"+String.valueOf(com2co.getId());
		File file = new File(path);
		file.mkdirs();
		
		Polygon polygon = getCom2CoSquareShape(com2co);
		
		GeoJsonRoot geojson = geoMapServiceV2.findAllParkByArea(polygon, annee);
		
		if (!geojson.getFeatures().isEmpty()) {
			file = new File(path+"/isochrone_"+String.valueOf(annee)+"_"+String.valueOf(com2co.getId())+".json");
			objectMapper.writeValue(file, geojson);
		}
    }
	
	/**
	 * Write Cadastre files.
	 * @throws StreamWriteException ex
	 * @throws DatabindException ex
	 * @throws IOException ex
	 */
	public void writeGeoJsonCadastres() throws StreamWriteException, DatabindException, IOException {
	
		File file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cadastres");
		file.mkdirs();
		
		List<CommunauteCommune> lc2c = serviceReadReferences.getCommunauteCommune();
		for (CommunauteCommune c2c : lc2c) {
			GeoJsonRoot geoJson = geoJsonCadastreController.getCadastreByCom2Com(c2c.getId());
			
			String regId = String.valueOf(c2c.getRegion().getId());
			file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cadastres/"+regId);
			file.mkdirs();
			
			file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cadastres/"+regId+"/cadastre_c2c_"+String.valueOf(c2c.getId())+".json");
			objectMapper.writeValue(file, geoJson);
		}
	}
	
	/**
	 * Write region files.
	 * @throws StreamWriteException ex
	 * @throws DatabindException ex
	 * @throws IOException ex
	 */
	public void writeRegions() throws StreamWriteException, DatabindException, IOException {
		
		File file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/com2cos");
		file.mkdirs();
		file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cities/com2co/");
		file.mkdirs();
		file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cities/dept/");
		file.mkdirs();
		
		List<Region> regions = serviceReadReferences.getRegion();
		for (Region region : regions) {
			String regId = String.valueOf(region.getId());
			file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/com2cos/"+regId);
			file.mkdirs();
			file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cadastres/"+regId);
			file.mkdirs();
		}
		file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/regions.json");
		
		List<RegionDto> regionsSer=new ArrayList<>();
		for (Region region : regions) {
			RegionDto regionSer=new RegionDto(region);
			regionsSer.add(regionSer);
		}
		objectMapper.writeValue(file, regionsSer);
		
		for (Region region : regions) {
			List<CommunauteCommune> lc2c = serviceReadReferences.getCommunauteByRegionId(region.getId());
			if (!lc2c.isEmpty()) {
				String regId = String.valueOf(region.getId());
				file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/com2cos/"+regId+"/com2cos_"+region.getId()+".json");
				List<CommunauteCommuneDto> lc2cSer=new ArrayList<>();
				for (CommunauteCommune c2c : lc2c) {
					CommunauteCommuneDto c2cSer=new CommunauteCommuneDto(c2c);
					lc2cSer.add(c2cSer);
				}
				objectMapper.writeValue(file, lc2cSer);
				
				for (CommunauteCommune c2c : lc2c) {
					List<City> lc = serviceReadReferences.getCityByCommunauteCommuneId(c2c.getId());
					file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cities/com2co/cities_"+c2c.getId()+".json");
					
					List<CityDto> lcSer=new ArrayList<>();
					for (City c : lc) {
						CityDto cSer = new CityDto(c);
						lcSer.add(cSer);
					}
					objectMapper.writeValue(file, lcSer);
				}
			}
		}
		
		List<InseeDensiteCommune> densityList = serviceReadReferences.getInseeDensiteCommune();
		Map<String, String> dentistyMap = new HashMap<>();
		for (InseeDensiteCommune density : densityList) {
			dentistyMap.put(density.getCodgeo(), density.getCodeDensite());
		}
		file = new File(applicationBusinessProperties.getJsonFileFolder()+"/data/cities/densite.json");
		objectMapper.writeValue(file, dentistyMap);
		
	}

	/**
	 * Écrit data/territoires.json : communes et EPCI dont les statistiques sont publiées.
	 * Fichier consommé par le front pour ses routes territoriales, son sitemap et son pré-rendu.
	 *
	 * @return fichier écrit
	 * @throws IOException en cas d'erreur d'écriture
	 */
	public File writeTerritoires() throws IOException {
		int annee = dernierMillesime();
		String folder = applicationBusinessProperties.getJsonFileFolder();

		List<TerritoiresIndex.Commune> communes = new ArrayList<>();
		for (City city : serviceReadReferences.getCity()) {
			if (city.getInseeCode() == null || city.getInseeCode().length() < 2) {
				log.warn("Commune sans code INSEE ignorée : id={}", city.getId());
				continue;
			}
			File stats = statsFileCommune(folder, city, annee);
			if (!stats.isFile()) {
				continue;
			}
			StatsSurfaceJson json = objectMapper.readValue(stats, StatsSurfaceJson.class);
			int population = json.getStats().stream()
					.mapToInt(stat -> stat.getHabitants() == null ? 0 : stat.getHabitants()).sum();
			communes.add(new TerritoiresIndex.Commune(
					city.getInseeCode(), String.valueOf(city.getId()), city.getDisplayName(), population));
		}
		communes.sort(Comparator.comparingInt(TerritoiresIndex.Commune::population).reversed()
				.thenComparing(TerritoiresIndex.Commune::nom, String.CASE_INSENSITIVE_ORDER));

		List<TerritoiresIndex.Epci> epcis = new ArrayList<>();
		for (CommunauteCommune com2co : serviceReadReferences.getCommunauteCommune()) {
			if (com2co.getSiren() != null && statsFileEpci(folder, com2co, annee).isFile()) {
				epcis.add(new TerritoiresIndex.Epci(
						com2co.getSiren(), com2co.getName(), String.valueOf(com2co.getId())));
			}
		}
		epcis.sort(Comparator.comparing(TerritoiresIndex.Epci::nom, String.CASE_INSENSITIVE_ORDER));

		File file = new File(folder + "/data/territoires.json");
		file.getParentFile().mkdirs();
		objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, new TerritoiresIndex(communes, epcis));
		log.info("Index des territoires écrit : {} communes, {} EPCI ({})", communes.size(), epcis.size(), file);
		return file;
	}

	/**
	 * Dernier millésime INSEE configuré.
	 * @return année du dernier millésime
	 */
	private int dernierMillesime() {
		Integer[] annees = applicationBusinessProperties.getInseeAnnees();
		if (annees == null || annees.length == 0) {
			throw new IllegalStateException("Aucun millésime INSEE configuré (application.business.insee.annees)");
		}
		return annees[annees.length - 1];
	}

	/**
	 * Chemin du fichier de stats d'une commune pour une année.
	 * @param folder dossier de publication
	 * @param city commune
	 * @param annee année de référence
	 * @return fichier de stats de la commune
	 */
	private File statsFileCommune(String folder, City city, int annee) {
		String insee = city.getInseeCode();
		return new File(folder + "/data/stats/" + insee.substring(0, 2) + "/" + insee
				+ "/stats_" + insee + "_" + annee + ".json");
	}

	/**
	 * Chemin du fichier de stats « all » d'un EPCI pour une année.
	 * @param folder dossier de publication
	 * @param com2co communauté de communes
	 * @param annee année de référence
	 * @return fichier de stats de l'EPCI
	 */
	private File statsFileEpci(String folder, CommunauteCommune com2co, int annee) {
		return new File(folder + "/data/stats/com2co/" + com2co.getId()
				+ "/stats_c2c_" + com2co.getId() + "_all_" + annee + ".json");
	}

}