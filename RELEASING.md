# Releasing

Releases are built by the manually dispatched [Release Build](.github/workflows/release.yml) workflow.

## Current blocker: signed releases need an Actions secret

As of 2026-12-19 the repository has no Actions secrets, so a real signed release is intentionally
blocked. The workflow has no access to the owner's local credentials, and the repository does not
contain the keystore passwords in plaintext. Without `LOCAL_PROPERTIES`, Gradle produces unsigned
APKs and the `Verify release APK signatures before publishing` step stops the build; this is the
desired fail-closed behaviour rather than a workflow bug.

To unblock, the repository owner completes these steps:

1. Obtain the three existing signing values: `KEYSTORE_PASS` (keystore password), `ALIAS_NAME`
   and `ALIAS_PASS` (key password). The alias can be listed with
   `keytool -list -keystore release.keystore` (keytool asks for the store password).
2. Open **GitHub → Settings → Secrets and variables → Actions → New repository secret**.
   Use the name `LOCAL_PROPERTIES`.
3. Set its value to the Base64 encoding of a UTF-8 properties file. For example, in PowerShell
   (fill in the values locally; do not save or share the result):

   ```powershell
   $props = @"
   KEYSTORE_PASS=...
   ALIAS_NAME=...
   ALIAS_PASS=...
   "@
   [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($props)) | Set-Clipboard
   ```

   Paste the clipboard value into the secret field in the browser and clear the clipboard
   afterwards. Never put it in a file tracked by Git, an issue, a pull request, or a chat message.
4. Tell the maintenance agent the target version/tag. The next Release Build run can then sign,
   verify, and publish.

If the original keystore password has been lost, do not guess it. This fork has no previous public
releases, so rotating to a newly generated release keystore is an option; confirm that choice
before replacing `release.keystore`. Prefer keeping the new keystore itself in a secret as well.

## Prerequisites

Add a repository Actions secret named `LOCAL_PROPERTIES`. It must be the Base64 encoding of a Java
properties file containing the release keystore credentials:

```properties
KEYSTORE_PASS=...
ALIAS_NAME=...
ALIAS_PASS=...
```

The values must match the signing key checked in at `release.keystore`. Do not commit the plaintext
properties file or paste the credentials into issues, pull requests, or commit messages.

The build only signs a release when this secret is configured. Without it, the Release Build's
`Verify release APK signatures before publishing` step fails and the publish job never runs.

## Running a release build

Open **Actions → Release Build → Run workflow** and provide:

- `tag`: the release tag, for example `v1.4.2`.
- `publish`: leave empty to publish the GitHub Release; enter `y` to skip publishing.
- `play`: leave empty to also build the Play AAB; enter `y` to skip it.

Safety checks:

1. The build job verifies every APK with Android SDK `apksigner` before any publishing can happen.
2. The publish job refuses to run unless `LOCAL_PROPERTIES` exists.
3. The publish job has `contents: write`; all other jobs only have `contents: read`.

Useful dry runs (no GitHub Release is created):

- OSS release APK only: `publish=y`, `play=y`.
- OSS APK and Play bundle: `publish=y`, leave `play` empty.

## Outputs

- `APKs` artifact: the four ABI-specific OSS release APKs.
- `AAB` artifact: Play bundle, when the Play job runs.
- `libcore-aar` artifact: the native Go binding consumed by the Gradle jobs.

Before publishing, confirm that the version in `nb4a.properties` matches the intended release and
that the workflow commit is the one you want to release.
