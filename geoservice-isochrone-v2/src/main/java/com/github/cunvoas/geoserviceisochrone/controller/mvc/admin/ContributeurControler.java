package com.github.cunvoas.geoserviceisochrone.controller.mvc.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.github.cunvoas.geoserviceisochrone.controller.form.FormContributor;
import com.github.cunvoas.geoserviceisochrone.exception.ExceptionAdmin;
import com.github.cunvoas.geoserviceisochrone.model.admin.Association;
import com.github.cunvoas.geoserviceisochrone.model.admin.Contributeur;
import com.github.cunvoas.geoserviceisochrone.model.admin.ContributeurRole;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CommunauteCommuneRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.RegionRepository;
import com.github.cunvoas.geoserviceisochrone.service.admin.AssociationService;
import com.github.cunvoas.geoserviceisochrone.service.admin.ContributeurService;

import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

/**
 * Contrôleur de gestion des contributeurs (interface d'administration).
 * Permet d'afficher, d'ajouter, d'éditer, de réinitialiser le mot de passe et de sauvegarder les contributeurs.
 */
@Controller
@RequestMapping("/mvc/management/contrib")
@Slf4j
public class ContributeurControler {
	
	private final MessageSource messageSource;
	private final ContributeurService contributeurService;
	private final RegionRepository regionRepository;
	private final CommunauteCommuneRepository communauteCommuneRepository;
	private final CityRepository cityRepository;
	private final AssociationService associationService;

	/**
	 * Constructeur d'injection du contrôleur des contributeurs.
	 * @param messageSource source des messages d'erreur
	 * @param contributeurService service des contributeurs
	 * @param regionRepository dépôt des régions
	 * @param communauteCommuneRepository dépôt des EPCI
	 * @param cityRepository dépôt des communes
	 * @param associationService service des associations
	 */
	@Autowired
	public ContributeurControler(MessageSource messageSource,
	                            ContributeurService contributeurService,
	                            RegionRepository regionRepository,
	                            CommunauteCommuneRepository communauteCommuneRepository,
	                            CityRepository cityRepository,
	                            AssociationService associationService) {
		this.messageSource = messageSource;
		this.contributeurService = contributeurService;
		this.regionRepository = regionRepository;
		this.communauteCommuneRepository = communauteCommuneRepository;
		this.cityRepository = cityRepository;
		this.associationService = associationService;
	}

	private String formName = "editContributeur";
	private String listName = "listContributeur";
	
	
	
//	private static final Long ID_AUTMEL=1L;

	/**
	 * Affiche la liste des contributeurs selon le rôle de l'utilisateur connecté.
	 * @param model Modèle de la vue
	 * @return Nom de la page de liste
	 */
	@GetMapping("/list")
	public String getList(Model model) {
		Contributeur contrib =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		
		List<Contributeur> contribs = null;
		if (ContributeurRole.ADMINISTRATOR.equals(contrib.getRole())) {
			contribs = contributeurService.findAll();
		} else {
			contribs = contributeurService.findByAssociation(contrib.getAssociation());
		}
		model.addAttribute(listName, contribs);
		model.addAttribute("isAdmin", ContributeurRole.ADMINISTRATOR.equals(contrib.getRole()));
		return listName;
	}

