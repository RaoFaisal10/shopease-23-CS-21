package pk.edu.nfciet.shopease;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import androidx.appcompat.widget.SwitchCompat;

/** Bind local settings actions to the current profile view, and release them on destruction. */
final class SettingsActions {
    private SettingsActions() { }
    static void bind(View root, Activity activity, Runnable logout) {
        SwitchCompat dark = root.findViewById(R.id.swDark);
        if(dark==null)return;
        dark.setOnCheckedChangeListener(null);
        dark.setChecked(SettingsPreferences.isDark(activity));
        dark.setOnCheckedChangeListener((button, checked) -> SettingsPreferences.setDark(activity, checked));
        root.findViewById(R.id.btnShare).setOnClickListener(v -> share(activity));
        root.findViewById(R.id.btnSupport).setOnClickListener(v -> support(activity));
        root.findViewById(R.id.btnLogout).setOnClickListener(v -> logout.run());
    }
    static void unbind(View root) {
        SwitchCompat dark = root.findViewById(R.id.swDark);
        if(dark==null)return;
        dark.setOnCheckedChangeListener(null);
        root.findViewById(R.id.btnShare).setOnClickListener(null);
        root.findViewById(R.id.btnSupport).setOnClickListener(null);
        root.findViewById(R.id.btnLogout).setOnClickListener(null);
    }
    static void share(Activity activity) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, activity.getString(R.string.settings_share_text));
        try {
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.settings_share_chooser)));
        } catch (ActivityNotFoundException e) {
            AppUi.message(activity, activity.getString(R.string.settings_share_unavailable));
        }
    }
    static void support(Activity activity) {
        // The instructor's address is illustrative. A reserved demo address is configurable in strings.xml.
        Intent mail = new Intent(Intent.ACTION_SENDTO,
                Uri.parse("mailto:" + activity.getString(R.string.settings_support_email)));
        mail.putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.settings_support_subject));
        try {
            activity.startActivity(mail);
        } catch (ActivityNotFoundException e) {
            AppUi.message(activity, activity.getString(R.string.settings_no_email));
        }
    }
}
