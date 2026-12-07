package com.github.cunvoas.geoserviceisochrone.extern.mel;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.extern.csv.CsvCarre200ShapeParser.ParkEntranceCsvHeaders;
import com.github.cunvoas.geoserviceisochrone.extern.helper.GeoShapeHelper;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcEtJardin;
import com.github.cunvoas.geoserviceisochrone.util.NumberHelper;


/**
 * Analyseur de fichiers CSV pour les parcs et jardins de la MEL (Métropole Européenne de Lille).
 * Permet d'extraire les informations des espaces verts à partir d'un fichier CSV.
 * Utilise les entêtes définies dans l'énumération ParkJardinCsvHeaders.
 */
@Component
public class CsvMelParkJardinParser {
	

	/**
	 * CSV Header definition for easier mods.
	 * @author cunvoas
	 */
	public enum ParkJardinCsvHeaders {

		identifiant("Identifiant"),
		nom("Nom d'usage"),
		quartier("Quartier ou commune associée"),
		hieracchie("Hiérarchie"),
		type("Type"),
		sType("Sous-Type"),
		ouvertPubic("Ouvert au public"),
		etatOuverture("Etat d'ouverture"),
		horaireEte("Horaire d'ouverture estivale"),
		horaireHiver("Horaire d'ouverture hivernale"),
		aireJeux("Aire de Jeux pour enfants"),
		listNom("Nom (liste)"),
		adresse("Adresse ou Voie"),
		surface("Surface en m²"),
		description("Description"),
		metro500m("Accès en métro à 500m"),
		autreAcces("Autres accès"),
		anneeOuverture("Année d'ouverture"),
		x("X (L93)"),
		y("Y (L93)"),
		lon("Longitude"),
		lat("Latitude"),
		coord("coord_geo");
		
		private String column;

		/**
		 * Associe l'entête à son nom de colonne CSV.
		 * @param column nom de la colonne CSV
		 */
		ParkJardinCsvHeaders(String column) {
			this.column = column;
		}

		/**
		 * Nom de la colonne CSV correspondant à l'entête.
		 * @return nom de la colonne CSV
		 */
		public String geColumn() {
			return column;
		}

		// Lookup table
		private static final Map<String, ParkEntranceCsvHeaders> lookup = new HashMap<>();

		// Populate the lookup table on loading time
		static {
			for (ParkEntranceCsvHeaders env : ParkEntranceCsvHeaders.values()) {
				lookup.put(env.geColumn(), env);
			}
		}

		// This method can be used for reverse lookup purpose
		public static ParkEntranceCsvHeaders get(String column) {
			return lookup.get(column);
		}

	}
	

	/**
	 * Parse CSV.
	 * @param csvFile Fichier CSV à analyser
	 * @return Liste des objets ParcEtJardin extraits
	 * @throws IOException en cas d'erreur de lecture du fichier
	 */
	public List<ParcEtJardin> parseCsv(File csvFile) throws IOException {
		List<ParcEtJardin> parks = new ArrayList<>();

		if (csvFile.isFile()) {
			CSVFormat format = CSVFormat.DEFAULT.builder()
					.setDelimiter(";")
					.setQuote('"')
					.setHeader(ParkJardinCsvHeaders.class)
					.setSkipHeaderRecord(true)
					.build();

			try (Reader reader = new FileReader(csvFile)) {
				Iterable<CSVRecord> rows = format.parse(reader);

				for (CSVRecord row : rows) {
					ParcEtJardin park = new ParcEtJardin();
					park.setName(row.get(ParkJardinCsvHeaders.nom));
					park.setQuartier(row.get(ParkJardinCsvHeaders.quartier));
					park.setHierarchie(row.get(ParkJardinCsvHeaders.hieracchie));
					park.setType(row.get(ParkJardinCsvHeaders.type));
					park.setSousType(row.get(ParkJardinCsvHeaders.sType));
					park.setEtatOuverture(row.get(ParkJardinCsvHeaders.etatOuverture));
					park.setAireJeux(row.get(ParkJardinCsvHeaders.aireJeux));
					park.setAdresse(row.get(ParkJardinCsvHeaders.adresse));
					park.setSurface(NumberHelper.toDouble(row.get(ParkJardinCsvHeaders.surface)));
					park.setCoordonnee(GeoShapeHelper.parsePointLatLng(row.get(ParkJardinCsvHeaders.coord)));
					parks.add(park);
				}
			}
		}

		return parks;
	}
}
