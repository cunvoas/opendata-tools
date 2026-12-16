package com.github.cunvoas.geoservicebati.config.security;

import java.io.IOException;
import java.util.List;

import org.springframework.web.filter.OncePerRequestFilter;

import com.github.cunvoas.geoservicebati.config.BatiProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Refuse toute requête hors réseau local lorsque le profil LAN est actif.
 * Seule l'adresse distante est contrôlée (pas d'en-tête X-Forwarded-For).
 */
public class LanRestrictionFilter extends OncePerRequestFilter {

    private final BatiProperties properties;

    /**
     * @param properties propriétés contenant l'activation LAN et les CIDR autorisés
     */
    public LanRestrictionFilter(BatiProperties properties) {
        this.properties = properties;
    }

    /**
     * Laisse passer la requête si le filtre est inactif ou si l'adresse distante est autorisée.
     *
     * @param request requête courante
     * @param response réponse HTTP
     * @param filterChain chaîne de filtres
     * @throws ServletException en cas d'erreur servlet
     * @throws IOException en cas d'erreur d'entrée/sortie
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!properties.getLan().isEnabled()
                || isAllowed(request.getRemoteAddr(), properties.getLan().getAllowedCidrs())) {
            filterChain.doFilter(request, response);
            return;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN, "Accès autorisé uniquement sur le LAN");
    }

    /**
     * Indique si une adresse distante appartient au LAN autorisé (loopback toujours accepté).
     *
     * @param remoteAddr adresse distante (IPv4 ou ::1)
     * @param cidrs liste de plages CIDR autorisées
     * @return vrai si l'adresse est autorisée
     */
    static boolean isAllowed(String remoteAddr, List<String> cidrs) {
        if (remoteAddr == null) {
            return false;
        }
        if ("::1".equals(remoteAddr) || "0:0:0:0:0:0:0:1".equals(remoteAddr)) {
            return true;
        }
        long ip = ipv4ToLong(remoteAddr);
        if (ip < 0) {
            return false;
        }
        if (cidrs == null) {
            return false;
        }
        for (String cidr : cidrs) {
            if (matches(ip, cidr == null ? null : cidr.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vérifie l'appartenance d'une adresse IPv4 (sous forme long) à une plage CIDR.
     *
     * @param ip adresse IPv4 convertie en long
     * @param cidr plage CIDR (ex. {@code 192.168.0.0/16})
     * @return vrai si l'adresse est dans la plage
     */
    private static boolean matches(long ip, String cidr) {
        if (cidr == null || cidr.isBlank()) {
            return false;
        }
        String[] parts = cidr.split("/");
        long network = ipv4ToLong(parts[0]);
        if (network < 0) {
            return false;
        }
        int prefix = parts.length > 1 ? Integer.parseInt(parts[1]) : 32;
        if (prefix < 0 || prefix > 32) {
            return false;
        }
        long mask = prefix == 0 ? 0L : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
        return (ip & mask) == (network & mask);
    }

    /**
     * Convertit une adresse IPv4 pointée en entier non signé (ou -1 si invalide).
     *
     * @param ip adresse IPv4 textuelle
     * @return valeur long, -1 si l'adresse est invalide
     */
    private static long ipv4ToLong(String ip) {
        if (ip == null) {
            return -1;
        }
        String[] octets = ip.split("\\.");
        if (octets.length != 4) {
            return -1;
        }
        try {
            long result = 0;
            for (String octet : octets) {
                int value = Integer.parseInt(octet);
                if (value < 0 || value > 255) {
                    return -1;
                }
                result = (result << 8) | value;
            }
            return result;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
