# Tromba

A Material 3 Expressive client for Mastodon and compatible fediverse servers. Android 13 and up.

**Status:** you can sign in with several accounts, read timelines, threads, profiles and media, write and edit posts,
replies and quotes, keep drafts, and favourite, boost, bookmark, vote, follow, mute, block, report and filter.
See what happened in the Notifications tab, or as Android notifications through
[UnifiedPush](https://unifiedpush.org), Google or regular checks. Search, browse trends and hashtags, and keep lists.

## Servers

| Server | Status |
|---|---|
| Mastodon | Supported, tested against 5.0 |
| Other servers with the Mastodon API | Untested; sign-in may work |
| Misskey | Not supported yet |

Enter either your server or your full handle. Handles on a domain that delegates to another host work too, such as
`@you@example.social` on `mastodon.example.social`.

## Build

Needs JDK 21 and the Android SDK (platform 37.2).

```sh
./gradlew assembleDebug
./gradlew assembleRelease -Ptromba.debugSignRelease   # optimised, signed with your local debug key
./gradlew ktlintCheck lint test                       # what CI checks
```

Debug builds install next to release builds and add a second launcher icon, *Tromba gallery*, showing the
Material components in use.

## CI and signing

Every push builds a debug and a release APK, available as artifacts on the workflow run. Once the checks pass:

- a push to `main` publishes them as a `build-N` pre-release (the newest 10 are kept)
- a `v*` tag, such as `v0.1.0`, publishes them as a full release; tag commits on `main` only

The release APK is signed using these repository secrets, and stays unsigned without them:

| Secret | Content |
|---|---|
| `TROMBA_KEYSTORE_BASE64` | upload keystore, base64-encoded |
| `TROMBA_KEYSTORE_PASSWORD` | keystore password |
| `TROMBA_KEY_ALIAS` | key alias |
| `TROMBA_KEY_PASSWORD` | key password |

## Roadmap

1. **Read:** login, timelines, threads, media, profiles
2. **Interact:** posting, favourites, boosts, polls, reporting and blocking
3. **Notifications and discovery:** UnifiedPush, search, trends, lists
4. **Google Play release**
5. **Misskey:** native API support

## Licence

[GPL-3.0](LICENSE). Icons are [Material Symbols](https://github.com/google/material-design-icons), Apache License 2.0.
