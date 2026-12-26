package com.github.cunvoas.geoserviceisochrone.service.dashboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.config.property.FeatureFlippingProperties;
import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobStatusEnum;
import com.github.cunvoas.geoserviceisochrone.model.dashboard.DashboardCache;
import com.github.cunvoas.geoserviceisochrone.model.dashboard.DashboardSummary;
import com.github.cunvoas.geoserviceisochrone.repo.DashboardCacheRepository;
import com.github.cunvoas.geoserviceisochrone.repo.ParkAreaComputedRepository;
import com.github.cunvoas.geoserviceisochrone.repo.ParkAreaRepository;
import com.github.cunvoas.geoserviceisochrone.repo.ParkEntranceRepository;
import com.github.cunvoas.geoserviceisochrone.repo.admin.AssociationRepository;
import com.github.cunvoas.geoserviceisochrone.repo.admin.ComputeJobIrisRepository;
import com.github.cunvoas.geoserviceisochrone.repo.admin.ComputeJobRepository;
import com.github.cunvoas.geoserviceisochrone.repo.admin.ContributeurRepository;
import com.github.cunvoas.geoserviceisochrone.repo.admin.VegetationJobRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CadastreRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CommunauteCommuneRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.Filosofil200mRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.InseeCarre200mOnlyShapeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkJardinRepository;

/**
 * Business Service impl.
 */
@Service
public class DashboadService {
	
	@Autowired
	private ContributeurRepository contributeurRepository;
	@Autowired
	private AssociationRepository associationRepository;
	@Autowired
	private CadastreRepository cadastreRepository;
	@Autowired
	private CommunauteCommuneRepository communauteCommuneRepository;
	@Autowired
	private InseeCarre200mOnlyShapeRepository inseeCarre200mRepository;
	@Autowired
	private Filosofil200mRepository filosofil200mRepository;
	@Autowired
	private ParkJardinRepository parkJardinRepository;
	@Autowired
	private ParkAreaRepository parkAreaRepository;
	@Autowired
	private ParkAreaComputedRepository parkAreaComputedRepository;
	@Autowired
	private ParkEntranceRepository parkEntranceRepository;
	@Autowired
	private DashboardCacheRepository dashboardCacheRepository;
	@Autowired
	private ApplicationBusinessProperties applicationBusinessProperties;
	@Autowired
	private FeatureFlippingProperties featureFlippingProperties;
	@Autowired
	private ComputeJobRepository computeJobRepository;
	@Autowired
	private ComputeJobIrisRepository computeJobIrisRepository;
	@Autowired
	private VegetationJobRepository vegetationJobRepository;
	
	/**
	 * refresh.
	 */
	public void refresh() {
		List<DashboardCache> cache = new ArrayList<>();
		
		cache.add(new DashboardCache(DashboardCache.ANNES, applicationBusinessProperties.getInseeAnnees().length));
		cache.add(new DashboardCache(DashboardCache.CARREAUX, inseeCarre200mRepository.count()));
		cache.add(new DashboardCache(DashboardCache.FILOSOFIL, filosofil200mRepository.count()));
		cache.add(new DashboardCache(DashboardCache.ASSOS, associationRepository.count()));
		cache.add(new DashboardCache(DashboardCache.CONTRIB, contributeurRepository.count()));
		cache.add(new DashboardCache(DashboardCache.COM2CO, communauteCommuneRepository.count()));
		cache.add(new DashboardCache(DashboardCache.COMMUNE, cadastreRepository.count()));
		cache.add(new DashboardCache(DashboardCache.PARC_CALC, parkAreaComputedRepository.count()));
		cache.add(new DashboardCache(DashboardCache.PARC_CHCK, parkAreaRepository.count()));
		cache.add(new DashboardCache(DashboardCache.PARC_ENTREE, parkEntranceRepository.count()));
		cache.add(new DashboardCache(DashboardCache.PARC_REF, parkJardinRepository.count()));
		cache.add(new DashboardCache(DashboardCache.VEGETATION_JOB_PENDING, vegetationJobRepository.countByStatus(ComputeJobStatusEnum.TO_PROCESS)));
		cache.add(new DashboardCache(DashboardCache.IRIS_JOB_PENDING, computeJobIrisRepository.countByStatus(ComputeJobStatusEnum.TO_PROCESS)));

		if (featureFlippingProperties.isDashboardCacheComputeJobPending()) {
			cache.add(new DashboardCache(DashboardCache.COMPUTE_JOB_PENDING, computeJobRepository.countByStatus(ComputeJobStatusEnum.TO_PROCESS)));
		} else {
			dashboardCacheRepository.deleteById(DashboardCache.COMPUTE_JOB_PENDING);
		}
		
		dashboardCacheRepository.saveAll(cache);
	}

