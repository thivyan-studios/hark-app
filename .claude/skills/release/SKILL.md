---
name: release
description: Publish a HARK release on GitHub. Drafts the release notes from the commits since the last release, builds and checks a signed APK, and publishes it once the user approves. Run only when the user types /release.
disable-model-invocation: true
---

# Release HARK

Publishes the version in `app/version.properties` as a GitHub release on
`thivyan-studios/hark-app`, with a signed APK attached. **Never publish without the user's
explicit OK in step 5**: a release is public as soon as it is created.

Work from the repository root. Stop and tell the user at the first check that fails; don't work
around it.

## 1. Check everything is ready

- On `main`, nothing uncommitted (`git status --short` is empty), and pushed: `git fetch origin`,
  then `git rev-parse HEAD` must equal `git rev-parse origin/main`. If it isn't pushed, ask the
  user to push (don't push yourself).
- Version: read `APP_VERSION_NAME` and `APP_VERSION_CODE` from `app/version.properties`. The tag
  is `v<APP_VERSION_NAME>` and the title is `HARK <APP_VERSION_NAME>`.
- The tag must be new: `git tag -l v<version>` is empty and `gh release view v<version>` fails.
  If it already exists, the version hasn't been bumped since the last release: say so and stop.
- Signing: `keystore.properties` must exist in the repository root with all four values
  (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) filled in. Check this **without
  printing the file or any password**, e.g.
  `grep -cE '^(storeFile|storePassword|keyAlias|keyPassword)=.+' keystore.properties` must be 4.
  If not, ask the user to fill it in (see `keystore.properties.example`).

## 2. Draft the release notes

- The previous release: `gh release view --json tagName,name,body` (the latest one).
- What changed: `git log <previous tag>..HEAD --format=%s`.
- Write the notes in the previous release's layout, keeping its footer word for word:

  ```
  ### <one-line headline: the two or three biggest changes>
  ---

  **What's New in v<version>**

  - <6 to 10 bullets>

  ---

  <the previous release's footer, unchanged: the APK line, "Built with care by…" and the support link>
  ```

- Bullets are for people who use the app: plain words, what they'll notice. Merge related
  commits into one bullet, put the biggest changes first, and end with fixes. Leave out what
  users can't see: CI, docs, code tidying, build tooling, debug-only features, and changes that
  were added and then undone within this release.
- Don't state numbers you haven't measured (e.g. old download sizes). If something in the
  previous notes is no longer true (a feature changed back), describe the current behaviour
  plainly.
- Save the notes to `build/release/notes.md` (`build/` is gitignored).

## 3. Build the signed APK

- `./gradlew assembleRelease --console=plain` (run it in the background; it takes ~5 minutes).
- The output must be `app/build/outputs/apk/release/app-release.apk`. If only
  `app-release-unsigned.apk` exists, signing isn't set up: stop.
- Copy it to `build/release/HARK_<version>.apk` (the name earlier releases use).
- Only if the user asks for an App Bundle (for Google Play): also run `./gradlew bundleRelease`
  and keep `app/build/outputs/bundle/release/app-release.aab`. Don't attach it to the GitHub
  release unless asked: an .aab can't be installed from a release page.

## 4. Check the APK

The SDK path is `sdk.dir` in `local.properties`; use the newest folder in `<sdk>/build-tools/`.

- **Signed, with the same key as before.** Download the previous release's APK:
  `gh release download <previous tag> --pattern "*.apk" --dir build/release/previous --clobber`.
  Run `apksigner.bat verify --print-certs` on both APKs and compare the certificate SHA-256
  digests. They must match: a different key means everyone's installed HARK refuses the update.
  If they differ, stop.
- **Right version inside.** `aapt2.exe dump badging build/release/HARK_<version>.apk` must show
  `versionName='<version>'` and `versionCode='<APP_VERSION_CODE>'`, and `package: name='com.thivyanstudios.hark'`.
- Note the APK's size in MB.

## 5. Ask the user before publishing

Show, in one message:

- The tag, the title, and that it will be marked Latest and point at `main` (`<short commit hash>`).
- The full notes, in a ```markdown block.
- The APK's name and size, that it is signed with the same certificate as `<previous tag>`, and
  the version checks.

Then ask plainly whether to publish it. If the user asks for changes, update
`build/release/notes.md` and show it again. Publish only on a clear yes.

## 6. Publish

```
gh release create v<version> build/release/HARK_<version>.apk --repo thivyan-studios/hark-app --target main --title "HARK <version>" --notes-file build/release/notes.md --latest
```

Then report the release's URL (from the command's output) and confirm that the APK is attached:
`gh release view v<version> --json assets --jq ".assets[].name"`.

## Never

- Print, read aloud, copy or commit `keystore.properties` or anything in the keystore's folder.
  Gradle reads the passwords; you never need them.
- Push commits, force-push, or move or delete existing tags or releases.
- Publish a draft or pre-release unless the user asks for one.
