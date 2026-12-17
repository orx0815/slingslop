package org.motorbrot.slingslop.integrationtest;

import static org.junit.Assert.*;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.Test;
import org.apache.felix.utils.json.JSONParser;
import org.motorbrot.slingslop.integrationtest.fake.FakePaymentActivator;

/** End-to-end tests exercise Oak permissions with actual form-auth cookies. */
public class MembersIT {
    private static final String BASE = System.getProperty("launchpad.http.server.url").replaceAll("/$", "");
    private static final String ADMIN = "/content/sling-matrix/admin/members.html";
    private static final String PAGE = "/content/sling-matrix/home/members/welcome.html";
    private static final String MEMBERS_ROOT = "/content/sling-matrix/home/members.html";
    private static final String MEMBERS_PARSYS = "/content/sling-matrix/home/members/jcr:content/main";
    private static final String LOGIN = "/content/sling-matrix/login/j_security_check";
    private static final String AUTH = "Basic " + Base64.getEncoder().encodeToString("admin:admin".getBytes(StandardCharsets.UTF_8));

    @Test
    public void browserFormAcceptsRefererAndChosenPassword() throws Exception {
        String id = "form-" + UUID.randomUUID().toString().substring(0, 12);
        String password = "custom-password<&-123";
        HttpClient admin = client();
        HttpClient member = client();
        try {
            HttpResponse<String> page = get(admin, ADMIN, true);
            assertEquals(200, page.statusCode());
            assertEquals("same-origin", page.headers().firstValue("referrer-policy").orElse(""));
            assertTrue(page.body().contains("name=password"));
            assertEquals(200, get(admin, "/apps/sling-matrix/pages/membersadmin/members-admin.css", true).statusCode());
            String fields = "action=create&displayName=Form+Member&loginName=" + encode(id) + "&password=" + encode(password);
            HttpRequest missingOrigin = HttpRequest.newBuilder(URI.create(BASE + ADMIN)).header("Authorization", AUTH)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(fields)).build();
            assertEquals(403, admin.send(missingOrigin, HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(400, post(admin, ADMIN, Map.of("action", "create", "displayName", "Form Member",
                    "loginName", id, "password", "short"), true).statusCode());
            HttpRequest referer = HttpRequest.newBuilder(URI.create(BASE + ADMIN)).header("Authorization", AUTH)
                    .header("Referer", BASE + ADMIN).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(fields)).build();
            HttpResponse<String> slip = admin.send(referer, HttpResponse.BodyHandlers.ofString());
            assertEquals(slip.body(), 200, slip.statusCode());
            assertEquals("no-referrer", slip.headers().firstValue("referrer-policy").orElse(""));
            assertTrue(slip.body().contains("custom-password&lt;&amp;-123"));
            assertEquals(200, post(member, LOGIN, Map.of("j_username", id, "j_password", password, "j_validate", "true"), false).statusCode());
            assertEquals(200, get(member, PAGE, false).statusCode());
        } finally {
            post(admin, ADMIN, Map.of("action", "delete", "member", id), true);
        }
    }

