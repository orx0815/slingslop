package org.motorbrot.slingmatrix.members.payment;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.motorbrot.slingmatrix.members.MembershipService.Member;

/** Providers authenticate notifications before returning any changes. */
public interface PaymentProvider {
    String id();
    URI startCheckout(Member member, URI returnTo);
    Optional<URI> manageUrl(Member member);
    List<MembershipChange> handleNotification(Map<String, String> headers, byte[] rawBody);
}
