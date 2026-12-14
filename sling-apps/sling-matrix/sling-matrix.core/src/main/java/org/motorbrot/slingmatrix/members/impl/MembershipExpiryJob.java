package org.motorbrot.slingmatrix.members.impl;

import java.time.Instant;
import java.util.Map;

import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = Runnable.class, property = { "scheduler.period:Long=3600", "scheduler.concurrent:Boolean=false" })
public final class MembershipExpiryJob implements Runnable {
    private static final Logger LOG = LoggerFactory.getLogger(MembershipExpiryJob.class);
    @Reference private ResourceResolverFactory resolvers;
    @Reference private MembershipService memberships;

    @Override
    public void run() {
        try (ResourceResolver resolver = resolvers.getServiceResourceResolver(
                Map.of(ResourceResolverFactory.SUBSERVICE, "members"))) {
            Instant now = Instant.now();
            for (MembershipService.Member member : memberships.list(resolver)) {
                if (member.active() && member.validUntil() != null && !member.validUntil().isAfter(now)) {
                    memberships.revoke(resolver, member.id(), member.source(), member.note());
                }
            }
        } catch (Exception e) {
            LOG.error("Unable to expire Matrix memberships", e);
        }
    }
}