	/**
	 * getDashboardAndRefresh.
	 * @return DashboardSummary
	 */
	public DashboardSummary getDashboardAndRefresh() {
		refresh();
		return getDashboard();
	}

	/**
	 * getDashboard.
	 * @return DashboardSummary
	 */
	public DashboardSummary getDashboard() {
		boolean cacheComputeJob = featureFlippingProperties.isDashboardCacheComputeJobPending();

		List<String> expectedCodes = new ArrayList<>(List.of(
				DashboardCache.ANNES, DashboardCache.CARREAUX, DashboardCache.FILOSOFIL,
				DashboardCache.ASSOS, DashboardCache.CONTRIB, DashboardCache.COM2CO,
				DashboardCache.COMMUNE, DashboardCache.PARC_CALC, DashboardCache.PARC_CHCK,
				DashboardCache.PARC_ENTREE, DashboardCache.PARC_REF,
				DashboardCache.VEGETATION_JOB_PENDING, DashboardCache.IRIS_JOB_PENDING));
		if (cacheComputeJob) {
			expectedCodes.add(DashboardCache.COMPUTE_JOB_PENDING);
		}

		List<DashboardCache> cached = dashboardCacheRepository.findAllById(expectedCodes);
		// un restore peut laisser le bon nombre de lignes mais avec de mauvaises clés
		if (cached.size() != expectedCodes.size() || dashboardCacheRepository.count() != expectedCodes.size()) {
			refresh();
			cached = dashboardCacheRepository.findAllById(expectedCodes);
		}
		Map<String, Long> indicators = cached.stream()
				.collect(Collectors.toMap(DashboardCache::getCode, DashboardCache::getIndicator));

		DashboardSummary ret = new DashboardSummary();

		ret.setNbContributeur(indicators.get(DashboardCache.CONTRIB));
		ret.setNbAssociation(indicators.get(DashboardCache.ASSOS));

		ret.setNbAnnee(indicators.get(DashboardCache.ANNES));
		ret.setNbCarreau(indicators.get(DashboardCache.CARREAUX));
		ret.setNbFilosofil(indicators.get(DashboardCache.FILOSOFIL));

		ret.setNbCommunauteCommune(indicators.get(DashboardCache.COM2CO));
		ret.setNbCommune(indicators.get(DashboardCache.COMMUNE));

		ret.setNbParcReference(indicators.get(DashboardCache.PARC_REF));
		ret.setNbParc(indicators.get(DashboardCache.PARC_CHCK));
		ret.setNbParcIsochrone(indicators.get(DashboardCache.PARC_CALC));
		ret.setNbParcEntance(indicators.get(DashboardCache.PARC_ENTREE));
		if (cacheComputeJob) {
			ret.setNbComputeJobPending(indicators.get(DashboardCache.COMPUTE_JOB_PENDING));
		} else {
			ret.setNbComputeJobPending(computeJobRepository.countByStatus(ComputeJobStatusEnum.TO_PROCESS));
		}
		ret.setNbVegetationJobPending(indicators.get(DashboardCache.VEGETATION_JOB_PENDING));
		ret.setNbIrisJobPending(indicators.get(DashboardCache.IRIS_JOB_PENDING));

		return ret;
	}
}
