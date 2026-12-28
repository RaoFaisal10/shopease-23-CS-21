package pk.edu.nfciet.shopease;

import android.app.Application;

/** Restore the chosen theme before any activity is created. */
public class ShopEaseApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        SettingsPreferences.applySavedTheme(this);
        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags("en"));
    }
}
