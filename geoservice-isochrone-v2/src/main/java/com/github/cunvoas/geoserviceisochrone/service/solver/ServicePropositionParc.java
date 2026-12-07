package com.github.cunvoas.geoserviceisochrone.service.solver;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.InseeCarre200mComputedId;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.InseeCarre200mComputedV2;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Filosofil200m;
import com.github.cunvoas.geoserviceisochrone.model.opendata.InseeCarre200mOnlyShape;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposal;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalMeta;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalWork;
import com.github.cunvoas.geoserviceisochrone.model.proposal.ParkProposalWorkId;
import com.github.cunvoas.geoserviceisochrone.repo.InseeCarre200mComputedV2Repository;
import com.github.cunvoas.geoserviceisochrone.repo.proposal.ParkProposalMetaRepository;
import com.github.cunvoas.geoserviceisochrone.repo.proposal.ParkProposalRepository;
import com.github.cunvoas.geoserviceisochrone.repo.proposal.ParkProposalWorkRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.Filosofil200mRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.InseeCarre200mOnlyShapeRepository;
import com.github.cunvoas.geoserviceisochrone.service.opendata.ServiceOpenData;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.AbstractComputationStrategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.compute.ProposalComputationStrategy;
import com.github.cunvoas.geoserviceisochrone.service.solver.helper.ProposalComputationStrategyFactory;
import com.github.cunvoas.geoserviceisochrone.service.solver.helper.ProposalComputationTypeAlgo;
import com.github.cunvoas.geoserviceisochrone.util.LogSanitizer;
import com.github.cunvoas.geoserviceisochrone.util.NumberHelper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service pour calculer les propositions d'augmentation de parc par carré 
 * en utilisant Choco Solver.
 * 
 * Contraintes :
 * - Un parc doit faire minimum 1000 m²
 * - Densité recommandée : 12 m²/habitant (@Ref seuils-12-45 : source non identifiée, voir docs/stats-surface.md)
 */
@Service
@Slf4j
public class ServicePropositionParc {

	
	@Autowired
	private ApplicationBusinessProperties applicationBusinessProperties;
	
	@Autowired
	private ServiceOpenData serviceOpenData;

	@Autowired
	private InseeCarre200mOnlyShapeRepository inseeCarre200mOnlyShapeRepository;
	@Autowired
	private InseeCarre200mComputedV2Repository inseeCarre200mComputedV2Repository;
	@Autowired
	private Filosofil200mRepository filosofil200mRepository;

	@Autowired
	private ParkProposalWorkRepository parkProposalWorkRepository;
	@Autowired
	private ParkProposalRepository parkProposalRepository;
	@Autowired
	private ParkProposalMetaRepository parkProposalMetaRepository;
	
	
	/**
	 * Enregistre les propositions de parc par carré.
	 * @param proposals propositions indexées par identifiant de carré
	 */
	public void saveProposals(Map<String, ParkProposalWork> proposals) {
		if (proposals!=null && !proposals.isEmpty()) {
			List<ParkProposalWork> list = new ArrayList<>(proposals.values());
			parkProposalWorkRepository.saveAll(list);
		}
	}
	/**
	 * Enregistre une liste de propositions de parc.
	 * @param proposals propositions à enregistrer
	 */
	public void saveProposals(List<ParkProposal> proposals) {
		if (proposals!=null && !proposals.isEmpty()) {
			parkProposalRepository.saveAll(proposals);
		}
	}
	
