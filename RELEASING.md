# Releasing

Releases are built by the manually dispatched [Release Build](.github/workflows/release.yml) workflow.

## Repository home and secrets

Since 2026-12-25 this fork is maintained by the DeepSeek model and `YvGet/NekoBoxForAndroid` is
its home and release channel; the in-app update checker (`Constants.kt`), README and release
links point there. Upstream `yliubjhcgyk/NekoBoxForAndroid` remains active and its updates are
merged regularly as a reference (ADR 0003), but this fork's versions, builds, signing key and
releases are independent; its version numbers continue above upstream (1.7.17+).

The release signing key was rotated on 2026-12-25 (ADR 0004): v1.7.17 and later are signed
with a new certificate (SHA-256 fingerprint below). The previous certificate (63f0...7a2a,
used by v1.7.10-v1.7.16 and upstream builds) is retired; existing users cannot upgrade in
place across the rotation and must export their profile, uninstall, install a new build and
re-import. Both secrets below must be configured on this repository
(**Settings → Secrets and variables → Actions**). Until both exist, the publish job refuses to
run — that is the intended safety behaviour. Secrets are never copied through chat, issues,
pull requests or the repository.

## Signing material

The previous `release.keystore` was retired on 2026-12-19 and removed from the current tree. It is
still present in older Git commits and must not be used for new releases. The certificate used by
v1.7.10-v1.7.16 (63:F0:E8:F2:...:7A:2A) was retired on 2026-12-25 when the key was rotated; its
private key was not available to this repository, so v1.7.17 starts a new signer identity.

The current release key (v1.7.17+, generated 2026-12-25) is a 4096-bit RSA key in PKCS#12
format, alias release, with this certificate SHA-256
fingerprint:

```text
C6:AF:C7:25:10:D7:02:F6:35:53:2F:51:A6:9D:B8:9D:84:44:75:8C:1A:6A:92:F1:BA:96:82:4C:12:8B:90:57
```

The current private key is not stored in the repository. Signing material is kept in GitHub Actions
Secrets and in a separate offline backup:

- `KEYSTORE_BASE64`: Base64 encoding of the PKCS#12 keystore file.
- `LOCAL_PROPERTIES`: Base64 encoding of a UTF-8 Java properties file containing:

  ```properties
  KEYSTORE_PASS=...
  ALIAS_NAME=release
  ALIAS_PASS=...
  ```

During a release, the workflow restores the keystore from `KEYSTORE_BASE64` into a temporary file
under `$RUNNER_TEMP`, restricts its permissions, and passes its path through `KEYSTORE_PATH`.
`buildSrc` reads `KEYSTORE_PASS`, `ALIAS_NAME`, `ALIAS_PASS`, and `KEYSTORE_PATH` to configure the
release signing config. The publish job refuses to run unless both secrets exist.

Never commit the keystore, plaintext passwords, or their Base64 encodings. Never paste them into an
issue, pull request, or chat message. Keep a secure offline backup outside GitHub; GitHub Actions
secrets cannot be read back after they are saved.

## Standing release rules

These rules govern every release of this fork and override convenience:

1. **Version confirmation before publishing.** A formal release is published only after the
   maintaining agent confirms the exact version and has completed the quality gate. Internal
   refactors stay in preview until a worthwhile release is confirmed.
2. **Device checklist honesty.** Before formal publication, a preview build passes the
   real-device checklist ([docs/regression-checklist.md](docs/regression-checklist.md)):
   overlay-install first launch, repeated cold starts, core protocols connect with usable speed
   and the expected routing mode, selector switching, subscription update, Wi-Fi/mobile-data
   switching both ways, VPN toggle, and a redacted log export. Paths not exercised are stated as
   unverified, never implied as passed.
3. **CI is a gate, read job by job.** Green means each of the four jobs (Native Build,
   LibCore Go Tests, Unit Tests and Lint, Emulator Smoke) individually succeeded on the head
   commit, never inferred from mergeable state. The release quality gate (unit tests and lint)
   must pass before APK packaging.
4. **Independent asset verification.** After publishing, download the release assets and
   verify: four ABI APKs plus `SHA256SUMS.txt` with checksums matching, package name and
   version, signing certificate fingerprint unchanged, 16 KB page alignment, embedded
   revision equals the release commit, and the core version string.
5. **Bad versions get a visible warning, not quiet deletion.** Known-bad releases stay
   downloadable with a warning in README and CHANGELOG naming the symptoms and the version
   to use instead, unless the maintainer decides otherwise for that version.
6. **Batch pushes, one approval.** Repository changes are prepared completely and pushed
   in one batch with static self-checks beforehand.
7. **CI is not a debugger.** If CI is red for two rounds without a located cause, stop
   and re-evaluate scope or method instead of pushing guessed fixes.
8. **Production fixes and test validation are separate changes**, so a low-value or blocked
   test effort never holds a production fix hostage, and vice versa.
9. **Rollback stays one step away.** The previous good release remains downloadable and
   same-signed, and is named in the release report.

## Running a release build

Open **Actions → Release Build → Run workflow** and provide:

- `tag`: the release tag, for example `v1.7.22`.
- `publish`: leave empty to publish the GitHub Release; enter `y` to skip publishing.
- `play`: leave empty to also build the Play AAB; enter `y` to skip it.

Pushing a `nb4a.properties` change to `main` also triggers the workflow; the tag is derived from
the version in `nb4a.properties` and an existing release is never replaced.

Safety checks:

1. The build job verifies every APK with Android SDK `apksigner` before any publishing can happen.
2. The publish job refuses to run unless `LOCAL_PROPERTIES` and `KEYSTORE_BASE64` exist.
3. The publish job has `contents: write`; all other jobs only have `contents: read`.
4. The restored keystore is written only under the ephemeral runner temp directory with mode 600.
5. Workflow actions are pinned to commit SHAs and Dependabot opens weekly upgrade PRs for them.
   Release publishing uses the GitHub-hosted runner's `gh` CLI, not a downloaded helper binary.

Useful dry runs (no GitHub Release is created):

- OSS release APK only: `publish=y`, `play=y`.
- OSS APK and Play bundle: `publish=y`, leave `play` empty.

## Outputs

- `APKs` artifact: the four ABI-specific OSS release APKs.
- `AAB` artifact: Play bundle, when the Play job runs.
- `libcore-aar` artifact: the native Go binding consumed by the Gradle jobs.

Before publishing, confirm that the version in `nb4a.properties` matches the intended release and
that the workflow commit is the one you want to release.

## Rotating the key

Generate a new key outside the repository, back it up securely, and update `KEYSTORE_BASE64` and
`LOCAL_PROPERTIES` in GitHub Actions Secrets, the `EXPECTED_CERT_SHA256` value in
`.github/workflows/release.yml`, and the fingerprint in `README.md`, `docs/README.md`,
`SECURITY.md` and this file. Remove any old keystore from the working tree. Changing the signing
key changes the Android signer identity; announce the rotation to users and never use a retired
key for a new release.

Rotated on 2026-12-25 (v1.7.17): the old key could not be recovered, so the maintenance agent
generated a new 4096-bit RSA PKCS#12 key on the owner's instruction. The keystore and its password
live only in the owner's local signing directory and in GitHub Actions Secrets; users of
v1.7.16 and earlier must uninstall and reinstall (see README).
