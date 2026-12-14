package org.motorbrot.slingmatrix.members.impl;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.Session;
import javax.jcr.Value;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.SlingJakartaHttpServletResponse;
import org.apache.sling.api.request.RequestPathInfo;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.junit.Test;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.motorbrot.slingmatrix.members.payment.MembershipChange;
import org.motorbrot.slingmatrix.members.payment.PaymentProvider;

public class PaymentNotificationTest {
    private static final MembershipChange CHANGE = new MembershipChange("event-1", "member", "customer-1",
            MembershipChange.Kind.GRANT, Instant.parse("2098-01-01T00:00:00Z"));

    @Test
    public void verifiesFakeProviderBeforeUsingServiceResolver() throws Exception {
        PaymentNotificationServlet servlet = new PaymentNotificationServlet();
        ResourceResolverFactory factory = mock(ResourceResolverFactory.class);
        ResourceResolver resolver = mock(ResourceResolver.class);
        MembershipService memberships = mock(MembershipService.class);
        set(servlet, "resolvers", factory);
        set(servlet, "memberships", memberships);
        when(factory.getServiceResourceResolver(anyMap())).thenReturn(resolver);
        PaymentProviderRegistry registry = new PaymentProviderRegistry();
        registry.bindProvider(new FakeProvider());
        set(servlet, "providers", registry);

        SlingJakartaHttpServletResponse accepted = mock(SlingJakartaHttpServletResponse.class);
        servlet.doPost(request("valid"), accepted);
        verify(accepted).setStatus(204);
        verify(memberships).applyNotification(resolver, "fake", List.of(CHANGE));

        SlingJakartaHttpServletResponse rejected = mock(SlingJakartaHttpServletResponse.class);
        servlet.doPost(request("invalid"), rejected);
        verify(rejected).sendError(403);
        verify(factory, times(1)).getServiceResourceResolver(anyMap());
    }

    @Test
    public void duplicateEventsDoNotApplyMembershipTwice() throws Exception {
        ResourceResolver resolver = mock(ResourceResolver.class);
        JackrabbitSession session = mock(JackrabbitSession.class);
        UserManager manager = mock(UserManager.class);
        Group group = mock(Group.class);
        User user = mock(User.class);
        Node ledger = mock(Node.class);
        Node records = mock(Node.class);
        Node record = mock(Node.class);
        Property events = mock(Property.class);
        Value event = mock(Value.class);
        when(resolver.adaptTo(Session.class)).thenReturn(session);
        when(resolver.getUserID()).thenReturn("service");
        when(session.getUserManager()).thenReturn(manager);
        when(manager.getAuthorizable("sling-matrix-members")).thenReturn(group);
        when(manager.getAuthorizable("member")).thenReturn(user);
        when(user.getPath()).thenReturn("/home/users/sling-matrix/member");
        when(user.getID()).thenReturn("member");
        when(session.getNode("/var/sling-matrix/members/events")).thenReturn(ledger);
        when(session.getNode("/var/sling-matrix/members/records")).thenReturn(records);
        when(records.hasNode("member")).thenReturn(true);
        when(records.getNode("member")).thenReturn(record);
        when(ledger.hasProperty("membershipProcessedEvents")).thenReturn(false, true);
        when(ledger.getProperty("membershipProcessedEvents")).thenReturn(events);
        when(events.getValues()).thenReturn(new Value[] { event });
        when(event.getString()).thenReturn("fake:event-1");

        MembershipService service = new MembershipServiceImpl();
        service.applyNotification(resolver, "fake", List.of(CHANGE));
        service.applyNotification(resolver, "fake", List.of(CHANGE));
        verify(group, times(1)).addMember(user);
        verify(record, times(1)).setProperty("externalRef", "customer-1");
        verify(ledger, times(2)).setProperty(eq("membershipProcessedEvents"), aryEq(new String[] { "fake:event-1" }));
    }

    private static SlingJakartaHttpServletRequest request(String signature) throws IOException {
        SlingJakartaHttpServletRequest request = mock(SlingJakartaHttpServletRequest.class);
        RequestPathInfo path = mock(RequestPathInfo.class);
        when(request.getRequestPathInfo()).thenReturn(path);
        when(path.getSelectors()).thenReturn(new String[] { "notify", "fake" });
        when(request.getHeaderNames()).thenReturn(Collections.enumeration(List.of("X-Signature")));
        when(request.getHeader("X-Signature")).thenReturn(signature);
        ByteArrayInputStream data = new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
        when(request.getInputStream()).thenReturn(new ServletInputStream() {
            @Override public int read() { return data.read(); }
            @Override public boolean isFinished() { return data.available() == 0; }
            @Override public boolean isReady() { return true; }
            @Override public void setReadListener(ReadListener listener) { }
        });
        return request;
    }
    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
    private static final class FakeProvider implements PaymentProvider {
        @Override public String id() { return "fake"; }
        @Override public URI startCheckout(MembershipService.Member member, URI returnTo) { return returnTo; }
        @Override public Optional<URI> manageUrl(MembershipService.Member member) { return Optional.empty(); }
        @Override public List<MembershipChange> handleNotification(Map<String, String> headers, byte[] rawBody) {
            if (!"valid".equals(headers.get("x-signature")) || !"body".equals(new String(rawBody, StandardCharsets.UTF_8))) {
                throw new SecurityException("Bad signature");
            }
            return List.of(CHANGE);
        }
    }
}
