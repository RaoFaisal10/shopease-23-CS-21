# Native Assignment 4 acceptance

| Check | Status |
|---|---|
| Exact input ZIP integrity | Passed CRC; original client JSON and catalog seed match byte-for-byte |
| Existing Android package/Firebase project | Preserved pk.edu.nfciet.shopease / shop-ease-228e9 |
| Native A3 source restoration | Same-project Phase07 merged into exact input; A3 functionality retained as source |
| Java grammar and Android resources/legacy contract | 29/29 offline checks (Java source parser, not Android compilation) |
| JVM pricing and pickup policy / order-history model | 23/23 compiled and executed actual Java checks |
| Pickup point seed | 3 validated, dry run only |
| Five required Git commits | Local, exact messages, not pushed |
| Full Gradle assembleDebug | Attempted; Gradle distribution download fails DNS/network; Android SDK unavailable |
| Firestore rules emulator and real authenticated store | Pending; no SDK/emulator or production deployment |
| Device UI/map tiles/English labels and location | Pending, requires configured Maps key and Android device or emulator |
| Login, registration, cart, profile, theme, settings, order history, home and pickup checkout | Runtime regression pending |
| Android notifications / directions / rotate and permission denial | Runtime pending |
| Release APK, PR, release and final PDF report | Pending |

No live database writes or GitHub pushes. The source candidate has not been proven to compile on Android. The A2-derived dependency versions and toolchain were preserved except the new map/location SDKs and version 4.0. The A3 FastAPI foundation files are included unchanged; its full tests require missing Python dependencies and Firebase emulator access as appropriate.
