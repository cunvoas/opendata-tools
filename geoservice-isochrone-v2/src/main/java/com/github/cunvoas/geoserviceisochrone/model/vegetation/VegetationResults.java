package com.github.cunvoas.geoserviceisochrone.model.vegetation;

import java.math.BigDecimal;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Data;

/**
 * Mesure de végétation (NDVI, NDRE, GNDVI, SAVI) d'un objet.
 *
 * <p>La clé métier est composite : {@code typeObjet} non nul et l'identifiant
 * correspondant ({@code parcEtJardinId}, {@code irisFid} ou {@code cadastreId})
 * non nul, porté par un index unique partiel en base.</p>
 */
@Data
@Entity(name = "vegetation_results")
public class VegetationResults {

	/** Identifiant technique de la mesure. */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id")
	private Long id;

	/** Type d'objet portant la mesure. */
	@Enumerated(EnumType.STRING)
	@Column(name = "type_objet", nullable = false, length = 30)
	private VegetationResultObjectType typeObjet;

	/** Identifiant du parc ou jardin ({@code parc_jardin.identifiant}). */
	@Column(name = "parc_et_jardin_id")
	private Long parcEtJardinId;

	/** Identifiant IRIS ({@code iris_shape.fid}). */
	@Column(name = "iris_fid")
	private Integer irisFid;

	/** Code INSEE du cadastre ({@code cadastre.id_insee}). */
	@Column(name = "cadastre_id", length = 5)
	private String cadastreId;

	/** NDVI moyen observé. */
	@Column(name = "ndvi_mean", precision = 6, scale = 4)
	private BigDecimal ndviMean;

	/** NDVI minimal observé. */
	@Column(name = "ndvi_min", precision = 6, scale = 4)
	private BigDecimal ndviMin;

	/** NDVI maximal observé. */
	@Column(name = "ndvi_max", precision = 6, scale = 4)
	private BigDecimal ndviMax;

	/** Écart-type du NDVI observé. */
	@Column(name = "ndvi_stddev", precision = 6, scale = 4)
	private BigDecimal ndviStddev;

	/** NDRE moyen observé (B08/B05). */
	@Column(name = "ndre_mean", precision = 6, scale = 4)
	private BigDecimal ndreMean;

	/** NDRE minimal observé. */
	@Column(name = "ndre_min", precision = 6, scale = 4)
	private BigDecimal ndreMin;

	/** NDRE maximal observé. */
	@Column(name = "ndre_max", precision = 6, scale = 4)
	private BigDecimal ndreMax;

	/** Écart-type du NDRE observé. */
	@Column(name = "ndre_stddev", precision = 6, scale = 4)
	private BigDecimal ndreStddev;

	/** GNDVI moyen observé (B08/B03). */
	@Column(name = "gndvi_mean", precision = 6, scale = 4)
	private BigDecimal gndviMean;

	/** GNDVI minimal observé. */
	@Column(name = "gndvi_min", precision = 6, scale = 4)
	private BigDecimal gndviMin;

	/** GNDVI maximal observé. */
	@Column(name = "gndvi_max", precision = 6, scale = 4)
	private BigDecimal gndviMax;

	/** Écart-type du GNDVI observé. */
	@Column(name = "gndvi_stddev", precision = 6, scale = 4)
	private BigDecimal gndviStddev;

	/** SAVI moyen observé (B08/B04, correction du sol L = 0,5). */
	@Column(name = "savi_mean", precision = 6, scale = 4)
	private BigDecimal saviMean;

	/** SAVI minimal observé. */
	@Column(name = "savi_min", precision = 6, scale = 4)
	private BigDecimal saviMin;

	/** SAVI maximal observé. */
	@Column(name = "savi_max", precision = 6, scale = 4)
	private BigDecimal saviMax;

	/** Écart-type du SAVI observé. */
	@Column(name = "savi_stddev", precision = 6, scale = 4)
	private BigDecimal saviStddev;

	/** Fin de la fenêtre d'observation fournie par Copernicus. */
	@Column(name = "ndvi_acquisition_date")
	private Date ndviAcquisitionDate;

	/** Date de la dernière demande Copernicus. */
	@Column(name = "ndvi_request_date")
	private Date ndviRequestDate;

	/**
	 * Recopie les mesures d'une réponse dans cette entité, sans toucher à sa clé.
	 * @param source mesure source
	 */
	public void copyMeasurementFrom(VegetationResults source) {
		this.ndviMean = source.getNdviMean();
		this.ndviMin = source.getNdviMin();
		this.ndviMax = source.getNdviMax();
		this.ndviStddev = source.getNdviStddev();
		this.ndreMean = source.getNdreMean();
		this.ndreMin = source.getNdreMin();
		this.ndreMax = source.getNdreMax();
		this.ndreStddev = source.getNdreStddev();
		this.gndviMean = source.getGndviMean();
		this.gndviMin = source.getGndviMin();
		this.gndviMax = source.getGndviMax();
		this.gndviStddev = source.getGndviStddev();
		this.saviMean = source.getSaviMean();
		this.saviMin = source.getSaviMin();
		this.saviMax = source.getSaviMax();
		this.saviStddev = source.getSaviStddev();
		this.ndviAcquisitionDate = source.getNdviAcquisitionDate();
		this.ndviRequestDate = source.getNdviRequestDate();
	}
}
