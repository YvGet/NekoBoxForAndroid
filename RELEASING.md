# Releasing

Releases are built by the manually dispatched [Release Build](.github/workflows/release.yml) workflow.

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
