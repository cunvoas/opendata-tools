package com.github.cunvoas.geoservicebati.controller.mvc;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService.ProgressStat;

import lombok.RequiredArgsConstructor;

/**
 * Écran de suivi d'avancement du batch bâti (patron computeProgress / ndviProgress).
 */
@Controller
@RequiredArgsConstructor
public class BatiProgressControler {

    private final BatiBatchJobService batchJobService;
    private final BatiProperties properties;

    /**
     * Redirige la racine vers l'écran de suivi (évite une 404 après login).
     *
     * @return redirection vers /admin/progress
     */
    @GetMapping("/")
    public String home() {
        return "redirect:/admin/progress";
    }

    /**
     * Affiche l'écran d'avancement des jobs bâti par lot et source.
     *
     * @param model modèle Thymeleaf
     * @return nom de la vue
     */
    @GetMapping("/admin/progress")
    @PreAuthorize("hasAuthority('ADMINISTRATOR')")
    public String progress(Model model) {
        List<ProgressStat> stats = batchJobService.getProgressStats();
        model.addAttribute("stats", stats);
        model.addAttribute("batchEnabled", properties.getBatch().isEnabled());
        return "batiProgress";
    }
}
