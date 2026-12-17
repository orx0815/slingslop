package org.motorbrot.slingmatrix.members.impl;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.User;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.ResourceResolver;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.motorbrot.slingmatrix.members.payment.MembershipChange;
import org.osgi.service.component.annotations.Component;

@Component(service = MembershipService.class)
public final class MembershipServiceImpl implements MembershipService {
    private static final String USERS = "/home/users/sling-matrix/";
    private static final String GROUP = "sling-matrix-members";
    private static final String RECORDS = "/var/sling-matrix/members/records";
    private static final String EVENTS = "/var/sling-matrix/members/events";
    private static final char[] PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    public Credentials createMember(ResourceResolver resolver, String displayName, String loginName,
                                    Instant validUntil, String note, String requestedPassword) throws RepositoryException {
        if (displayName == null || displayName.isBlank()) throw new IllegalArgumentException("Display name required");
        if (requestedPassword != null && !requestedPassword.isEmpty()
                && (requestedPassword.isBlank() || requestedPassword.length() < 12 || requestedPassword.length() > 256)) {
            throw new IllegalArgumentException("Password must be between 12 and 256 characters");
        }
        UserManager manager = manager(resolver);
        String id = loginName == null || loginName.isBlank() ? slug(displayName) : loginName.trim();
        if (!id.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}")) throw new IllegalArgumentException("Invalid login name");
        if (manager.getAuthorizable(id) != null) throw new IllegalArgumentException("Login name already exists");
        String password = requestedPassword == null || requestedPassword.isEmpty() ? password() : requestedPassword;
        User user = manager.createUser(id, password, () -> id, "sling-matrix");
        user.setProperty("profile/displayName", session(resolver).getValueFactory().createValue(displayName.trim()));
        group(manager).addMember(user);
        update(resolver, user, validUntil, "manual", note);
        session(resolver).save();
        return new Credentials(id, password);
    }

    @Override
    public void grant(ResourceResolver resolver, String member, Instant validUntil, String source, String note)
            throws RepositoryException {
        UserManager manager = manager(resolver);
        User user = member(manager, member);
        group(manager).addMember(user);
        update(resolver, user, validUntil, source, note);
        session(resolver).save();
    }

    @Override
    public void revoke(ResourceResolver resolver, String member, String source, String note) throws RepositoryException {
        UserManager manager = manager(resolver);
        User user = member(manager, member);
        group(manager).removeMember(user);
        Node data = data(resolver, user);
        Instant until = data.hasProperty("validUntil") ? Instant.parse(data.getProperty("validUntil").getString()) : null;
        update(resolver, user, until, source, note);
        session(resolver).save();
    }

    @Override
    public Credentials resetPassword(ResourceResolver resolver, String member) throws RepositoryException {
        User user = member(manager(resolver), member);
        String password = password();
        user.changePassword(password);
        session(resolver).save();
        return new Credentials(user.getID(), password);
    }

    @Override
    public void delete(ResourceResolver resolver, String member) throws RepositoryException {
        User user = member(manager(resolver), member);
        data(resolver, user).remove();
        user.remove();
        session(resolver).save();
    }

    @Override
    public List<Member> list(ResourceResolver resolver) throws RepositoryException {
        UserManager manager = manager(resolver);
        Group group = group(manager);
        List<Member> result = new ArrayList<>();
        Iterator<Authorizable> users = manager.findAuthorizables("rep:principalName", null, UserManager.SEARCH_TYPE_USER);
        while (users.hasNext()) {
            Authorizable a = users.next();
            if (!(a instanceof User) || !a.getPath().startsWith(USERS)) continue;
            Node node = existingData(resolver, (User) a);
            String until = property(node, "validUntil");
            String name = a.hasProperty("profile/displayName") ? a.getProperty("profile/displayName")[0].getString() : a.getID();
            result.add(new Member(a.getID(), name, group.isDeclaredMember(a),
                    until.isEmpty() ? null : Instant.parse(until), property(node, "source"),
                    property(node, "note"), property(node, "externalRef")));
        }
        return result;
    }

