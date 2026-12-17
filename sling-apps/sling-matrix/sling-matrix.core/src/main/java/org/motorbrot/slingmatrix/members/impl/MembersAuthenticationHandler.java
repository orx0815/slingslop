package org.motorbrot.slingmatrix.members.impl;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.sling.auth.core.spi.AuthenticationInfo;
import org.apache.sling.auth.core.spi.JakartaAuthenticationHandler;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

/** Supplies the Matrix login page; Sling's form handler handles credentials. */
@Component(service = JakartaAuthenticationHandler.class)
@Designate(ocd = MembersAuthenticationHandler.Config.class)
public final class MembersAuthenticationHandler implements JakartaAuthenticationHandler {
    @ObjectClassDefinition(name = "Sling Matrix members authentication")
    public @interface Config {
        @AttributeDefinition(name = "Protected paths")
        String[] path() default { "/content/sling-matrix/home/members" };
        @AttributeDefinition(name = "Authentication requirements")
        String[] sling_auth_requirements() default { "+/content/sling-matrix/home/members" };
        @AttributeDefinition(name = "Login page")
        String login_page() default "/content/sling-matrix/login.html";
        @AttributeDefinition(name = "Sling form-authentication cookie name")
        String form_cookie() default "sling.formauth";
    }

    private String loginPage;
    private String formCookie;

    @Activate
    void activate(Config config) {
        loginPage = config.login_page();
        formCookie = config.form_cookie();
    }

    @Override
    public AuthenticationInfo extractCredentials(HttpServletRequest request, HttpServletResponse response) {
        // Sling otherwise bypasses requestCredentials for non-browser clients and
        // returns a Basic challenge. Leave supplied authentication credentials to
        // Sling, but unrelated cookies must not stop an anonymous redirect.
        boolean hasFormCookie = false;
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (formCookie.equals(cookie.getName())) { hasFormCookie = true; break; }
            }
        }
        if (request.getHeader("Authorization") == null && !hasFormCookie) {
            try {
                requestCredentials(request, response);
                return AuthenticationInfo.DOING_AUTH;
            } catch (IOException e) {
                return AuthenticationInfo.FAIL_AUTH;
            }
        }
        return null;
    }

    @Override
    public boolean requestCredentials(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String target = request.getRequestURI();
        if (request.getQueryString() != null) {
            target += "?" + request.getQueryString();
        }
        response.sendRedirect(loginPage + "?returnTo=" + URLEncoder.encode(target, StandardCharsets.UTF_8));
        return true;
    }

    @Override
    public void dropCredentials(HttpServletRequest request, HttpServletResponse response) {
        // The form handler owns the authentication cookie.
    }
}
