# Tromba

A Material 3 Expressive client for Mastodon and compatible fediverse servers. Android 13 and up.

**Status:** app shell only. It shows sample posts; there is no login or network access yet.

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

Every push builds a debug and a release APK, available as artifacts on the workflow run. The release APK is unsigned
until these repository secrets exist:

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

Icons are [Material Symbols](https://github.com/google/material-design-icons), Apache License 2.0.
