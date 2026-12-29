# Releasing

Releases are built by the manually dispatched [Release Build](.github/workflows/release.yml) workflow.

## Signing material

The previous `release.keystore` was retired on 2026-12-19 and removed from the current tree. It is
still present in older Git commits and must not be used for new releases.

The current release key is a 4096-bit RSA key in PKCS#12 format with this certificate SHA-256
fingerprint:

```text
63:F0:E8:F2:BA:0F:32:92:FA:0E:87:22:1C:9E:BB:AC:79:BD:E1:B1:49:85:99:38:D6:8F:89:A8:05:FF:7A:2A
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

## Running a release build

Open **Actions → Release Build → Run workflow** and provide:

- `tag`: the release tag, for example `v1.7.20`.
- `publish`: leave empty to publish the GitHub Release; enter `y` to skip publishing.
- `play`: leave empty to also build the Play AAB; enter `y` to skip it.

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
`LOCAL_PROPERTIES` in GitHub Actions Secrets. Remove any old keystore from the working tree. Changing
the signing key changes the Android signer identity; announce the rotation to users and never use a
retired key for a new release.

## Standing release rules

These rules govern every release of this fork and override convenience:

1. **Per-version maintainer confirmation.** A formal release is published only after the
   maintainer explicitly confirms that exact version. Internal refactors stay in preview
   until a worthwhile release is confirmed.
2. **Preview device checklist first.** Before formal publication, a preview build passes a
   real-device checklist: overlay-install first launch, repeated cold starts, core protocols
   connect with usable speed and the expected routing mode, selector switching, subscription
   update, Wi-Fi/mobile-data switching both ways, VPN toggle, and a redacted log export.
   Paths not exercised are stated as unverified, never implied as passed.
3. **CI is a gate, read job by job.** Green means each of the four jobs (Native Build,
   LibCore Go Tests, Unit Tests and Lint, Emulator Smoke) individually succeeded on the
   head commit, never inferred from mergeable state. The release quality gate (unit tests
   and lint) must pass before APK packaging.
4. **Independent asset verification.** After publishing, download the release assets and
   verify: four ABI APKs plus `SHA256SUMS.txt` with checksums matching, package name and
   version, signing certificate fingerprint unchanged, 16 KB page alignment, embedded
   revision equals the release merge commit, and the core version string.
5. **Bad versions get a visible warning, not quiet deletion.** Known-bad releases stay
   downloadable with a warning in README and CHANGELOG naming the symptoms and the version
   to use instead, unless the maintainer decides otherwise for that version.
6. **Batch pushes, one approval.** Repository changes are prepared completely and pushed
   in one batch with static self-checks beforehand, so one round needs one approval.
7. **CI is not a debugger.** If CI is red for two rounds without a located cause, stop
   and re-evaluate scope or method instead of pushing guessed fixes.
8. **Production fixes and test validation are separate PRs**, so a low-value or blocked
   test effort never holds a production fix hostage, and vice versa.
9. **Rollback stays one step away.** The previous good release remains downloadable and
   same-signed, and is named in the release report.