	/**
	 * Supprime une méta-proposition avec ses propositions et ses carrés de calcul.
	 * @param metaId identifiant de la méta-proposition
	 */
	public void deleteParkProposal(Long metaId) {
		
		Optional<ParkProposalMeta> oMeta = parkProposalMetaRepository.findById(metaId);
		if (oMeta.isPresent()) {
			ParkProposalMeta meta = oMeta.get();
			
			// list des idInspire par insee
			List<InseeCarre200mOnlyShape> carreShapes = inseeCarre200mOnlyShapeRepository.findByCodeInsee( meta.getInsee());
			List<ParkProposalWorkId> idWorks = carreShapes.stream().map(p -> {
				ParkProposalWorkId id = new ParkProposalWorkId();
				id.setAnnee(meta.getAnnee());
				id.setIdInspire(p.getIdInspire());
				id.setTypeAlgo(meta.getTypeAlgo());
				return id;
			}).collect(java.util.stream.Collectors.toList());
			parkProposalWorkRepository.deleteAllById(idWorks);
			
			
			List<ParkProposal> props = parkProposalRepository.findParkProposalByIdMeta(metaId);
			List<InseeCarre200mComputedId> ids = props.stream().map(p -> {
				InseeCarre200mComputedId id = new InseeCarre200mComputedId();
				id.setAnnee(p.getAnnee());
				id.setIdInspire(p.getIdInspire());
				return id;
			}).collect(java.util.stream.Collectors.toList());
			parkProposalRepository.deleteAll(props);
			parkProposalMetaRepository.deleteById(metaId);

		}
	}
	
