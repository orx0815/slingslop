package org.motorbrot.slingmatrix.members.impl;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import jakarta.servlet.Servlet;
import jakarta.servlet.ServletException;
import org.apache.commons.lang3.StringEscapeUtils;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.SlingJakartaHttpServletResponse;
import org.apache.sling.api.servlets.SlingJakartaAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = Servlet.class)
@SlingServletResourceTypes(resourceTypes = "sling-matrix/pages/membersadmin", methods = { "GET", "POST" }, extensions = "html")
public final class MembersAdminServlet extends SlingJakartaAllMethodsServlet {
    @Reference private MembershipService memberships;

    @Override
    protected void doGet(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException {
        prepare(response);
        try {
            PrintWriter out = response.getWriter();
            start(out, "Manage members");
            out.println("<main class=admin-shell><header class=page-header><p class=eyebrow>Sling Matrix / Administration</p><h1>Manage members</h1><p>Create accounts and manage access to the members area.</p></header>");
            out.println("<section class=panel><h2>Add member</h2><p class=hint>Leave the password blank to generate a secure one. It is shown once after creation.</p><form method=post>");
            out.println("<input type=hidden name=action value=create><div class=field-grid><label>Display name <input name=displayName autocomplete=off required></label>");
            out.println("<label>Login name <span class=optional>Optional; generated from the name</span><input name=loginName autocomplete=off></label>");
            out.println("<label>Password <span class=optional>Optional; at least 12 characters</span><input type=password name=password minlength=12 maxlength=256 autocomplete=new-password></label>");
            out.println("<label>Paid until <span class=optional>Optional</span><input type=date name=validUntil></label>");
            out.println("<label class=field-wide>Note <span class=optional>Optional</span><input name=note></label></div><button type=submit>Create member</button></form></section><section class=members><h2>Members</h2>");
            boolean any = false;
            for (MembershipService.Member member : memberships.list(request.getResourceResolver())) {
                any = true;
                String state = member.active() ? "active" : member.validUntil() != null && !member.validUntil().isAfter(Instant.now()) ? "expired" : "revoked";
                out.println("<section class=panel><div class=member-heading><h3>" + esc(member.displayName()) + " <span class=member-id>(" + esc(member.id()) + ")</span></h3><span class=\"status status-" + state + "\">" + state + "</span></div>");
                out.println("<p class=hint>Paid until: " + esc(member.validUntil() == null ? "no end date" : member.validUntil().toString())
                        + " · source: " + esc(member.source()) + " · " + esc(member.note()) + "</p>");
                out.println("<form method=post><input type=hidden name=member value=\"" + esc(member.id()) + "\">");
                out.println("<div class=field-grid><label>Paid until <input type=date name=validUntil></label><label>Note <input name=note></label></div>");
                out.println("<div class=actions><button name=action value=grant>Grant / extend</button><button class=secondary name=action value=revoke>Revoke</button>");
                out.println("<button class=secondary name=action value=reset>Reset password</button><button class=danger name=action value=delete>Delete</button></div></form></section>");
            }
            if (!any) out.println("<p class=empty>No members yet. Create the first account above.</p>");
            out.println("</section></main></body></html>");
        } catch (Exception e) {
            throw new IOException("Unable to list members", e);
        }
    }

    @Override
    protected void doPost(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException, ServletException {
        if (!SameOrigin.check(request)) { response.sendError(403); return; }
        prepare(response);
        try {
            String action = request.getParameter("action");
            String member = request.getParameter("member");
            String note = request.getParameter("note");
            MembershipService.Credentials credentials = null;
            if ("create".equals(action)) {
                credentials = memberships.createMember(request.getResourceResolver(), request.getParameter("displayName"),
                        request.getParameter("loginName"), until(request.getParameter("validUntil")), note, request.getParameter("password"));
            } else if ("grant".equals(action)) {
                memberships.grant(request.getResourceResolver(), member, until(request.getParameter("validUntil")), "manual", note);
            } else if ("revoke".equals(action)) {
                memberships.revoke(request.getResourceResolver(), member, "manual", note);
            } else if ("reset".equals(action)) {
                credentials = memberships.resetPassword(request.getResourceResolver(), member);
            } else if ("delete".equals(action)) {
                memberships.delete(request.getResourceResolver(), member);
            } else { response.sendError(400); return; }
            if (credentials == null) { response.sendRedirect(request.getResource().getPath() + ".html"); return; }
            PrintWriter out = response.getWriter();
            response.setHeader("Referrer-Policy", "no-referrer");
            start(out, "Member login slip");
            out.println("<main class=admin-shell><section class=panel><p class=eyebrow>Sling Matrix / Administration</p><h1>Member login slip</h1><p>Keep this password safe; it will not be shown again.</p>");
            out.println("<p>Site: " + esc(request.getHeader("Host")) + "/content/sling-matrix/login.html</p>");
            out.println("<p>Login: " + esc(credentials.loginName()) + "</p><p>Password: " + esc(credentials.password()) + "</p>");
            out.println("<div class=actions><button type=button onclick=\"window.print()\">Print</button><a class=back-link href=\"" + esc(request.getResource().getPath()) + ".html\">Back to members</a></div></section></main></body></html>");
        } catch (IllegalArgumentException e) {
            org.slf4j.LoggerFactory.getLogger(MembersAdminServlet.class).warn("Invalid membership request", e);
            response.sendError(400, "Invalid member details");
        } catch (Exception e) {
            throw new ServletException("Unable to update member", e);
        }
    }
    private static Instant until(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value).plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
    private static void prepare(SlingJakartaHttpServletResponse response) {
        response.setContentType("text/html;charset=UTF-8");
        response.setHeader("Cache-Control", "private, no-store");
        // Browsers that omit Origin on form POSTs must be able to send the
        // same-origin Referer required by SameOrigin.check.
        response.setHeader("Referrer-Policy", "same-origin");
    }
    private static void start(PrintWriter out, String title) {
        out.println("<!doctype html><html lang=en><head><meta charset=utf-8><meta name=viewport content=\"width=device-width, initial-scale=1\"><title>" + esc(title) + "</title><link rel=stylesheet href=\"/apps/sling-matrix/pages/membersadmin/members-admin.css\"></head><body>");
    }
    private static String esc(String value) { return StringEscapeUtils.escapeHtml4(value == null ? "" : value); }
}
