package org.motorbrot.slingmatrix.members.impl;

import java.io.IOException;
import jakarta.servlet.Servlet;
import org.apache.commons.lang3.StringEscapeUtils;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.SlingJakartaHttpServletResponse;
import org.apache.sling.api.auth.Authenticator;
import org.apache.sling.api.servlets.SlingJakartaAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = Servlet.class)
@SlingServletResourceTypes(resourceTypes = "sling-matrix/pages/loginpage", selectors = { "password", "logout" },
        extensions = "html", methods = { "GET", "POST" })
public final class LoginActionsServlet extends SlingJakartaAllMethodsServlet {
    @Reference private Authenticator authenticator;

    @Override
    protected void doGet(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException {
        if (!"password".equals(request.getRequestPathInfo().getSelectorString())) { response.sendError(405); return; }
        if ("anonymous".equals(request.getResourceResolver().getUserID())) { response.sendError(401); return; }
        response.setContentType("text/html;charset=UTF-8");
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("Referrer-Policy", "same-origin");
        response.getWriter().println("<!doctype html><html lang=en><head><meta charset=utf-8>"
                + "<meta name=viewport content=\"width=device-width, initial-scale=1\"><title>Change password</title>"
                + "<link rel=stylesheet href=\"/apps/sling-matrix/css/public/public.min.css\"></head>"
                + "<body class=matrix-page><main><section class=\"member-login member-password\">"
                + "<h1>Change password</h1><p class=member-login__intro>Choose a new password of at least 12 characters.</p>"
                + "<form class=member-login__form method=post>"
                + "<label for=current-password>Current password</label><input id=current-password type=password name=old autocomplete=current-password required>"
                + "<label for=new-password>New password</label><input id=new-password type=password name=password minlength=12 autocomplete=new-password required>"
                + "<button type=submit>Change password</button></form>"
                + "<div class=member-login__actions><a href=\"" + StringEscapeUtils.escapeHtml4(request.getResource().getPath())
                + ".html\">Back to login</a></div>"
                + "</section></main></body></html>");
    }

    @Override
    protected void doPost(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException {
        if (!SameOrigin.check(request)) { response.sendError(403); return; }
        response.setHeader("Cache-Control", "private, no-store");
        if ("logout".equals(request.getRequestPathInfo().getSelectorString())) {
            authenticator.logout(request, response);
            return;
        }
        if (!"password".equals(request.getRequestPathInfo().getSelectorString())) { response.sendError(404); return; }
        String id = request.getResourceResolver().getUserID();
        String password = request.getParameter("password");
        if (id == null || "anonymous".equals(id)) { response.sendError(401); return; }
        if (password == null || password.length() < 12 || request.getParameter("old") == null) { response.sendError(400); return; }
        try {
            javax.jcr.Session session = request.getResourceResolver().adaptTo(javax.jcr.Session.class);
            UserManager manager = session instanceof JackrabbitSession ? ((JackrabbitSession) session).getUserManager() : null;
            Authorizable authorizable = manager == null ? null : manager.getAuthorizable(id);
            if (!(authorizable instanceof User) || !authorizable.getPath().startsWith("/home/users/sling-matrix/")) {
                response.sendError(403); return;
            }
            ((User) authorizable).changePassword(password, request.getParameter("old"));
            session.save();
            response.sendRedirect(request.getResource().getPath() + ".html");
        } catch (Exception e) {
            response.sendError(403, "Password could not be changed");
        }
    }
}
