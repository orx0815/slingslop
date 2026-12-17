package org.motorbrot.slingmatrix.slingmodels;

import java.util.List;
import javax.inject.Inject;
import javax.jcr.Session;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.motorbrot.slingmatrix.members.impl.PaymentProviderRegistry;

@Model(adaptables = SlingJakartaHttpServletRequest.class)
public final class PaymentLinks {
    private final SlingJakartaHttpServletRequest request;
    @OSGiService private PaymentProviderRegistry providers;
    @Inject public PaymentLinks(@Self SlingJakartaHttpServletRequest request) { this.request = request; }
    public List<String> getProviders() {
        try {
            Session session = request.getResourceResolver().adaptTo(Session.class);
            if (!(session instanceof JackrabbitSession)) return List.of();
            Authorizable user = ((JackrabbitSession) session).getUserManager().getAuthorizable(request.getResourceResolver().getUserID());
            return user != null && user.getPath().startsWith("/home/users/sling-matrix/") ? providers.ids() : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }
}
