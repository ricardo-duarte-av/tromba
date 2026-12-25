# Tromba

Material 3 Expressive fediverse client. Kotlin, Compose, minSdk 33. Application ID `pt.aguiarvieira.tromba`.

## Commands

- Check everything: `./gradlew ktlintCheck lint test assembleDebug assembleRelease --continue`
- Fix formatting: `./gradlew ktlintFormat`
- Installable release build: `./gradlew assembleRelease -Ptromba.debugSignRelease`
- Try the requests on a real server: `scripts/gotosocial.sh DIRECTORY`, then `TROMBA_TEST_SERVER=http://localhost:8080
  ./gradlew :backend:mastodon:test --tests '*LiveServerTest' --rerun`
- Compose stability reports: `./gradlew assembleRelease -Ptromba.composeReports`

The app is tested from Play, so changes reach the tester only in a release. With every change people notice, add a line to
"Unreleased" in `CHANGELOG.md` and `CHANGELOG.pt.md`, written for them. Every string also goes into `values-pt`. `scripts/release.sh 0.2.0` releases what has gathered, and the changelog
becomes the text of the release.

Tags `v*` also go to Play's internal track, never further: see `docs/play/console.md`. When what the app stores or sends
changes, update `docs/privacy.md` too.

CI builds every push to `main` and publishes the APKs as a `build-N` pre-release.

## Structure

- `build-logic/`: convention plugins (`tromba.*`). SDK levels and lint policy live in `AndroidConventions.kt`.
- `app`: entry point, navigation (`Navigator` holds one back stack per tab), debug-only component gallery.
- `core/model`: pure Kotlin domain types. `core/designsystem`: theme and icons.
- `core/data`: accounts, tokens and timelines (Room). `core/ui`: post rendering. `core/feed`: scrolling timelines.
- `backend/api`: what the app needs from a server. `backend/mastodon`: the only implementation so far.
- `feature/*`: screens, one module each. They depend on `core` and never on each other; `app` connects them.
- Planned: `backend/misskey`, `benchmark`.
  Create a module when something first needs it.

## Design

- Use stock Material 3 components first, expressive variants where they exist.
- Colours, shapes, type and motion come from `MaterialTheme`. Never hard-code them.
- Compose and Material are alphas. Upgrade them in a separate commit and check the gallery afterwards.
- `BrandColorSchemes.kt` is generated. Do not edit it by hand.
- Done includes: TalkBack labels, 48 dp targets, 200% font scale, large-window layout, predictive back.

## Architecture

- One ViewModel per screen exposing an immutable `StateFlow`. Events flow up.
- UI asks for server capabilities and never checks server names.
- A handle's domain and the server's host can differ (`me@example.social` on `mastodon.example.social`). Take an
  entered domain through `ServerDiscovery`, build local handles from `Credentials.handleDomain`, and never assume they
  match. Some domains delegate only through WebFinger redirects.
- Several accounts can be signed in. `AccountRepository.session` is the one on screen, and screens start afresh when it
  changes. Only new posts can go out as another account: the composer hands the draft over and uploads media anew.
- Post IDs are opaque strings scoped to an account. Page with `Link` headers, not ID arithmetic.
- Home timeline: Room is the source of truth, with a custom cursor loader rather than Paging 3.
- What the reader does goes through `Interactions`: it shows at once and is undone if the server refuses. Screens with
  their own copies of posts follow `PostCache.changes`.
- Pushes come through a UnifiedPush app, or through Play Services by the library that `feature/notifications` embeds. Each
  account registers with its server's own VAPID key, so there is no Firebase project or relay, and none may be needed.
- A push only wakes the app: `NotificationRepository.check` then asks the server, the same as regular checks do. Use
  `BackgroundChecks` for work outside the app, so that tests can replace it.
- The composer writes to a `Draft`, saved whenever the screen stops and deleted once the server has the post.
- After a database change, commit the new schema file from CI's `database-schemas` artifact and extend `MigrationTest`.
- Tokens are encrypted with an Android Keystore key and never backed up.

## Performance

Budget is 8.3 ms per frame (120 Hz).

- Parse HTML, emoji and blurhash off the main thread, once.
- Give every lazy list stable keys and a `contentType`, and reserve media size before it loads.
- Measure on a physical device with a release build. Debug builds and emulators are not evidence.
