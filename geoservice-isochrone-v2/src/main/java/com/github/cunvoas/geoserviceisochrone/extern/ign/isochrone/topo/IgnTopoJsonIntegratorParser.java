package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.topo;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.extern.helper.GeoJson2GeometryHelper;
import com.github.cunvoas.geoserviceisochrone.model.ignTopo.IgnTopoVegetal;
import com.github.cunvoas.geoserviceisochrone.repo.ignTopo.IgnTopoVegetalRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Intègre les entités de végétation IGN-TOPO à partir d'un fichier GeoJSON, par lots de 100.
 */
@Component
@Slf4j
public class IgnTopoJsonIntegratorParser {

	@Autowired
	private GeoJson2GeometryHelper geoParser;

	@Autowired
	private IgnTopoVegetalRepository ignTopoVegetalRepository;

	/**
	 * Parse un fichier GeoJSON IGN-TOPO et enregistre les entités  IGN-TOP correspondantes.
	 *
	 * @param fGeojson Chemin du fichier GeoJSON à parser
	 */
	public void parseAndSaveVegetal(String fGeojson) {

		String theLine = null;
		List<IgnTopoVegetal> shapes = new ArrayList<>(100);
		try (BufferedReader br = new BufferedReader(new FileReader(fGeojson))) {

			long start = System.currentTimeMillis();
			int i = 0;
			while ((theLine = br.readLine()) != null) {

				IgnTopoVegetal shape = geoParser.parseIgnTopo(theLine);
				if (shape != null) {
					shapes.add(shape);
					i++;
				}

				if (i == 100) {
					// batch update
					ignTopoVegetalRepository.saveAll(shapes);
					shapes.clear();
					i = 0;
				}
			}

			// ens the last uncomplete block
			if (!shapes.isEmpty()) {
				ignTopoVegetalRepository.saveAll(shapes);
			}

			log.debug(""+(System.currentTimeMillis() - start));

		} catch (IOException e) {
			log.error("err:{}", theLine);
		}
		
	}

}
