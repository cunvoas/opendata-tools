package com.github.cunvoas.geoservicebati.config.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import com.github.cunvoas.geoservicebati.config.BatiProperties;

/**
 * Sécurité LAN : API de lecture ouverte sur le LAN, batch protégé par jeton + rôle ADMINISTRATOR.
 * Secrets par configuration/profils (OpenBao non déployé — D01.1).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * @return encodeur BCrypt pour le mot de passe administrateur
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Crée l'utilisateur administrateur unique à partir de la configuration.
     *
     * @param username identifiant administrateur
     * @param password mot de passe en clair issu de la configuration
     * @param encoder encodeur de mot de passe
     * @return service de détails utilisateurs en mémoire
     */
    @Bean
    public UserDetailsService userDetailsService(
            @Value("${application.security.admin.username:admin}") String username,
            @Value("${application.security.admin.password:change-me}") String password,
            PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(
                User.withUsername(username)
                        .password(encoder.encode(password))
                        .authorities("ADMINISTRATOR")
                        .build());
    }

    /**
     * Configure l'accès HTTP : lecture et santé ouvertes, batch authentifié et contrôlé par rôle.
     *
     * @param http configuration de sécurité Spring
     * @return chaîne de filtres de sécurité
     * @throws Exception en cas d'erreur de configuration
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info", "/login").permitAll()
                .requestMatchers("/api/v1/**").permitAll()
                .anyRequest().authenticated())
            .httpBasic(basic -> {})
            .formLogin(form -> form.defaultSuccessUrl("/admin/progress", true));
        return http.build();
    }

    /**
     * Enregistre le filtre de restriction LAN en priorité maximale.
     *
     * @param properties propriétés de l'application
     * @return enregistrement du filtre
     */
    @Bean
    public FilterRegistrationBean<LanRestrictionFilter> lanRestrictionFilter(BatiProperties properties) {
        FilterRegistrationBean<LanRestrictionFilter> registration =
                new FilterRegistrationBean<>(new LanRestrictionFilter(properties));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
