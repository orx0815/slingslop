package org.motorbrot.slingmatrix.members.impl;

import java.net.URI;
import jakarta.servlet.http.HttpServletRequest;

/** Host comparison uses the forwarded Host, not Sling's internal HTTP scheme. */
final class SameOrigin {
    private SameOrigin() { }

    static boolean check(HttpServletRequest request) {
        String header = request.getHeader("Origin");
        if (header == null) header = request.getHeader("Referer");
        if (header == null) return false;
        try {
            URI origin = URI.create(header);
            URI host = URI.create("http://" + request.getHeader("Host"));
            return ("http".equalsIgnoreCase(origin.getScheme()) || "https".equalsIgnoreCase(origin.getScheme()))
                    && origin.getHost() != null && origin.getHost().equalsIgnoreCase(host.getHost())
                    && origin.getUserInfo() == null
                    && (origin.getPort() == host.getPort() || origin.getPort() < 0 && host.getPort() < 0);
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
    }
}
