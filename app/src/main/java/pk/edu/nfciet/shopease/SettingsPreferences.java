package pk.edu.nfciet.shopease;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.appcompat.app.AppCompatDelegate;

/** Device-local appearance preference. Never stores account or Firebase credentials. */
public final class SettingsPreferences {
    private SettingsPreferences() { }
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }
    public static boolean isDark(Context context) {
        return prefs(context).getBoolean("dark_mode", false);
    }
    public static void applySavedTheme(Context context) {
        AppCompatDelegate.setDefaultNightMode(isDark(context)
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }
    public static void setDark(Context context, boolean enabled) {
        if (isDark(context) != enabled) {
            prefs(context).edit().putBoolean("dark_mode", enabled).apply();
        }
        applySavedTheme(context);
    }
}
