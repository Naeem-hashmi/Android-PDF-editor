# Pagewell Community Library

The Android debug build talks to pagewell-test (refkyejnsecuyjvmrhhr) and the release build talks to pagewell-production (jhwsacoscixyydljyzno). Both projects are in us-east-1. Only publishable keys belong in Android. Keep service-role keys, Google client secrets and signing keys out of Git.

## Google sign-in

In the two Supabase dashboards enable Google with separate web OAuth clients. Register each Supabase callback with its Google client and allow only the corresponding application redirect in that project's URL configuration.

| Build | Google authorized redirect URI | Supabase application redirect |
| --- | --- | --- |
| Debug | https://refkyejnsecuyjvmrhhr.supabase.co/auth/v1/callback | pagewell-test://auth/callback |
| Release | https://jhwsacoscixyydljyzno.supabase.co/auth/v1/callback | pagewell://auth/callback |

The browser flow uses PKCE. The Android client stores the access token, rotating refresh token and expiry under Android Keystore encryption in a project-specific backup-excluded file. It restores the session on startup, checks admin access on the server and serializes refreshes before expiry or after an unauthorized response. A revoked refresh token requires a new sign-in. Network errors keep the saved login. A trusted project administrator can assign the boolean library_admin flag in the verified moderator's protected app_metadata. Never grant this role from editable user_metadata. No administrator is provisioned by migrations. A project owner may provision a lowercase address directly in the private library.admin_accounts table for that project. The address must match a confirmed Google identity, the account email and an OAuth session. Removing that row revokes that grant. Manage the separate app_metadata grant independently.

The sixth Admin tab opens Dashboard. Books lists submissions by state with comparison, approval, rejection and suspension actions. Users lists contributors and supports suspending and restoring contributions. Public reading and account deletion remain available. Reports supports resolution and reopening. Reviews shows scores and optional moderator feedback. Hiding a rating excludes it from the public average. Changes require server authorization. Run tests/dashboard.sql on the test project for the moderator and account checks.

## Database and tests

Apply migrations in timestamp order to a fresh test project first. The library schema is private. Tables have RLS with no direct client access. The security-definer RPCs in public use explicit search paths. Only catalog, revision lookup and page reading are available to guests. Review the Supabase advisor warnings about these grants whenever adding a function.

Run tests/library.sql in the test SQL editor. It creates transaction-scoped fixtures and rolls back. Run tests/load.py with PAGEWELL_TEST_PUBLISHABLE_KEY set to the test project's publishable key. Its endpoint is fixed to the test project. It exercises concurrent public catalog requests only.

A book submission is a single transaction of up to 5,000 text pages and 8 MB of JSON. Publication checks task completion on the device. The server validates the submitted content, identity, quota and duplication. The database stores immutable text and SHA-256 digests in PostgreSQL. No PDF or notes are uploaded. There is no Storage object upload workflow. New editions are separate submissions. A same-title, same-author submission requires review and is offered to readers of the same publisher's earlier edition. Removing a listing hides it. Account deletion removes the user's data from the service. Downloaded copies remain on readers' devices.

Before a release, validate Google login and account deletion on a test device, assign and verify moderators, test the review queue with rights-cleared Urdu and English samples, and check the Android device matrix and accessibility results. Avoid treating the catalog smoke test as an upload benchmark.
