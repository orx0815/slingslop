package org.motorbrot.slingmatrix.members.impl;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.motorbrot.slingmatrix.members.payment.PaymentProvider;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;

/** Dynamic registry shared by the login page, checkout and notification endpoints. */
@Component(service = PaymentProviderRegistry.class)
public final class PaymentProviderRegistry {
    private final List<PaymentProvider> providers = new CopyOnWriteArrayList<>();
    @Reference(service = PaymentProvider.class, cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    void bindProvider(PaymentProvider provider) { providers.add(provider); }
    void unbindProvider(PaymentProvider provider) { providers.remove(provider); }
    public List<String> ids() {
        return providers.stream().map(PaymentProvider::id).filter(id -> id != null && id.matches("[a-zA-Z0-9_-]+"))
                .distinct().sorted().toList();
    }
    PaymentProvider get(String id) { return providers.stream().filter(p -> id.equals(p.id())).findFirst().orElse(null); }
}
