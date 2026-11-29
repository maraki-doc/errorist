# Coach Signal — MVP

Real-time coach → athlete signalling for deaf / hard-of-hearing athletes, via Firebase Realtime Database (`commands/latest`).

```
coach-web/index.html        Coach mobile web app (single file, Firebase via CDN)
wear-app/                   Wear OS app (Kotlin + Compose for Wear OS), Galaxy Watch 4
```

## 1. Firebase
1. Create a project at console.firebase.google.com → **Build → Realtime Database → Create database** (pick `europe-west1`).
2. For the MVP/demo, set the rules (Realtime Database → Rules):
   ```json
   { "rules": { "commands": { ".read": true, ".write": true } } }
   ```
   ⚠️ Open rules are fine for a demo only. For real use, add Firebase Auth and restrict `.write` to the coach.
3. **Web app:** Project settings → Add app → Web → copy the config into `firebaseConfig` in `index.html` (check that `databaseURL` is correct).
4. **Android app:** Add app → Android, package `com.coachsignal.wear` → download `google-services.json` → put it in `wear-app/app/`.

## 2. Coach app
- Speech recognition needs **HTTPS** (or `localhost`) and **Chrome on Android**. Easiest: `firebase deploy` with Firebase Hosting, or GitHub Pages / Netlify drop.
- Saying «φάουλ / πέναλτι / αλλαγή / προσοχή / τέλος» sends that command (accents optional). Anything else is sent as `CUSTOM` (up to 25 characters).

## 3. Watch app
1. Android Studio → **Open** the `wear-app/` folder (it generates the Gradle wrapper on sync).
2. On the watch: Settings → About watch → Software → tap *Software version* 5× → Developer options → **ADB debugging + Wireless debugging**.
3. Android Studio → *Pair devices using Wi-Fi*, then Run ▶.
4. The watch needs internet (Wi-Fi or LTE, or through the paired phone).

## Notes
- `timestamp` is `Date.now()` (ms), so two fast taps in the same second still count as separate commands. The watch only checks whether the value has changed.
- On first launch the watch reads the current `commands/latest` as a baseline and doesn't alert. It alerts only when the timestamp changes.
- Vibrations use amplitude 255 (falls back to on/off on hardware without amplitude control).
