package pk.edu.nfciet.shopease;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;

/** Assignment 3, milestone 1: shared toolbar and three fragment destinations. */
public class ProductListActivity extends AppCompatActivity {
    private final ActivityResultLauncher<String> askNotify = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> { });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppUi.lightBars(this);
        if (!AppUi.isFirebaseReady(this) || FirebaseAuth.getInstance().getCurrentUser() == null) {
            AppUi.goAndClear(this, LoginActivity.class);
            return;
        }
        setContentView(R.layout.activity_product_list);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("");

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        FragmentManager manager = getSupportFragmentManager();
        // FragmentManager restores the fragment during super.onCreate(). Do not replace it
        // on rotation: keep its identity and let Android restore its view state.
        Fragment restored = manager.findFragmentById(R.id.container);
        if (savedInstanceState == null || restored == null) {
            showTab(getIntent().getBooleanExtra("openOrders",false)?R.id.nav_orders:R.id.nav_home);
            restored = manager.findFragmentById(R.id.container);
        }
        // Align the selected tab before installing the listener, so restoration is not a new switch.
        nav.setSelectedItemId(restored instanceof ProfileFragment ? R.id.nav_profile : restored instanceof OrdersFragment ? R.id.nav_orders : R.id.nav_home);
        nav.setOnItemSelectedListener(item -> showTab(item.getItemId()));
        nav.setOnItemReselectedListener(item -> { }); // Repeated taps keep the existing fragment.
        OrderNotifier.ensureChannel(this);
        OrderNotifier.requestPermissionOnce(this,
                () -> askNotify.launch(Manifest.permission.POST_NOTIFICATIONS));
    }

    private boolean showTab(int itemId) {
        if (itemId != R.id.nav_home && itemId != R.id.nav_profile && itemId != R.id.nav_orders) return false;
        FragmentManager manager = getSupportFragmentManager();
        if (manager.isStateSaved()) return false;
        Fragment current = manager.findFragmentById(R.id.container);
        if ((itemId == R.id.nav_profile && current instanceof ProfileFragment)
                || (itemId == R.id.nav_orders && current instanceof OrdersFragment)
                || (itemId == R.id.nav_home && current instanceof HomeFragment)) return true;

        Fragment next = itemId == R.id.nav_profile ? new ProfileFragment()
                : itemId == R.id.nav_orders ? new OrdersFragment() : new HomeFragment();
        // These small, top-level destinations are not back-stack entries. A synchronous replace
        // keeps the selected item and visible fragment in sync even during rapid tab switching.
        manager.beginTransaction().setReorderingAllowed(true)
                .replace(R.id.container, next).commitNow();
        return true;
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }
    @Override public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_cart) {
            startActivity(new Intent(this, CartActivity.class)); return true;
        }
        if (item.getItemId() == R.id.action_logout) {
            FirebaseAuth.getInstance().signOut();
            AppUi.goAndClear(this, LoginActivity.class);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
