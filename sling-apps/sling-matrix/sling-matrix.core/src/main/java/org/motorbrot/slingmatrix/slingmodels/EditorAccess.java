package org.motorbrot.slingmatrix.slingmodels;

import javax.jcr.RepositoryException;
import javax.jcr.Session;

import org.apache.sling.api.SlingJakartaHttpServletRequest;

/** Fail closed when deciding whether to expose authoring controls. */
final class EditorAccess {
    private EditorAccess() {
    }

    static boolean canEdit(SlingJakartaHttpServletRequest request) {
        String userId = request.getResourceResolver().getUserID();
        if (userId == null || "anonymous".equals(userId)) {
            return false;
        }
        Session session = request.getResourceResolver().adaptTo(Session.class);
        if (session == null) {
            return false;
        }
        try {
            return session.hasPermission(request.getResource().getPath(), Session.ACTION_SET_PROPERTY);
        } catch (RepositoryException e) {
            return false;
        }
    }
}
