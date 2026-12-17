package org.motorbrot.slingmatrix.members.impl;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.junit.Test;
import org.motorbrot.slingmatrix.members.MembershipService;

public class MembershipExpiryJobTest {
    @Test
    public void revokesOnlyActiveExpiredMemberships() throws Exception {
        MembershipExpiryJob job = new MembershipExpiryJob();
        ResourceResolverFactory factory = mock(ResourceResolverFactory.class);
        ResourceResolver resolver = mock(ResourceResolver.class);
        MembershipService service = mock(MembershipService.class);
        set(job, "resolvers", factory);
        set(job, "memberships", service);
        when(factory.getServiceResourceResolver(anyMap())).thenReturn(resolver);
        when(service.list(resolver)).thenReturn(List.of(
                new MembershipService.Member("expired", "Expired", true, Instant.parse("2000-01-01T00:00:00Z"), "manual", "cash", ""),
                new MembershipService.Member("permanent", "Permanent", true, null, "manual", "", ""),
                new MembershipService.Member("revoked", "Revoked", false, Instant.parse("2000-01-01T00:00:00Z"), "manual", "", "")));
        job.run();
        verify(service).list(resolver);
        verify(service).revoke(resolver, "expired", "manual", "cash");
        verifyNoMoreInteractions(service);
        verify(resolver).close();
    }
    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
