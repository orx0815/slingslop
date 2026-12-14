package org.motorbrot.slingslop.integrationtest.fake;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.motorbrot.slingmatrix.members.MembershipService.Member;
import org.motorbrot.slingmatrix.members.payment.MembershipChange;
import org.motorbrot.slingmatrix.members.payment.PaymentProvider;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

/** Packaged into a temporary test-only bundle, never included in the launcher. */
public final class FakePaymentActivator implements BundleActivator {
    @Override public void start(BundleContext context) { context.registerService(PaymentProvider.class, new Provider(), null); }
    @Override public void stop(BundleContext context) { }

    public static final class Provider implements PaymentProvider {
        @Override public String id() { return "fake"; }
        @Override public URI startCheckout(Member member, URI returnTo) { return URI.create("https://example.test/checkout"); }
        @Override public Optional<URI> manageUrl(Member member) { return Optional.empty(); }
        @Override public List<MembershipChange> handleNotification(Map<String, String> headers, byte[] rawBody) {
            if (!"valid-test-signature".equals(headers.get("x-fake-signature"))) throw new SecurityException("Bad signature");
            String[] fields = new String(rawBody, StandardCharsets.UTF_8).split(":", -1);
            if (fields.length != 2) throw new IllegalArgumentException("Bad test event");
            return List.of(new MembershipChange("fake-event-" + fields[0], fields[0], "fake-customer",
                    MembershipChange.Kind.valueOf(fields[1]), Instant.parse("2098-01-01T00:00:00Z")));
        }
    }
}
