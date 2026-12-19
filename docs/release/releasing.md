# Release pipeline

Sakuro has one product dependency graph (`foss`, Media3-only) and three release
outputs from it:

- an unsigned APK that F-Droid rebuilds for reproducibility verification;
- an upstream-signed APK shared by GitHub Releases and F-Droid;
- a signed APK and Android App Bundle for Google Play.

The `full` flavor contains libmpv and remains a benchmark/reference build. It is
not a store artifact.

## Version and optimization gates

The canonical version is stored in `gradle.properties` (values below as of
2026-12-20):

```properties
sakuro.versionName=0.4.0
sakuro.versionCode=8
sakuro.enableR8=true
```

Increase `versionCode` for every store release and keep `versionName` equal to
the Git tag without its `v` prefix. R8 and resource shrinking are enabled for
release artifacts, including the unsigned F-Droid APK. Preserve the generated
`mapping.txt` for every optimized release.

## App-signing secrets

Never commit the Sakuro app-signing keystore. The dedicated key has alias
`sakuro-release`; it must not be reused by another application. Configure these
secrets in the protected GitHub Actions environment named `release`:

- `SAKURO_UPLOAD_KEYSTORE_BASE64`
- `SAKURO_UPLOAD_KEYSTORE_PASSWORD`
- `SAKURO_UPLOAD_KEY_ALIAS`
- `SAKURO_UPLOAD_KEY_PASSWORD`

Protect that environment with the `LinDevHard` required reviewer and selected
deployment refs `main` and `v*`. Keep the repository ruleset `Protect Sakuro
release tags` active so only repository administrators can create, move, or
delete release tags. Manual releases are accepted only when the workflow itself
is launched from `main`; the job still checks out the requested immutable tag.

The historical `SAKURO_UPLOAD_*` names are retained for compatibility with the
tagged release scripts, but they contain Sakuro's permanent app-signing key,
not a replaceable Play upload key. Store the local keystore outside the
repository, keep its passwords in a password manager, and maintain an encrypted
offline backup. Loss of this key prevents compatible GitHub/F-Droid updates.

For a local signed build, decode the keystore outside the repository and expose
its path as `SAKURO_UPLOAD_KEYSTORE_FILE` together with the other three values.

## Lanes

```bash
bundle exec fastlane android quality  # tests, detekt, Android Lint, dependency/license gate
bundle exec fastlane android fdroid   # unsigned audited APK
bundle exec fastlane android fdroid_release # clean tag + F-Droid release gates
bundle exec fastlane android play     # signed APK + AAB
bundle exec fastlane android release  # clean exact tag, all gates + checksums
```

Both release lanes require `HEAD` to have the exact tag `v<versionName>` and a
localized `<versionCode>.txt` changelog for every metadata locale. The full
`android release` lane creates `dist/v<versionName>/` with F-Droid and Play
artifacts, the dependency license report, optional R8 mapping, and
`SHA256SUMS`. GitHub Actions regenerates that manifest after adding the stable
`sakuro-<version>-foss-release.*` filenames, and verifies the APK certificate
against Sakuro's expected SHA-256 fingerprint before publication. All external
Actions in the signing job are pinned to immutable commit SHAs.

## Dependency and asset licenses

`tools/ci/verify-release-licenses.sh` resolves the actual FOSS release runtime
graph. Every external component group must match an explicitly reviewed SPDX
entry in `licenses/dependency-policy.tsv`; new dependency groups fail CI until
reviewed. The same gate checks that all vendored shader/font notices are
present. The generated report is stored at
`build/reports/licenses/foss-release.tsv` and included with release artifacts.

This is an engineering gate, not a substitute for legal review.

## Tag release

1. Complete device benchmark/parity and smoke tests for the exact release APK.
2. Update both version fields in `gradle.properties`, move the unreleased
   changes into a `## <versionName>` section in `CHANGELOG.md` and add
   `changelogs/<versionCode>.txt` for each Fastlane locale. Preview the GitHub
   notes with `tools/ci/release-notes.sh 0.4.0 v0.3.0` for this release.
3. Merge the release changes from `develop` into `main` and verify CI on the commit to tag.
4. Create and push the exact `v<versionName>` tag after updating
   `gradle.properties` and the localized changelogs for that release.
5. The tag job builds the unsigned comparison APK plus signed APK/AAB, runs all
   release gates, uploads CI artifacts, and creates or updates the matching
   GitHub Release without moving the tag.
6. To publish an existing immutable tag after introducing the workflow, run the
   `Android` workflow from `main` and set `release_tag` to that tag. For an
   existing release, provide its exact immutable tag; the workflow checks out
   that tag instead of retagging it. Approve the protected `release`
   environment only after confirming the requested tag and commit.
7. If `PLAY_SERVICE_ACCOUNT_JSON` is set, the tag job then uploads the AAB
   to the Google Play production track (see below).
8. Updating `fdroiddata` remains an explicit human-controlled step and is done
   only after F-Droid verifies that the upstream-signed APK is reproducible.

## Google Play upload

The tag job's last step uploads `androidApp-foss-release.aab` to the Play
`production` track with `fastlane run upload_to_play_store`. It also sends the
R8 mapping and the per-locale `changelogs/<versionCode>.txt` as release notes.
It never touches the listing text, images or screenshots. The step is skipped
when the secret below is missing.

- Secret `PLAY_SERVICE_ACCOUNT_JSON` (environment `release`): the JSON key of a
  Google Cloud service account that has been invited in Play Console → Users and
  permissions with release permissions for Sakuro only.
- Variable `PLAY_RELEASE_STATUS` (optional, default `draft`): `draft`,
  `completed`, or `inProgress`. `inProgress` also needs `PLAY_ROLLOUT`, a
  fraction such as `0.1`.

Constraints of the Play Developer API:

- For a new Play package, the API cannot create its first upload ("Package not
  found"); that initial AAB must be uploaded in Play Console. Sakuro has
  already completed that initial setup.
- An app that has not yet been published accepts only `draft` API releases.
  Use `completed` or `inProgress` only when the Play listing is eligible for
  those statuses; the workflow defaults to `draft`.
- Play locks the upload key to the key that signed the first uploaded AAB.
  Sakuro uploads with its `sakuro-release` key. Any app-signing key change
  requires a separate Play Console migration and a check that Play, GitHub and
  F-Droid installs remain update-compatible.
