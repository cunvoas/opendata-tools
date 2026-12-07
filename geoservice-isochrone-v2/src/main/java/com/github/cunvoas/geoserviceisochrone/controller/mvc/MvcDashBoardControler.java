package com.github.cunvoas.geoserviceisochrone.controller.mvc;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.github.cunvoas.geoserviceisochrone.model.admin.ContributeurAction;
import com.github.cunvoas.geoserviceisochrone.model.dashboard.DashboardLive;
import com.github.cunvoas.geoserviceisochrone.model.dashboard.DashboardLiveItem;
import com.github.cunvoas.geoserviceisochrone.model.dashboard.DashboardSummary;
import com.github.cunvoas.geoserviceisochrone.service.admin.ContributeurService;
import com.github.cunvoas.geoserviceisochrone.service.dashboard.ActivityTrackerService;
import com.github.cunvoas.geoserviceisochrone.service.dashboard.DashboadService;


/**
 * Home Controller.
 */
@Controller
@RequestMapping("/mvc")
public class MvcDashBoardControler {

	private static final Set<String> METHODOLOGY_TOPICS = Set.of(
			"opendata", "parcs", "insee-ign", "ndvi", "calculs", "propositions");
	
	private final DashboadService dashboadService;
	private final ActivityTrackerService activityTrackerService;
	private final ContributeurService contributeurService;

	/**
	 * Constructeur d'injection du tableau de bord principal.
	 * @param dashboadService service du tableau de bord
	 * @param activityTrackerService service de suivi d'activité
	 * @param contributeurService service des contributeurs
	 */
	public MvcDashBoardControler(DashboadService dashboadService, ActivityTrackerService activityTrackerService, ContributeurService contributeurService) {
		this.dashboadService = dashboadService;
		this.activityTrackerService = activityTrackerService;
		this.contributeurService = contributeurService;
	}
	
	/**
	 * info page.
	 * @param model form
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/infos")
    public String infos(Model model, ModelAndView modelAndView) {
        return "infos";
    }

	/**
	 * Methodology entry point.
	 * @return redirection to the first topic
	 */
	@GetMapping("/methodology")
	public String methodology() {
		return "redirect:/mvc/methodology/opendata";
	}

	/**
	 * Methodology page for one topic.
	 * @param topic topic slug (opendata, parcs, insee-ign, ndvi, calculs, propositions)
	 * @param model model
	 * @return page
	 */
	@GetMapping("/methodology/{topic}")
	public String methodology(@PathVariable String topic, Model model) {
		if (!METHODOLOGY_TOPICS.contains(topic)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		model.addAttribute("topic", topic);
		return "methodology";
	}

	/**
	 * release page.
	 * @param model form
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/release-note")
    public String releaseNote(Model model, ModelAndView modelAndView) {
        return "releaseNote";
    }

	/**
	 * video page.
	 * @param model form
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/video-help-pop")
    public String videoHelpPop(Model model, ModelAndView modelAndView) {
        return "videoHelp_popup";
    }
	
	/**
	 * infosante page.
	 * @param model form
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/infosante")
    public String infosante(Model model, ModelAndView modelAndView) {
        return "infosante";
    }
	
	/**
	 * Dashboard page.
	 * @param model form
	 * @param refresh force 
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/dashboard")
	public String dashboard(Model model, @RequestParam(name = "refresh", required = false) Boolean refresh, ModelAndView modelAndView,
			Authentication authentication) {
		DashboardSummary data = null;
		if (Boolean.TRUE.equals(refresh)) {
			data = dashboadService.getDashboardAndRefresh();
		} else {
			data = dashboadService.getDashboard();
		}
		model.addAttribute("dashboard", data);

		// mêmes droits que le menu gauche : tuile visible, lien seulement si autorisé
		Set<String> roles = authentication.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.collect(Collectors.toSet());
		model.addAttribute("admin", roles.contains("ADMINISTRATOR"));
		model.addAttribute("batch", roles.contains("ADMINISTRATOR") || roles.contains("ASSO_MANAGER"));

        return "dashboard";
	}
	/**
	 * Redirige la racine MVC vers le tableau de bord.
	 * @return redirection vers le tableau de bord
	 */
	@GetMapping("/")
	public String mvc() {
		return "redirect:/mvc/dashboard";
	}
	
	
	/**
	 * log page.
	 * @param model form
	 * @param modelAndView form
	 * @return page
	 */
	@GetMapping("/logs")
    public String logs(Model model, ModelAndView modelAndView) {
		
		DashboardLive dLogs =	activityTrackerService.getActivityOfDay();
		model.addAttribute("dLogs", dLogs);
		
		List<DashboardLiveItem> hLogs = activityTrackerService.getActivityByHour();
		model.addAttribute("hLogs", hLogs);
		
		List<ContributeurAction> uLogs = activityTrackerService.getActivity();
		for (ContributeurAction ca : uLogs) {
			ca.setNomContributeur(
					contributeurService.get(ca.getIdContributor()).getFullName()
			);
		}
		model.addAttribute("uLogs", uLogs);
		
        return "logs";
    }
}