	/**
	 * Fait une propostion avec une approche par carré.
	 * @param insee code INSEE de la commune
	 * @param annee année du calcul
	 * @return propositions de parc par carreau, indexées par identifiant
	 */
	public Map<String, ParkProposalWork> calculeProposition(String insee, Integer annee, ProposalComputationTypeAlgo typeAlgo) {
		log.warn("Calcul des propositions de parc pour la commune {} en {}", LogSanitizer.sanitize(insee), annee);
		
		Boolean dense = serviceOpenData.isDistanceDense(insee);
		// Distance OMS selon densité
		Integer urbanDistance = NumberHelper.parseIntOrThrow(Boolean.TRUE.equals(dense) ? 
				applicationBusinessProperties.getOmsUrbanDistance() :
					applicationBusinessProperties.getOmsSubUrbanDistance());
		// Surface recommandée par habitant
		Double recoSquareMeterPerCapita = Boolean.TRUE.equals(dense) ?
				applicationBusinessProperties.getRecoUrbSquareMeterPerCapita() :
					applicationBusinessProperties.getRecoSubUrbSquareMeterPerCapita();

		// Surface mini par habitant
		Double minSquareMeterPerCapita = Boolean.TRUE.equals(dense) ?
				applicationBusinessProperties.getMinUrbSquareMeterPerCapita() :
					applicationBusinessProperties.getMinSubUrbSquareMeterPerCapita();
		
		// Récupérer les carrés de la commune
		List<InseeCarre200mOnlyShape> carreShapes = inseeCarre200mOnlyShapeRepository.findCarreByInseeCode(insee, true);
		
		//préparation des données pour le calcul
		Map<String, ParkProposalWork> squaresOnTerritoryMap = new HashMap<>();
		for (InseeCarre200mOnlyShape shape : carreShapes) {
			Optional<InseeCarre200mComputedV2> oCarreCputd = inseeCarre200mComputedV2Repository.findByAnneeAndIdInspire(annee, shape.getIdInspire());
			if (oCarreCputd.isPresent()) {
				InseeCarre200mComputedV2 carreCputd = oCarreCputd.get();
//				Filosofil200m filo = filosofil200mRepository.findByAnneeAndIdInspire(annee, shape.getIdInspire());
				
				ParkProposalWork parkProposal = new ParkProposalWork();
				parkProposal.setAnnee(annee);
				parkProposal.setIdInspire(shape.getIdInspire());
				parkProposal.setTypeAlgo(typeAlgo);
				parkProposal.setCentre(shape.getGeoPoint2d());
				parkProposal.setIsDense(dense);
				parkProposal.setSurfacePerCapita(carreCputd.getSurfaceParkPerCapitaOms());
				
				// ( Seuil OMS – MAX (0, surface disponible  - seuil OMS) ) * Nb Habitant qui ont accès
				double densiteMissing = Math.max(recoSquareMeterPerCapita - carreCputd.getSurfaceParkPerCapitaOms().doubleValue(), 0);
				
				BigDecimal popToAnalyse = carreCputd.getPopAll();
				if (popToAnalyse==null) {
					popToAnalyse=BigDecimal.ZERO;
				}
				// données d'origine pour avaoir avant/après
				parkProposal.setMissingSurface(BigDecimal.valueOf(densiteMissing*popToAnalyse.doubleValue())); 
				parkProposal.setLocalPopulation(carreCputd.getPopAll());
				parkProposal.setAccessingPopulation(carreCputd.getPopulationInIsochroneOms());
				parkProposal.setAccessingSurface(carreCputd.getSurfaceTotalParkOms());
				
				// clone des données d'origines qui seront travaillées pour des propositions
				parkProposal.setNewAccessingSurface(cloneBigDecimal(parkProposal.getAccessingSurface())); 
				parkProposal.setNewSurfacePerCapita(cloneBigDecimal(parkProposal.getSurfacePerCapita())); 
				parkProposal.setNewMissingSurface(cloneBigDecimal(parkProposal.getMissingSurface())); 
				squaresOnTerritoryMap.put(shape.getIdInspire(), parkProposal);
			} else {
				log.info("Pas de données Filosofil pour le carré {} en {}", shape.getIdInspire(), annee);
			}
		}
		
		if (squaresOnTerritoryMap.isEmpty()) {
			log.info("Aucun carré avec données pour la commune {} en {}", LogSanitizer.sanitize(insee), annee);
		} else  {
			log.info("Calcul des propositions pour {} carrés dans la commune {} en {} (dense={}): reco={} m²/hab, min={} m²/hab, distance={} m", 
					squaresOnTerritoryMap.size(), LogSanitizer.sanitize(insee), annee, dense, recoSquareMeterPerCapita, minSquareMeterPerCapita, urbanDistance);
		}
		
		ParkProposalMeta ppm  = parkProposalMetaRepository.findByAnneeAndInseeAndTypeAlgo(annee, insee, typeAlgo);
		if (ppm==null) {
			ppm = new ParkProposalMeta();
			ppm.setAnnee(annee);
			ppm.setInsee(insee);
			ppm.setTypeAlgo(typeAlgo);
			ppm = parkProposalMetaRepository.save(ppm);
		}

		List<ParkProposal> proposals = null;
		
		// ALGO chargé via factory
		ProposalComputationStrategy computation = ProposalComputationStrategyFactory.create(typeAlgo, AbstractComputationStrategy.MIN_PARK_SURFACE);
		
		log.warn("ALGO={}, IMPL={}", typeAlgo.getDisplayName(), computation.getClass().getName());
		
		proposals = computation.compute(squaresOnTerritoryMap, minSquareMeterPerCapita, recoSquareMeterPerCapita, urbanDistance);
		
		
		if (proposals!=null && !proposals.isEmpty()) {
			// affecte l'Id de la proposition
			for (ParkProposal pp : proposals) {
				pp.setIdMeta(ppm.getId());
			}
			ppm.setNumberOfParks(proposals.size());
			ppm.setTotalSurfaceOfParks(
					proposals.stream()
					.mapToInt(p -> p.getParkSurface().intValue())
					.sum()
				);
			
			parkProposalRepository.saveAll(proposals);
			parkProposalMetaRepository.save(ppm);
			parkProposalWorkRepository.saveAll(squaresOnTerritoryMap.values());
		} else {
			log.warn("Aucune proposition calculée pour la commune {} en {}", LogSanitizer.sanitize(insee), annee);
		}
		return squaresOnTerritoryMap;
	}
	
	/**
	 * Liste des algorithmes de calcul disponibles.
	 * @return types d'algorithmes disponibles
	 */
	public List<ProposalComputationTypeAlgo> getAvailableAlgorithms() {
		return ProposalComputationStrategyFactory.getAvailableTypes();
	}
	
	/**
	 * Copie un BigDecimal en conservant sa valeur et son échelle.
	 * @param toClone valeur à copier, peut être null
	 * @return copie, ou null si la valeur est nulle
	 */
	private BigDecimal cloneBigDecimal(BigDecimal toClone) {
	    if (toClone == null) {
	        return null;
	    }
	    return new BigDecimal(toClone.unscaledValue(), toClone.scale());
	}

}
