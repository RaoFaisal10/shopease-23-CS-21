# Android Studio compilation hotfix — ShopEase 4.2.1
Baseline: ShopEase 4.2.0 Native Dual Maps Assignment4.
User-provided compiler output: :app:compileDebugJavaWithJavac failed because org.osmdroid.config.Configuration.getInstance() returns IConfigurationProvider; the old variable was incorrectly declared Configuration, producing five Java errors. The UI error count included another diagnostic; AppUi API deprecation is a non-fatal compiler note.

## Correction
- StoreMap.java: import org.osmdroid.config.IConfigurationProvider; declare IConfigurationProvider c = Configuration.getInstance(); keep existing load/cache/user-agent operations. No need to change the osmdroid dependency.
- gradle.properties: remove android.dependency.excludeLibraryComponentsFromConstraints=true; preserve default constraint resolution (important for the Firebase BOM). No warning suppression.
- Bump versionCode 6 → 7, versionName 4.2.0 → 4.2.1, Profile footer and OSM user agent. Existing target SDK, AGP, Gradle and dependencies unchanged.

Upstream API reference:
https://github.com/osmdroid/osmdroid/blob/master/osmdroid-android/src/main/java/org/osmdroid/config/Configuration.java
https://github.com/osmdroid/osmdroid/blob/master/osmdroid-android/src/main/java/org/osmdroid/config/IConfigurationProvider.java

For a minimal fix to the project already open in Android Studio, apply the import and declaration changes, remove the property line, then sync and run ./gradlew :app:assembleDebug. Alternatively replace the project with this full ZIP while preserving your machine-specific local.properties (including any configured restricted Maps key). No reinstall or clear data required.

Validation: 45 source/resource checks; 70 JVM assertions; corrected configuration block type-checks against a minimal documented signature model while original declaration is rejected (negative control). Actual Android assembleDebug was attempted, but Gradle wrapper could not download the distribution in this environment; Android SDK and actual dependency compile are not available here. Run the user’s local build to verify, then open the maps and test the existing device checklist. No Firebase changes, GitHub push, or submission/release changes.