    @Test
    public void membershipAndProtectedMetadata() throws Exception {
        String id = "it-" + UUID.randomUUID().toString().substring(0, 12);
        HttpClient admin = client();
        HttpClient member = client();
        HttpClient outsider = client();
        HttpClient anonymous = client();
        String outsiderId = id + "-outsider";
        try {
            HttpResponse<String> denied = get(anonymous, PAGE, false);
            assertEquals(302, denied.statusCode());
            assertTrue(denied.headers().firstValue("location").orElse("").contains("/content/sling-matrix/login.html"));
            assertFalse(denied.body().contains("only for members"));
            HttpResponse<String> requested = get(anonymous, PAGE + "?from=test", false);
            assertTrue(requested.headers().firstValue("location").orElse("").contains("returnTo=" + encode(PAGE + "?from=test")));
            HttpResponse<String> plainClient = anonymous.send(HttpRequest.newBuilder(URI.create(BASE + PAGE)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(302, plainClient.statusCode());
            HttpResponse<String> unrelatedCookie = anonymous.send(HttpRequest.newBuilder(URI.create(BASE + PAGE))
                    .header("Cookie", "preference=dark").GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals("An unrelated cookie must not prevent anonymous login", 302, unrelatedCookie.statusCode());

            assertEquals(200, post(admin, "/system/userManager/user.create.html",
                    Map.of(":name", outsiderId, "pwd", "test-only-password", "pwdConfirm", "test-only-password"), true).statusCode());
            assertEquals(200, post(outsider, LOGIN, Map.of("j_username", outsiderId, "j_password", "test-only-password", "j_validate", "true"), false).statusCode());
            assertTrue(get(outsider, PAGE, false).statusCode() >= 400);
            HttpRequest foreignPost = HttpRequest.newBuilder(URI.create(BASE + ADMIN)).header("Authorization", AUTH)
                    .header("Origin", "https://evil.example").header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("action=revoke&member=" + encode(id))).build();
            assertEquals(403, admin.send(foreignPost, HttpResponse.BodyHandlers.ofString()).statusCode());

            HttpResponse<String> slip = post(admin, ADMIN, Map.of("action", "create", "displayName", "Test Member",
                    "loginName", id, "validUntil", "2098-01-01", "note", "integration test"), true);
            assertEquals(slip.body(), 200, slip.statusCode());
            Matcher password = Pattern.compile("<p>Password: ([A-Za-z0-9]+)</p>").matcher(slip.body());
            assertTrue("Password is returned on the slip", password.find());
            assertEquals(403, post(member, LOGIN, Map.of("j_username", id, "j_password", "incorrect-password", "j_validate", "true"), false).statusCode());
            assertEquals(200, post(member, LOGIN, Map.of("j_username", id, "j_password", password.group(1), "j_validate", "true"), false).statusCode());
            HttpResponse<String> editorPage = get(admin, MEMBERS_ROOT, true);
            assertEquals(200, editorPage.statusCode());
            assertTrue("Editor sees the component add control", editorPage.body().contains("parsys__add-btn"));
            HttpResponse<String> picker = get(admin, MEMBERS_PARSYS + ".parsys-picker.html", true);
            assertEquals(200, picker.statusCode());
            assertTrue(picker.body().contains("sling-matrix/components/text-block"));
            String component = MEMBERS_PARSYS + "/" + id;
            try {
                HttpResponse<String> added = post(admin, component, Map.of("jcr:primaryType", "nt:unstructured",
                        "sling:resourceType", "sling-matrix/components/text-block", "text", "<p>Integration component</p>"), true);
                assertTrue("Editor can add a component: " + added.statusCode(), added.statusCode() < 400);
                assertTrue(get(admin, MEMBERS_ROOT, true).body().contains("Integration component"));
            } finally {
                post(admin, component, Map.of(":operation", "delete"), true);
            }
            HttpResponse<String> memberRoot = get(member, MEMBERS_ROOT, false);
            assertEquals(200, memberRoot.statusCode());
            assertFalse("Read-only members do not see editing controls", memberRoot.body().contains("parsys__add-btn"));
            assertFalse(get(member, "/content/sling-matrix/login.html", false).body().contains("Pay online"));
            HttpResponse<String> page = get(member, PAGE, false);
            assertEquals(200, page.statusCode());
            assertTrue(page.body().contains("only for members"));
            assertFalse(page.body().contains("editor-bundle"));
            assertFalse(page.body().contains("hx-get="));
            assertTrue(get(member, ADMIN, false).statusCode() >= 400);
            assertTrue(post(member, "/content/sling-matrix/home/members", Map.of("test", "forbidden"), false).statusCode() >= 400);
            assertProtected(member, id);
            // Sample content is reapplied on every deployment. Its installation
            // must not replace the independently configured protected ACLs.
            String pkg = "/org.motorbrot/slingslop.sling-matrix.sample-content-"
                    + System.getProperty("starter.sample-content.version") + ".zip";
            assertEquals(200, post(admin, "/bin/cpm/package.install.json" + pkg, Map.of(), true).statusCode());
            assertEquals(200, get(member, PAGE, false).statusCode());
            assertNotEquals(200, get(anonymous, PAGE, false).statusCode());
            assertNotEquals(200, get(outsider, PAGE, false).statusCode());
            assertNotEquals(200, get(member, ADMIN, false).statusCode());

            assertEquals(302, post(admin, ADMIN, Map.of("action", "revoke", "member", id), true).statusCode());
            assertTrue(get(member, PAGE, false).statusCode() >= 400);
            assertProtected(member, id);
            assertEquals(302, post(admin, ADMIN, Map.of("action", "grant", "member", id), true).statusCode());
            assertEquals(200, get(member, PAGE, false).statusCode());
            HttpResponse<String> passwordPage = get(member, "/content/sling-matrix/login.password.html", false);
            assertEquals(200, passwordPage.statusCode());
            assertEquals("same-origin", passwordPage.headers().firstValue("referrer-policy").orElse(""));
            assertTrue(passwordPage.body().contains("/apps/sling-matrix/css/public/public.min.css"));
            assertTrue(passwordPage.body().contains("member-login__form"));
            assertEquals(200, get(anonymous, "/apps/sling-matrix/css/public/public.min.css", false).statusCode());
            assertEquals(403, post(member, "/content/sling-matrix/login.password.html",
                    Map.of("old", "wrong-password", "password", "a-new-test-password"), false).statusCode());
            assertEquals(302, post(member, "/content/sling-matrix/login.password.html",
                    Map.of("old", password.group(1), "password", "a-new-test-password"), false).statusCode());
            post(member, "/content/sling-matrix/login.logout.html", Map.of(), false);
            assertNotEquals("Logout removes access", 200, get(member, PAGE, false).statusCode());
            assertEquals(403, post(member, LOGIN, Map.of("j_username", id, "j_password", password.group(1), "j_validate", "true"), false).statusCode());
            assertEquals(200, post(member, LOGIN, Map.of("j_username", id, "j_password", "a-new-test-password", "j_validate", "true"), false).statusCode());
            assertEquals(200, get(member, PAGE, false).statusCode());
            HttpResponse<String> reset = post(admin, ADMIN, Map.of("action", "reset", "member", id), true);
            Matcher newPassword = Pattern.compile("<p>Password: ([A-Za-z0-9]+)</p>").matcher(reset.body());
            assertEquals(200, reset.statusCode());
            assertTrue(newPassword.find());
            HttpClient resetLogin = client();
            assertEquals(403, post(resetLogin, LOGIN, Map.of("j_username", id, "j_password", "a-new-test-password", "j_validate", "true"), false).statusCode());
            assertEquals(200, post(resetLogin, LOGIN, Map.of("j_username", id, "j_password", newPassword.group(1), "j_validate", "true"), false).statusCode());
        } finally {
            post(admin, ADMIN, Map.of("action", "delete", "member", id), true);
            post(admin, "/system/userManager/user/" + outsiderId + ".delete.html", Map.of(), true);
        }
    }

    @Test
    public void signedNotificationsAreIdempotent() throws Exception {
        String id = "pay-" + UUID.randomUUID().toString().substring(0, 12);
        HttpClient admin = client();
        HttpClient member = client();
        try {
            HttpResponse<String> slip = post(admin, ADMIN, Map.of("action", "create", "displayName", "Payment Test", "loginName", id), true);
            assertEquals(200, slip.statusCode());
            Matcher password = Pattern.compile("<p>Password: ([A-Za-z0-9]+)</p>").matcher(slip.body());
            assertTrue(password.find());
            assertEquals(200, post(member, LOGIN, Map.of("j_username", id, "j_password", password.group(1), "j_validate", "true"), false).statusCode());
            assertEquals(302, post(admin, ADMIN, Map.of("action", "revoke", "member", id), true).statusCode());
            assertTrue(get(member, PAGE, false).statusCode() >= 400);
            installFakeProvider(admin);
            HttpResponse<String> loginPage = get(member, "/content/sling-matrix/login.html", false);
            assertTrue("Registered provider exposes checkout", loginPage.body().contains("login.checkout.fake.html"));
            HttpResponse<String> checkout = post(member, "/content/sling-matrix/login.checkout.fake.html", Map.of(), false);
            assertEquals(302, checkout.statusCode());
            assertEquals("https://example.test/checkout", checkout.headers().firstValue("location").orElse(""));
            HttpResponse<String> bad = notifyProvider(member, id + ":GRANT", "bad-signature");
            assertEquals(403, bad.statusCode());
            assertTrue(get(member, PAGE, false).statusCode() >= 400);
            HttpResponse<String> grant = notifyProvider(member, id + ":GRANT", "valid-test-signature");
            assertEquals(grant.body(), 204, grant.statusCode());
            assertEquals(200, get(member, PAGE, false).statusCode());
            assertEquals(204, notifyProvider(member, id + ":REVOKE", "valid-test-signature").statusCode());
            assertEquals("Duplicate event must not undo the grant", 200, get(member, PAGE, false).statusCode());
            assertProtected(member, id);
        } finally {
            post(admin, ADMIN, Map.of("action", "delete", "member", id), true);
            uninstallFakeProvider(admin);
        }
    }

    private static HttpResponse<String> notifyProvider(HttpClient client, String body, String signature) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + "/content/sling-matrix/login.notify.fake.html"))
                .header("X-Fake-Signature", signature).header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void installFakeProvider(HttpClient admin) throws Exception {
        Manifest manifest = new Manifest();
        Attributes attrs = manifest.getMainAttributes();
        attrs.putValue("Manifest-Version", "1.0");
        attrs.putValue("Bundle-ManifestVersion", "2");
        attrs.putValue("Bundle-SymbolicName", "org.motorbrot.slingmatrix.test.payment");
        attrs.putValue("Bundle-Version", "1.0.0");
        attrs.putValue("Bundle-Activator", FakePaymentActivator.class.getName());
        attrs.putValue("Import-Package", "org.osgi.framework,org.motorbrot.slingmatrix.members,org.motorbrot.slingmatrix.members.payment");
        ByteArrayOutputStream jar = new ByteArrayOutputStream();
        try (JarOutputStream out = new JarOutputStream(jar, manifest)) {
            for (Class<?> type : List.of(FakePaymentActivator.class, FakePaymentActivator.Provider.class)) {
                String name = type.getName().replace('.', '/') + ".class";
                out.putNextEntry(new JarEntry(name));
                try (InputStream input = type.getClassLoader().getResourceAsStream(name)) { input.transferTo(out); }
                out.closeEntry();
            }
        }
        String boundary = "----slingslop-test-boundary";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"action\"\r\n\r\ninstall\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"bundlestart\"\r\n\r\nstart\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"bundlefile\"; filename=\"fake.jar\"\r\n"
                + "Content-Type: application/java-archive\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(jar.toByteArray());
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + "/system/console/bundles"))
                .header("Authorization", AUTH).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        assertEquals(302, admin.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        // DS binds dynamic services asynchronously after the bundle starts.
        for (int i = 0; i < 50; i++) {
            if (notifyProvider(admin, "unused:GRANT", "invalid").statusCode() == 403) return;
            Thread.sleep(100);
        }
        fail("Fake payment provider did not register");
    }
    private static void uninstallFakeProvider(HttpClient admin) throws Exception {
        HttpResponse<String> response = get(admin, "/system/console/bundles.json", true);
        Map<String, Object> json = new JSONParser(response.body()).getParsed();
        @SuppressWarnings("unchecked") List<Map<String, Object>> bundles = (List<Map<String, Object>>) json.get("data");
        for (Map<String, Object> bundle : new ArrayList<>(bundles)) {
            if ("org.motorbrot.slingmatrix.test.payment".equals(bundle.get("symbolicName"))) {
                post(admin, "/system/console/bundles/" + bundle.get("id"), Map.of("action", "uninstall"), true);
            }
        }
    }

    private static void assertProtected(HttpClient member, String id) throws Exception {
        for (String path : new String[] { "/var/sling-matrix/members/records/" + id,
                "/var/sling-matrix/members/events" }) {
            assertTrue(get(member, path + ".json", false).statusCode() >= 400);
            assertTrue(post(member, path, Map.of("validUntil", "2099-01-01T00:00:00Z"), false).statusCode() >= 400);
        }
    }
    private static HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    private static HttpResponse<String> get(HttpClient client, String path, boolean admin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(BASE + path)).header("User-Agent", "Mozilla/5.0").GET();
        if (admin) request.header("Authorization", AUTH);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
    private static HttpResponse<String> post(HttpClient client, String path, Map<String, String> fields, boolean admin) throws Exception {
        String body = fields.entrySet().stream().map(e -> encode(e.getKey()) + "=" + encode(e.getValue())).collect(Collectors.joining("&"));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(BASE + path)).header("User-Agent", "Mozilla/5.0")
                .header("Origin", BASE).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (admin) request.header("Authorization", AUTH);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
    private static String encode(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
