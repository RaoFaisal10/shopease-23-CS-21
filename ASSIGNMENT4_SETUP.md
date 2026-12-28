# ShopEase v4.0 — native Android version from your exact ZIP

## Identity and base

Built from the uploaded **ShopEase(1).zip**, a native Java Assignment 2 project. The Firebase Android client configuration at app/google-services.json is byte-for-byte identical to the supplied ZIP. Application ID/namespace: pk.edu.nfciet.shopease. Firebase project: shop-ease-228e9. Product seed data, Firebase auth and existing catalog/cart components are preserved. The original ZIP's build caches, IDE state, and machine-specific local.properties are not redistributed. Open the ShopEase directory in Android Studio, not the earlier Flutter project.

The previous native Assignment 3 Phase 07 archive used the same Firebase project and exact client JSON. Its original A2 source fingerprint matched 86/91 baseline files (the other five were the ignore list and four importer files absent in the uploaded ZIP). The native A3 navigation, profile, settings, notification, profile autofill and order-history implementation, and its FastAPI foundation, were restored before adding A4. No migration to another Firebase project or Flutter was made. Local history contains the supplied baseline, A3 restoration, five manual A4 commits and bonus/hardening commits.

## Run on your laptop

1. Extract the package; open ShopEase in Android Studio. Allow Gradle sync. Use JDK 21 (inherited AGP 9.5.1/Gradle 9.6) and Android SDK 36; Android minimum API remains 26. Confirm Android Studio creates local.properties with the correct sdk.dir.
2. Existing Firebase Android app configuration is already present. Do not replace it. Enable existing Email/Password auth and use the already-created products collection.
3. In the **same** Firebase project, compare your current production rules to firebase.rules, review differences, test using a local emulator, and publish only after approval. The new pickupPoints collection is readable by authenticated users and never writable by clients. Existing order reads remain owner-only. Old orders without deliveryType remain supported. Local file changes do not automatically change the cloud rules.
4. Add the three example pickup documents in Firestore using firebase/pickup_points.json. The fields name,address are strings; lat,lng are numbers. Use the document ID as ID, not an extra required field. Alternatively dry-run python scripts/seed_pickup_points.py; an owner with Firebase Admin SDK and Application Default Credentials can deliberately run it with --apply. It skips existing names/IDs and does not touch products, users, carts or orders. No cloud data was written during preparation.
5. Enable Maps SDK for Android in the same Google Cloud project or an authorized Maps project. Set up billing if required by Google. Create a restricted Maps API key limited to Maps SDK for Android and the Android package pk.edu.nfciet.shopease plus your signing SHA-1. Debug and release signing fingerprints can differ. Put it only in your ignored local.properties:
   ```properties
   MAPS_API_KEY=YOUR_RESTRICTED_MAPS_KEY
   ```
   Gradle passes the value to the manifest placeholder. No Maps API key was supplied in the uploaded ZIP. The existing Firebase Android client key is not a substitute for a Maps key. Without Maps key, the pickup list, nearest calculation, and external directions still function once Firestore is configured; embedded map is explicitly unavailable. Do not send a private service account or API key in chat.
6. App UI, pickup names, and directions fallback are English. Google Maps SDK handles underlying map label localization; set device system language to English for English basemap labels where Google offers them. Local official place names may still appear. SDK versions pinned to Maps 20.1.0 and Play services location 21.4.0 (Google official release/setup docs reviewed 28 Dec 2026). No token or billing was configured by this implementation.
7. From ShopEase:
   ```bash
   python scripts/verify_source.py
   java tests/NativeOfflineTestRunner.java
   python scripts/seed_pickup_points.py
   ./gradlew --no-daemon assembleDebug
   ```
   Windows: gradlew.bat --no-daemon assembleDebug. Run on an emulator with Google Play services. Set the emulator's public test location to 31.4200,73.0850; expect Clock Tower nearest. Do not capture your residential location. Test permission denial and approximate permission too. If Gradle downloads fail, use an internet-enabled machine; no SDK cache is embedded in this ZIP.
8. Build APK from Android Studio (Build APK(s)); test it, then rename the validated APK shopease-23-CS-21-v4.0.apk. For a signed release use your existing signing credentials; there are no signing secrets in this package.

## A4 behavior
- Checkout home delivery (same Rs 200 below Rs 5000, free at or above Rs 5000); store pickup free; address fields hidden for pickup.
- Firestore public collection points; validation, retry and empty state, search, maps markers, name/address, zoom controls and dark map style.
- Location request only when the user taps Find nearest, foreground balanced one-shot fix (15s timeout), approximate allowed, blue map location layer, sorted straight-line distances, nearest label, Google Maps directions intent with HTTPS fallback.
- Row or marker info window returns selected point. Checkout saves only public pickup location as Firestore GeoPoint plus contact snapshot; home order keeps old address and no pickupPoint. Transaction checks cart document contents and re-reads chosen point before saving and deleting the checked cart items atomically. Stable attempt ID prevents replacement/duplicate attempts; rules disallow updates. User GPS coordinates never go into order documents.
- Pickup notification text includes public store name and assignment-requested two-day estimate; this is a demo message, not a live warehouse guarantee. Existing order detail reads show pickup or home. Local native A3 API foundation remains in backend/; no live API was deployed.

## Validation status / next
Source and pure-JVM test results are in assignment4/ACCEPTANCE.md. Real Android build, Firebase rules emulator, map provider, permissions, and visual/device regressions remain pending: the execution environment cannot download Gradle/Android SDK. No APK, live Firestore writes, GitHub push, pull request or release has been performed. Before pushing, reconcile with the current public repository history; preserve the assignment-4 branch. Do not expose credentials. Submit the report only after a real screenshot, pull request and release are verified.