	/**
	 * Supprime un contributeur (admin uniquement).
	 * @param id Identifiant du contributeur
	 * @return Redirection vers la liste
	 */
	@PostMapping("/delete")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String delete(@RequestParam("id") Long id) {
		Contributeur contribConnected = (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		if (!ContributeurRole.ADMINISTRATOR.equals(contribConnected.getRole())) {
			return "redirect:/mvc/management/contrib/list";
		}
		if (contribConnected.getId().equals(id)) {
			return "redirect:/mvc/management/contrib/list";
		}
		contributeurService.delete(id);
		return "redirect:/mvc/management/contrib/list";
	}
	
	
	/**
	 * Affiche le formulaire d'ajout d'un nouveau contributeur.
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@GetMapping("/add")
	public String getForm(Model model) {

		model.addAttribute(formName, new FormContributor());
		model.addAttribute("regions", regionRepository.findAllOrderByName());
		model.addAttribute("assos", associationService.findAll());
		return formName;
	}
	

	/**
	 * Affiche le formulaire d'édition d'un contributeur existant.
	 * @param id Identifiant du contributeur
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@GetMapping("/edit")
	public String getForm(@RequestParam("id") Long id, Model model) {
		Contributeur contribConnected = (Contributeur) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		Contributeur contrib = contributeurService.get(id);
		boolean isAdmin = ContributeurRole.ADMINISTRATOR.equals(contribConnected.getRole());
		boolean isManager = ContributeurRole.ASSOCIATION_MANAGER.equals(contribConnected.getRole());
		boolean self = contribConnected.getId().equals(id);
		if (!isAdmin && !self) {
			boolean allowed = isManager && contrib != null
					&& contrib.getAssociation() != null
					&& contribConnected.getAssociation() != null
					&& contrib.getAssociation().getId().equals(contribConnected.getAssociation().getId())
					&& !ContributeurRole.ADMINISTRATOR.equals(contrib.getRole());
			if (!allowed) {
				throw new ExceptionAdmin("EDIT_NOT_ALLOWED");
			}
		}

		model.addAttribute(formName, cloneToForm(contrib, model));

		if (isAdmin) {
			model.addAttribute("assos", associationService.findAll());
		} else {
			List<Association> assos = new ArrayList<>(1);
			assos.add(contrib.getAssociation());
			model.addAttribute("assos", assos);
		}

		return formName;
	}

	/**
	 * Affiche le formulaire d'édition du profil du contributeur connecté.
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@GetMapping
	public String getMyForm(Model model) {
		
		Contributeur contribConnected =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		
		Contributeur contrib = contributeurService.get(contribConnected.getId());
		model.addAttribute(formName, cloneToForm(contrib, model));
		
		List<Association> assos = new ArrayList<>(1);
		assos.add(contrib.getAssociation());
		model.addAttribute( "assos", assos );
		
		return formName;
	}

	
	
	/**
	 * Réinitialise le mot de passe du contributeur connecté.
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@PostMapping("/resetMyPassword")
	public String resetMyPassword(Model model) {
		Contributeur contribConnected =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		Contributeur contrib = contributeurService.get(contribConnected.getId());
		contrib = contributeurService.save(contrib,true);
		
		if (ContributeurRole.ADMINISTRATOR.equals(contrib.getRole()))  {
			model.addAttribute("assos", associationService.findAll());
		} else {
			List<Association> assos = new ArrayList<>(1);
			assos.add(contrib.getAssociation());
			model.addAttribute( "assos", assos );
		}
		model.addAttribute(formName, cloneToForm(contrib, model));
		return formName;
	}
	
	/**
	 * Réinitialise le mot de passe d'un contributeur donné.
	 * @param id Identifiant du contributeur
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@PostMapping("/resetPassword")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String resetUserPassword(@RequestParam("id") Long id, Model model) {
		
		Contributeur contrib = contributeurService.get(id);
		
		contrib = contributeurService.save(contrib,true);
		
		if (ContributeurRole.ADMINISTRATOR.equals(contrib.getRole()))  {
			model.addAttribute("assos", associationService.findAll());
		} else {
			List<Association> assos = new ArrayList<>(1);
			assos.add(contrib.getAssociation());
			model.addAttribute( "assos", assos );
		}
		model.addAttribute(formName, cloneToForm(contrib, model));
		return formName;
	}
	
	/**
	 * Sauvegarde un contributeur (création ou modification).
	 * @param fContrib Formulaire du contributeur
	 * @param bindingResult Résultat de la validation
	 * @param model Modèle de la vue
	 * @return Nom de la page de formulaire
	 */
	@PostMapping("/edit")
	@PreAuthorize("hasAnyAuthority('ADMINISTRATOR','ASSO_MANAGER','ASSO_CONSTRIB')")
	public String save(@Valid @ModelAttribute(value = "editContributeur") FormContributor fContrib, 
			final BindingResult bindingResult, final Model model)   {
		
		Contributeur contribConnected =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
		boolean isAdmin = ContributeurRole.ADMINISTRATOR.equals(contribConnected.getRole());
		boolean isManager = ContributeurRole.ASSOCIATION_MANAGER.equals(contribConnected.getRole());
		Contributeur target = fContrib.getId() == null ? null : contributeurService.get(fContrib.getId());
		boolean self = contribConnected.getId().equals(fContrib.getId());
		// un contributeur ne peut modifier que son propre profil, un gestionnaire ceux de son association hors administrateurs
		if (!isAdmin && !self) {
			boolean managerOfTarget = isManager && (target == null
					? true
					: target.getAssociation() != null && target.getAssociation().getId().equals(contribConnected.getAssociation().getId())
						&& !ContributeurRole.ADMINISTRATOR.equals(target.getRole()));
			if (!managerOfTarget) {
				throw new ExceptionAdmin("EDIT_NOT_ALLOWED");
			}
		}
		if (ContributeurRole.ADMINISTRATOR.equals(contribConnected.getRole()))  {
			model.addAttribute("assos", associationService.findAll());
		} else {
			Association asso = associationService.findById(contribConnected.getAssociation().getId());
			List<Association> assos = new ArrayList<>(1);
			assos.add(asso);
			model.addAttribute( "assos", assos );
		}
		
		if (bindingResult.hasErrors()) {
			fContrib.setPassword(null);
			model.addAttribute(formName, fContrib);
			return formName;
		}
				
		Contributeur contrib=mapFromForm(fContrib);
		if (!isAdmin) {
			// rôle, association et EPCI de périmètre imposés côté serveur : pas d'auto-promotion ni de pivot hors périmètre
			ContributeurRole requested = fContrib.getRole();
			boolean roleAllowed = isManager && !self
					&& (ContributeurRole.ASSOCIATION_MANAGER.equals(requested) || ContributeurRole.ASSOCIATION_CONSTRIBUTOR.equals(requested));
			contrib.setRole(roleAllowed ? requested : (target != null ? target.getRole() : ContributeurRole.ASSOCIATION_CONSTRIBUTOR));
			contrib.setAssociation(target != null ? target.getAssociation() : contribConnected.getAssociation());
			contrib.setIdCommunauteCommune(target != null ? target.getIdCommunauteCommune() : contribConnected.getIdCommunauteCommune());
		}
		try {
			if (contribConnected.equals(contrib)) {
				contribConnected.setIdRegion(contrib.getIdRegion());
				contribConnected.setIdCommunauteCommune(contrib.getIdCommunauteCommune());
				contribConnected.setIdCommune(contrib.getIdCommune());
			}
			contrib = contributeurService.save(contrib,false);
		} catch (ExceptionAdmin e) {
			log.error("sve contrib", e);
			model.addAttribute("errorMsg_"+e.getMessage(), messageSource.getMessage(e.getMessage(), null, Locale.FRANCE));
			model.addAttribute("errorMessage", messageSource.getMessage(e.getMessage(), null, Locale.FRANCE));

			return formName;
		}
		
		model.addAttribute(formName, cloneToForm(contrib, model));


		
		return formName;
	}
	
	/**
	 * mapper.
	 * @param in BO
	 * @param model form
	 * @return form
	 */
	private FormContributor cloneToForm(Contributeur in, Model model) {
		FormContributor clone = new FormContributor();
		clone.setId(in.getId());
		clone.setNom(in.getNom());
		clone.setPrenom(in.getPrenom());
		clone.setLogin(in.getLogin());
		clone.setEmail(in.getEmail());
		
		clone.setAvatar(in.getAvatar());
		clone.setRole(in.getRole());
		clone.setIdAsso(in.getAssociation().getId());
		
		clone.setIdRegion(in.getIdRegion());
		clone.setIdCommunauteDeCommunes(in.getIdCommunauteCommune());
		clone.setIdCommune(in.getIdCommune());
		
		if (in.getIdCommune()!=null) {
		Optional<City> oCity = cityRepository.findById(in.getIdCommune());
			if (oCity.isPresent()) {
				model.addAttribute("idCommune", in.getIdCommune());
				model.addAttribute("txtCommune", oCity.get().getName());
			}
		}
		
		clone.setRegions(regionRepository.findAllOrderByName());
		model.addAttribute("regions", clone.getRegions());
		if (in.getIdRegion()!=null) {
			clone.setCommunautesDeCommunes(communauteCommuneRepository.findByRegionId(in.getIdRegion()));
			model.addAttribute("communautesDeCommunes", clone.getCommunautesDeCommunes());
		}
		if (in.getIdCommunauteCommune()!=null) {
			clone.setCommunes(cityRepository.findByCommunauteCommuneId(in.getIdCommunauteCommune()));
			model.addAttribute("communes", clone.getCommunes());
		}
		
		return clone;
	}
	
	/**
	 * mapper.
	 * @param in form
	 * @return BO
	 */
	private Contributeur mapFromForm(FormContributor in) {
		Contributeur clone = new Contributeur();
		clone.setId(in.getId());
		clone.setNom(in.getNom());
		clone.setPrenom(in.getPrenom());
		clone.setLogin(in.getLogin());
		clone.setEmail(in.getEmail());
		clone.setPassword(in.getPassword());
		
		clone.setAvatar(in.getAvatar());
		clone.setRole(in.getRole());
		
		Association asso = associationService.findById(in.getIdAsso());
		clone.setAssociation(asso);
		
		clone.setIdRegion(in.getIdRegion());
		clone.setIdCommunauteCommune(in.getIdCommunauteDeCommunes());
		clone.setIdCommune(in.getIdCommune());
		return clone;
	}
	
	

}