    @Override
    public void applyNotification(ResourceResolver resolver, String provider, List<MembershipChange> changes) throws RepositoryException {
        UserManager manager = manager(resolver);
        Group group = group(manager);
        Node ledger = session(resolver).getNode(EVENTS);
        Set<String> seen = new LinkedHashSet<>();
        if (ledger.hasProperty("membershipProcessedEvents")) {
            for (javax.jcr.Value value : ledger.getProperty("membershipProcessedEvents").getValues()) seen.add(value.getString());
        }
        // All changes and the deduplication ledger are committed in the same JCR save.
        Set<String> previouslySeen = new LinkedHashSet<>(seen);
        for (MembershipChange change : changes) {
            if (change.eventId() == null || change.eventId().isBlank() || change.kind() == null) {
                throw new IllegalArgumentException("Invalid payment notification");
            }
            String event = provider + ":" + change.eventId();
            if (previouslySeen.contains(event)) continue;
            User user = member(manager, change.memberId());
            if (change.kind() == MembershipChange.Kind.GRANT) group.addMember(user);
            else group.removeMember(user);
            update(resolver, user, change.validUntil(), provider, "");
            if (change.externalRef() != null) data(resolver, user).setProperty("externalRef", change.externalRef());
            seen.add(event);
        }
        ledger.setProperty("membershipProcessedEvents", seen.toArray(String[]::new));
        session(resolver).save();
    }

    private static UserManager manager(ResourceResolver resolver) throws RepositoryException {
        Session session = session(resolver);
        if (!(session instanceof JackrabbitSession)) throw new RepositoryException("User manager unavailable");
        return ((JackrabbitSession) session).getUserManager();
    }
    private static Session session(ResourceResolver resolver) throws RepositoryException {
        Session session = resolver.adaptTo(Session.class);
        if (session == null) throw new RepositoryException("Repository session unavailable");
        return session;
    }
    private static User member(UserManager manager, String id) throws RepositoryException {
        Authorizable a = manager.getAuthorizable(id);
        if (!(a instanceof User) || !a.getPath().startsWith(USERS)) throw new RepositoryException("Not a Matrix member user");
        return (User) a;
    }
    private static Group group(UserManager manager) throws RepositoryException {
        Authorizable a = manager.getAuthorizable(GROUP);
        if (!(a instanceof Group)) throw new RepositoryException("Members group missing");
        return (Group) a;
    }
    private static Node data(ResourceResolver resolver, User user) throws RepositoryException {
        Node root = session(resolver).getNode(RECORDS);
        String id = user.getID();
        return root.hasNode(id) ? root.getNode(id) : root.addNode(id, "nt:unstructured");
    }
    private static Node existingData(ResourceResolver resolver, User user) throws RepositoryException {
        // A missing record must not silently turn an expiring membership into an indefinite one.
        return session(resolver).getNode(RECORDS).getNode(user.getID());
    }
    private static String property(Node node, String name) throws RepositoryException {
        return node.hasProperty(name) ? node.getProperty(name).getString() : "";
    }
    private static void update(ResourceResolver resolver, User user, Instant until, String source, String note)
            throws RepositoryException {
        Node node = data(resolver, user);
        node.setProperty("validUntil", until == null ? null : until.toString());
        node.setProperty("source", source == null ? "manual" : source);
        node.setProperty("note", note == null ? "" : note);
        node.setProperty("changedBy", resolver.getUserID());
        node.setProperty("changedAt", Instant.now().toString());
    }
    private static String password() {
        StringBuilder result = new StringBuilder(20);
        for (int i = 0; i < 20; i++) result.append(PASSWORD_CHARS[RANDOM.nextInt(PASSWORD_CHARS.length)]);
        return result.toString();
    }
    private static String slug(String name) {
        String id = Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return id.length() > 64 ? id.substring(0, 64) : id;
    }
}
