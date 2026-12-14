# Sling Matrix members-only area

Oak enforces read access to `/content/sling-matrix/home/members` using the
`sling-matrix-members` group. Members are readers, not editors. Membership is
managed manually by an administrator or a member of `sling-matrix-member-admins`;
the hourly job removes expired memberships. User accounts live under
`/home/users/sling-matrix`. Expiry, audit notes and payment-event IDs are stored
separately under `/var/sling-matrix/members`, which members cannot read or write:
Oak grants users control over their own user nodes.
The expiry job and notifications use the membership-changing service user;
checkout uses a separate read-only service user to retrieve the current member's
private provider reference without granting the member access to the records.

Known limitation: the shared Digital Media Library responsive-image component
uses its own authenticated-user check. On a members page containing an image,
it can show rendition/crop authoring controls to a member. Oak still refuses
unauthorized writes; avoid that component on members pages until its shared
authoring check is made permission-aware.

The protected path must agree in three places: the launcher feature's repoinit
ACL, its `MembersAuthenticationHandler` configuration, and the tenant's
`memberPaths` in the CONGA environment. The login page and the management tool
are outside the homepage navigation. The public webcache blocks the management
tool; use localhost or a gated editor host. See [webcache.md](../devops/webcache.md)
for cookie isolation and rate limiting.
If the Sling form-authentication cookie name is changed from `sling.formauth`,
set the same name in the authentication handler's `form.cookie` configuration.

## Club laptop

Build with `mvn clean install -DskipITs`, start `launcher/launch.sh`, and install
sample content using `launcher/install-sample-content-local.sh`. Visit
`http://localhost:8080/content/sling-matrix/admin/members.html` as `admin` to
create accounts, print the one-time passwords, extend or revoke access, reset
passwords, and delete accounts. Add trusted treasurers to the
`sling-matrix-member-admins` group. There are no sample member accounts. Members
log in at `/content/sling-matrix/login.html` and can change their own password.
When creating an account, either enter a password of at least 12 characters or
leave the password field empty to generate one. The resulting login slip shows it
once; deliver it securely to the member. Password resets generate a new password.
Plain HTTP exposes passwords to the local network; use TLS for untrusted networks.

## Payment providers

Implement the OSGi `PaymentProvider` service in
`org.motorbrot.slingmatrix.members.payment`. Verify the signature over the raw
request body before returning neutral `MembershipChange` values. Send provider
notifications to `/content/sling-matrix/login.notify.<provider-id>.html`;
`MembershipService` applies changes and records event IDs atomically. No provider
or credentials are included by default. Configure any additional public POST path
explicitly at the cache and keep it outside the login rate limit. Stripe is a
future implementation requiring an account, secrets and test-mode verification.
