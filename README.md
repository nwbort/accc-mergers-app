# mergers.fyi for Android

An Android app for [mergers.fyi](https://mergers.fyi), the tracker for the
ACCC's merger register. It reads the same static JSON the site serves, so it
needs no server of its own.

**Want to try it?** It's in a closed test on Google Play:
[ask to join](https://mergers.fyi/feedback?message=I%27d%20like%20to%20test%20the%20mergers.fyi%20Android%20app.%20Let%20me%20know%20how%20I%20can%20sign%20up!&email=required)
(see [Installing](#installing)).

- **Dashboard**: matters under assessment, phase 1 durations, recent
  determinations and filings, the fortnight's deadlines and outcome counts.
- **Mergers**: the whole register, searchable by name, party or industry,
  filtered by phase, status or what you follow, sorted as on the site.
- **Merger pages**: the outcome header, key dates, what's coming up, the
  description, parties, industries, commentary, Tribunal and Federal Court
  reviews, the full timeline with documents and determination reasons, and
  similar mergers.
- **Following**: follow a merger (as the site's Track button does) and the
  app is told within minutes of mergers.fyi publishing a change to it
  ([push](#push-notifications)), notifying new documents, determinations and
  moved deadlines. Following a declined waiver also follows
  the notification it's re-filed as. Optionally follow every phase 2 matter, or
  be told about every new filing.
- **Widgets**: *Coming up* puts the next dates on the home screen, for every
  merger or only the ones you follow, and only the kinds of date you choose
  (determinations, consultations, competition concerns, public benefit,
  hearings); *Search* is a bar that opens the app's search.

Android 12 (API 31) and later, targeting Android 17 (API 37). Kotlin, Jetpack Compose with Material 3,
Navigation 3, WorkManager, DataStore and kotlinx.serialization.

## Installing

### From Google Play (closed test)

The app is in a closed test on Google Play before it's released to everyone.
To join, [ask to be added](https://mergers.fyi/feedback?message=I%27d%20like%20to%20test%20the%20mergers.fyi%20Android%20app.%20Let%20me%20know%20how%20I%20can%20sign%20up!&email=required):
leave the email address you use with Google Play, and you'll be sent the
link to opt in. Once you've opted in, install mergers.fyi from Play as
usual; updates come through Play too.

Feedback from testers is very welcome: in the app, **Settings → Send
feedback** opens an email to android@mergers.fyi with the app version and
phone model filled in.

### Sideloading the dev build

Every push to `main` builds, tests, launches the APK on an emulator and
publishes it as a [release](../../releases). Open the Releases page on the
phone and tap the `.apk`. That's the dev copy: "mergers.fyi dev"
(`fyi.mergers.app.dev`), with a red, upside-down icon, so it installs beside
the Play one (`fyi.mergers.app`). The release also carries the `.aab`, the app
bundle to upload to Google Play, signed with the same key. Other branches stop
at an APK artifact on the workflow run; to get a bundle from one, run the
workflow by hand (Actions → Build APK → Run workflow) with "Also build the app
bundle" ticked.

## Signing

The repo is public, so the sideload key isn't committed. Add two repository
secrets (Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | the PKCS12 keystore, base64-encoded (key alias `mergers`) |
| `SIGNING_PASSWORD` | its store and key password |

Without them CI still builds, signed with a throwaway debug key and with a
warning on the run. An APK signed one way won't install over one signed the
other way, so add the secrets before the first install you mean to keep.

## Push notifications

mergers.fyi messages the app over Firebase Cloud Messaging when something it
follows changes, so it checks then; without push it checks every two hours.
Each phone subscribes to one topic per thing it follows (`merger-MN-01016`,
`industry-G`, `list`, `all`), so the follow list never leaves the phone. The
site's side is `.github/workflows/android-push.yml` in nwbort/accc-mergers,
whose `docs/android-push.md` has the one-off Firebase setup. For this repo:

| Where | What |
|---|---|
| `app/google-services.json`, or the `GOOGLE_SERVICES_JSON` secret | the Firebase project's Android config (not secret: it's inside every APK) |

Each build takes the file's client for its own id: the file lists both
`fyi.mergers.app` (the Play copy) and `fyi.mergers.app.dev` (the dev copy) as
apps in the Firebase project. Debug builds borrow `fyi.mergers.app`'s client.
A new id needs adding as an Android app in Firebase, and the file (or the
secret) replacing with the one Firebase then offers.

Without it the app builds and works as before, checking on its schedule.

## Building locally

JDK 21 and an Android SDK with platform 37:

    ./gradlew testDebugUnitTest assembleRelease

`AppTest` drives every screen under Robolectric against a snapshot of the
site's data (`app/src/test/resources/data/`) and writes PNGs to
`app/build/screenshots/`.
