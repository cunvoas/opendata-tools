package com.github.cunvoas.geoserviceisochrone.extern.geojson;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.extern.helper.GeoJson2GeometryHelper;
import com.github.cunvoas.geoserviceisochrone.extern.helper.GeoJson2GeometryHelper.GeoJsonIris;
import com.github.cunvoas.geoserviceisochrone.model.opendata.IrisShape;
import com.github.cunvoas.geoserviceisochrone.repo.reference.IrisShapeRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Intégrateur des fonds IRIS à partir de fichiers GeoJSON.
 * <p>
 * Cette classe permet de parser un fichier GeoJSON contenant les données IRIS et d'enregistrer les entités correspondantes en base de données.
 * Elle utilise un helper pour la conversion GeoJSON vers géométrie et le repository pour la persistance.
 * </p>
 * <p>
 * Usage typique : fournir l'année d'intégration et le chemin du fichier GeoJSON à la méthode parseAndSave.
 * </p>
 */
@Component
@Slf4j
public class IrisGeoJsonIntegratorParser {

    /**
     * Construit l'intégrateur avec le helper GeoJSON et le repository IRIS.
     * @param geoParser helper de conversion GeoJSON
     * @param irisShapeRepository repository des contours IRIS
     */
    @Autowired
    public IrisGeoJsonIntegratorParser(GeoJson2GeometryHelper geoParser, IrisShapeRepository irisShapeRepository) {
        this.geoParser = geoParser;
        this.irisShapeRepository = irisShapeRepository;
    }

	private final GeoJson2GeometryHelper geoParser;

	private final IrisShapeRepository irisShapeRepository;

	/**
	 * Parse un fichier GeoJSON INSPIRE et enregistre les entités IRIS correspondantes.
	 *
	 * @param annee Année d'intégration des données
	 * @param fGeojson Chemin du fichier GeoJSON à parser
	 */
	public void parseAndSave(Integer annee, String fGeojson) {

		String theLine = null;
		List<IrisShape> shapes = new ArrayList<>(100);
		try (BufferedReader br = new BufferedReader(new FileReader(fGeojson))) {

			long start = System.currentTimeMillis();
			int i = 0;
			while ((theLine = br.readLine()) != null) {

				IrisShape shape = this.processLine(theLine);
				//shape.setAnnee(annee);
				if (shape != null) {
					shapes.add(shape);
					i++;
				}

				if (i == 100) {
					// batch update
					irisShapeRepository.saveAll(shapes);
					shapes.clear();
					i = 0;
				}
			}

			// ens the last uncomplete block
			if (!shapes.isEmpty()) {
				irisShapeRepository.saveAll(shapes);
			}

			log.debug(""+(System.currentTimeMillis() - start));

		} catch (IOException e) {
			log.error("err:{}", theLine);
		}

	}

	/**
	 * processLine.
	 * @param theLine geojson line
	 * @return IrisShape
	 */
	public IrisShape processLine(String theLine) {
		IrisShape shape = null;
		try {
			GeoJsonIris geoIris = geoParser.parseIris(theLine);

			shape = new IrisShape();
			shape.setIris(geoIris.codeIris);
			if (geoIris.geometry != null) {
				shape.setContour(geoIris.geometry);
				// gain de 2% en retirant ce bloc
        		shape.setCoordonnee(geoIris.geometry.getCentroid());
			}
			shape.setCodeInsee(geoIris.codeInsee);
			shape.setCleabs(geoIris.cleabs);
			shape.setCommune(geoIris.nomCommune);
			shape.setFid(geoIris.fid);
			shape.setIris4(geoIris.irisCourt);
			shape.setNomIris(geoIris.nomIris);
			shape.setTypeIris(geoIris.typeIris);


		} catch (Exception e) {
			log.info("err:{}", theLine);
		}
		return shape;
	}

}