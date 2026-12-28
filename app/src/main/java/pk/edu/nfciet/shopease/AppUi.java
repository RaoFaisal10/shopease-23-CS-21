package pk.edu.nfciet.shopease;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.view.View;
import android.widget.Toast;
import com.google.firebase.FirebaseApp;

/** Tiny shared utilities: intentionally simple enough for an assignment viva. */
public final class AppUi {
    private AppUi() { }

    /** Standard screens respect the current DayNight resource configuration. */
    public static void lightBars(Activity activity) {
        boolean night = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        setBars(activity, activity.getColor(R.color.canvas), !night);
    }

    /** The original navy splash is intentionally dark in either appearance. */
    public static void darkBars(Activity activity) {
        setBars(activity, activity.getColor(R.color.splash_bar), false);
    }

    private static void setBars(Activity activity, int color, boolean light) {
        activity.getWindow().setStatusBarColor(color);
        activity.getWindow().setNavigationBarColor(color);
        View decor = activity.getWindow().getDecorView();
        int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(light ? flags | mask : flags & ~mask);
    }

    /** Null when google-services.json is not configured; never fake a successful login. */
    public static boolean isFirebaseReady(Context context) {
        return FirebaseApp.initializeApp(context) != null;
    }

    public static void goAndClear(Activity from, Class<?> destination) {
        Intent intent = new Intent(from, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    public static void message(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }
}
