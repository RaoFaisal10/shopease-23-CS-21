package pk.edu.nfciet.shopease;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.google.firebase.auth.FirebaseAuth;

/** Local order confirmation, called only when the database confirms an order. */
public final class OrderNotifier {
    public static final String CHANNEL_ID = "orders";
    private static final String PREFS = "order_notifications";
    private static final String ASKED = "permission_requested";
    private static final int NOTIFICATION_ID = 1001;
    private static final String TAG = "ShopEaseOrders";

    private OrderNotifier() { }

    /** Android 8+ requires a channel. Recreating it does not reset user settings. */
    public static void ensureChannel(Context context) {
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) return;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.orders_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(context.getString(R.string.orders_channel_description));
            manager.createNotificationChannel(channel);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not create order notification channel", error);
        }
    }

    /** Prompt once per installation, not on every tab change, rotation or denied request. */
    public static void requestPermissionOnce(Context context, Runnable request) {
        if (Build.VERSION.SDK_INT < 33) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(ASKED, false)) return;
        // Record before launching because the permission dialog can recreate the activity.
        prefs.edit().putBoolean(ASKED, true).apply();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        try {
            request.run();
        } catch (RuntimeException error) {
            // No dialog was launched: allow a later activity launch to try again.
            prefs.edit().putBoolean(ASKED, false).apply();
            Log.w(TAG, "Could not request notification permission", error);
        }
    }

    /** Best-effort notification; failure or denial must never turn a paid/COD order into a failure. */
    public static void show(Context context, String ownerUid, String orderId) {show(context,ownerUid,orderId,null);}
    public static synchronized void show(Context context, String ownerUid, String orderId,String pickupName) {
        if (ownerUid == null || orderId == null || orderId.trim().isEmpty()) return;
        try {
            // An order can finish after logout or account switching. Do not notify the next user.
            if (!ownerUid.equals(FirebaseAuth.getInstance().getUid())) return;
            ensureChannel(context);
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
            NotificationManagerCompat notifications = NotificationManagerCompat.from(context);
            if (!notifications.areNotificationsEnabled()) return;
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            NotificationChannel channel = manager == null ? null : manager.getNotificationChannel(CHANNEL_ID);
            if (channel == null || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return;

            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String key = "posted_" + orderId;
            if (prefs.getBoolean(key, false)) return;

            // An explicit immutable PendingIntent opens the authenticated host (or Login if signed out).
            // Distinct data makes the PendingIntent identity unique to this order; no personal data is displayed.
            Intent open = new Intent(context, ProductListActivity.class)
                    .putExtra("openOrders",true)
                    .setData(Uri.parse("shopease://order-confirmation/" + Uri.encode(orderId)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            PendingIntent tap = PendingIntent.getActivity(context, 0, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_order_notification)
                    .setContentTitle(context.getString(R.string.order_notification_title))
                    .setContentText(pickupName==null?context.getString(R.string.order_notification_body):"Ready for pickup at "+pickupName+" in 2 days.")
                    .setContentIntent(tap)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true);
            // The tag keeps distinct orders separate and replaces any surviving copy of this order.
            notifications.notify(key, NOTIFICATION_ID, builder.build());
            prefs.edit().putBoolean(key, true).apply();
        } catch (RuntimeException error) {
            // Includes permission changes between check and notify, or notification-service failures.
            Log.w(TAG, "Order saved but confirmation notification unavailable", error);
        }
    }
}
