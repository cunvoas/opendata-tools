package com.github.cunvoas.geoservicelidar.controller.mvc;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService.ProgressStat;

import lombok.RequiredArgsConstructor;

/**
 * Écran de suivi d'avancement du batch LiDAR (patron computeProgress / ndviProgress).
 */
@Controller
@RequiredArgsConstructor
public class LidarProgressControler {

    private final LidarBatchJobService batchJobService;
    private final LidarProperties properties;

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
     * Affiche l'écran d'avancement du batch LiDAR (cinq compteurs dont non couverts).
     *
     * @param model modèle Thymeleaf
     * @return nom de la vue
     */
    @GetMapping("/admin/progress")
    @PreAuthorize("hasAuthority('ADMINISTRATOR')")
    public String progress(Model model) {
        ProgressStat stats = batchJobService.progress();
        model.addAttribute("stats", stats);
        model.addAttribute("batchEnabled", properties.getBatch().isEnabled());
        return "lidarProgress";
    }
}
