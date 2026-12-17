package org.motorbrot.slingmatrix.members;

import java.time.Instant;
import java.util.List;

import javax.jcr.RepositoryException;
import org.apache.sling.api.resource.ResourceResolver;
import org.motorbrot.slingmatrix.members.payment.MembershipChange;

/** Membership operations use the caller's resolver and repository permissions. */
public interface MembershipService {
    record Member(String id, String displayName, boolean active, Instant validUntil,
                  String source, String note, String externalRef) { }
    record Credentials(String loginName, String password) { }

    default Credentials createMember(ResourceResolver resolver, String displayName, String loginName,
                                     Instant validUntil, String note) throws RepositoryException {
        return createMember(resolver, displayName, loginName, validUntil, note, null);
    }
    /** A blank password requests a securely generated one. */
    Credentials createMember(ResourceResolver resolver, String displayName, String loginName,
                             Instant validUntil, String note, String password) throws RepositoryException;
    void grant(ResourceResolver resolver, String member, Instant validUntil, String source,
               String note) throws RepositoryException;
    void revoke(ResourceResolver resolver, String member, String source, String note) throws RepositoryException;
    Credentials resetPassword(ResourceResolver resolver, String member) throws RepositoryException;
    void delete(ResourceResolver resolver, String member) throws RepositoryException;
    List<Member> list(ResourceResolver resolver) throws RepositoryException;
    /** Atomically apply a notification and record its event IDs for retry safety. */
    void applyNotification(ResourceResolver resolver, String provider, List<MembershipChange> changes) throws RepositoryException;
}
