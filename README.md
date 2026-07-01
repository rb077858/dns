# DNS Switcher

A personal ad-blocking DNS setup built on top of several [NextDNS](https://nextdns.io)
profiles (each on its own NextDNS account, each capped at 300,000 free
queries/month). Two pieces:

- **`android-app/`** — an Android app you sign into with Google. It runs a
  lightweight, DNS-only local VPN that forwards the device's DNS queries to
  whichever NextDNS profile is currently marked "active," and periodically
  checks Firestore in case that needs to change (e.g. a profile is close to
  running out of its monthly quota).
- **`docs/`** — a static admin website (deployed via GitHub Pages) where you
  sign in with your own Google account to manage: which Google accounts are
  allowed to use the Android app, the list of NextDNS profiles, how many
  queries each has used, and which one is currently active.
- **`firebase/`** — Firestore security rules and rule tests shared by both.

No custom backend server: the Android app and the admin site both talk
directly to Firestore, protected entirely by `firebase/firestore.rules`.

## Architecture at a glance

- **Auth**: Firebase Authentication, Google provider, on both the Android
  app (via the modern Credential Manager API) and the admin site (via
  `signInWithPopup`). The admin site hard-codes a single allowed admin email
  (`rb077858@gmail.com`) in both the UI and the Firestore rules.
- **Data model** (Firestore):
  - `allowedUsers/{email}` — Google accounts permitted to use the Android app.
  - `dnsServers/{id}` — one doc per NextDNS profile: `name`, `profileId`,
    `hostname`, `queriesUsed`, `queryCap` (300000), `isActive`, `enabled`,
    `priority`.
  - `dnsServers/{id}/private/secrets` — optional NextDNS API key per
    account, isolated in a subcollection the rules never expose to regular
    users. Nothing reads it yet; it's there so a future Cloud Function can
    auto-poll usage without a schema change.
- **Active-server selection** (`ActiveServerSelector.kt`, mirrored by the
  admin UI's single-active-at-a-time convention): prefer the server the
  admin explicitly marked `isActive`; if it's over its `queryCap` and the
  admin hasn't updated the flag yet, fall back to the lowest-`priority`
  enabled server that still has headroom.
- **DNS switching mechanism**: the Android app runs a `VpnService` that
  routes *only* its own fake DNS server address into the tunnel (not all
  device traffic), reads raw DNS queries off the TUN file descriptor,
  forwards them via DNS-over-HTTPS to the active NextDNS profile, and
  writes the response back. Switching servers just swaps a hostname string
  read by the forwarding loop — the tunnel itself is never torn down, so
  there's no VPN reconnect blip.

## Manual setup (do this before building)

These steps can't be automated from here — they require your own Google/
Firebase/GitHub/NextDNS accounts.

1. **Create a Firebase project** at https://console.firebase.google.com.
2. **Authentication → Sign-in method → enable Google.**
3. **Firestore Database → create database** (Native mode, any region, start
   in production mode — the rules in `firebase/firestore.rules` are what
   actually govern access).
4. **Add a Web app** to the Firebase project (Project settings → Your apps).
   Copy the resulting config object into `docs/js/firebase-config.js`
   (replace the `REPLACE_ME` placeholders). This file is safe to commit —
   it's not a secret, it ships to every browser.
5. **Add an Android app** to the Firebase project with package name
   `com.rb077858.dnsapp`. Download the generated `google-services.json` and
   place it at `android-app/app/google-services.json` (see
   `android-app/app/google-services.json.example` for the shape — the real
   file is gitignored since it's per-project).
6. **Register a SHA-1 fingerprint** for Google Sign-In to work on Android.
   For a debug build:
   ```
   keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```
   Add the SHA-1 (and SHA-256) shown to the Android app's settings in the
   Firebase console. Repeat later with your release keystore before ever
   distributing a signed build.
7. **Install the Firebase CLI** and deploy the rules:
   ```
   npm install -g firebase-tools
   firebase login
   cd firebase
   firebase use --add        # pick the project you created
   firebase deploy --only firestore:rules
   ```
8. **Seed initial data** via the Firebase console's Firestore data viewer
   (or just use the admin site once it's deployed):
   - An `allowedUsers/{your-email}` doc with `enabled: true` if you also
     want to use the Android app yourself.
   - At least one `dnsServers` doc with a real NextDNS profile ID.
9. **NextDNS profile IDs**: log into each NextDNS account separately, open
   Setup, and copy the profile ID from the DoH/DoT hostname shown there
   (e.g. `https://my.nextdns.io/<profileId>/setup`). Enter it into the
   admin site's "add server" form.
10. **Create a GitHub repo and push this project**, then enable Pages:
    repo Settings → Pages → Source = "Deploy from a branch" → branch
    `main`, folder `/docs`. GitHub Pages on a free personal account
    requires the repo to be public — nothing in `docs/` is secret (real
    protection is `firestore.rules`), so this is fine.
11. **Add the Pages URL to Firebase's authorized domains**: Firebase
    console → Authentication → Settings → Authorized domains → add
    `<your-username>.github.io`. Google Sign-In on the deployed admin site
    will fail with an unauthorized-domain error until you do this.

## Building the Android app

Open the `android-app/` folder directly in Android Studio (not the repo
root). It should sync automatically; if it reports a missing Gradle
wrapper, let Android Studio regenerate it (or run `gradle wrapper` once if
you have Gradle installed locally). Building will fail until you've
completed setup steps 5–6 above (`google-services.json` must be the real
file — a placeholder can't produce a working OAuth client ID).

Run the app on a device or emulator with Google Play services (required
for Credential Manager's Google Sign-In).

## Testing

**Automated, no device/account needed:**

```
cd android-app
./gradlew test          # ActiveServerSelector + DNS packet codec unit tests
./gradlew lint
```

```
cd firebase
npm install
npm test                # Firestore rules tests against the local emulator
```

**Requires manual verification on real infrastructure** (can't be
automated): the actual Google Sign-In consent flow on both apps, the VPN
actually redirecting device DNS to the intended NextDNS profile (check
each NextDNS account's own query log to confirm), that switching servers
doesn't produce a visible VPN reconnect, and that the deployed GitHub
Pages site is reachable and Google Sign-In succeeds there.

## Known limitations / possible follow-ups

- **Manual usage tracking**: the admin currently updates each server's
  `queriesUsed` by hand in the admin site. The schema already has a spot
  for a NextDNS API key per server (`dnsServers/{id}/private/secrets`) so a
  Cloud Function could poll NextDNS's usage API automatically later — this
  needs Firebase's paid Blaze plan (Cloud Functions with outbound network
  calls aren't available on the free Spark plan), which is why it's
  deferred.
- **WorkManager's 15-minute floor**: Android doesn't allow periodic
  background work more often than every 15 minutes. The VPN service runs
  its own faster in-process check (every ~3 minutes) while it's alive;
  WorkManager is just the backstop for when the process isn't running.
- **System DNS only**: the VPN redirects the device's system DNS resolver.
  Apps or browsers that use their own hardcoded DNS-over-HTTPS (e.g. some
  browsers' built-in "Secure DNS") can bypass it — this is a limitation of
  any non-root DNS-only VPN approach, not something fixable at this layer.
- **Foreground service type**: the VPN service is declared with
  `foregroundServiceType="specialUse"` since Android has no dedicated "VPN"
  foreground service type. Re-verify this against current Play Store
  policy before any public release.
