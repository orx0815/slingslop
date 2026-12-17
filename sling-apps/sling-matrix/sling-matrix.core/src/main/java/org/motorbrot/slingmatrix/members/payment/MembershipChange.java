package org.motorbrot.slingmatrix.members.payment;

import java.time.Instant;

public record MembershipChange(String eventId, String memberId, String externalRef, Kind kind, Instant validUntil) {
    public enum Kind { GRANT, REVOKE }
}
