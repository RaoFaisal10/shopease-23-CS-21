package pk.edu.nfciet.shopease;

import android.content.Context;
import android.content.Intent;
import android.widget.RadioGroup;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cash-on-delivery checkout; batch commits order plus cart deletions atomically. */
public class CheckoutActivity extends AppCompatActivity {
    private TextInputEditText name, phone, city, address;
    private TextInputLayout nameWrap, phoneWrap, cityWrap, addressWrap;
    private MaterialButton placeButton;
    private View progress;
    private TextView summary, itemCount, deliveryLabel;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private CollectionReference cartRef;
    private List<DocumentSnapshot> cartDocs = new ArrayList<>();
    private boolean placing;
    private boolean pickup;
    private RadioGroup deliveryChoice;
    private MaterialButton choosePickup;
    private TextView chosenPickup;
    private boolean loaded;
    private long subtotal;
    private String checkoutUid;
    private CheckoutAutofill autofill;
    private boolean fillingProfile, watchingFields, profileResolved, active;
    private long profileRequest, cartRequest;
    private final TextWatcher[] editWatchers = new TextWatcher[CheckoutAutofill.FIELD_COUNT];
    private TextView profileHint;
    private FirebaseAuth.AuthStateListener sessionListener;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppUi.lightBars(this);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) { AppUi.goAndClear(this, LoginActivity.class); return; }
        setContentView(R.layout.activity_checkout);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        nameWrap = findViewById(R.id.tilName); phoneWrap = findViewById(R.id.tilPhone);
        cityWrap = findViewById(R.id.tilCity); addressWrap = findViewById(R.id.tilAddress);
        name = findViewById(R.id.etName); phone = findViewById(R.id.etPhone);
        city = findViewById(R.id.etCity); address = findViewById(R.id.etAddress);
        placeButton = findViewById(R.id.btnPlaceOrder);
        progress = findViewById(R.id.progress);
        summary = findViewById(R.id.tvSummary);
        itemCount = findViewById(R.id.tvItems);
        deliveryLabel = findViewById(R.id.tvDelivery);
        String uid = FirebaseAuth.getInstance().getUid();
        checkoutUid = uid;
        // A restored checkout must never display a previous account's shipping draft.
        if (savedInstanceState != null && !uid.equals(savedInstanceState.getString("checkout.uid"))) {
            AppUi.goAndClear(this, ProductListActivity.class); return;
        }
        autofill = new CheckoutAutofill(savedInstanceState == null ? 0 : savedInstanceState.getInt("checkout.edits", 0));
        profileResolved = savedInstanceState != null && savedInstanceState.getBoolean("checkout.profileResolved", false);
        profileHint = findViewById(R.id.tvCheckoutProfileHint);
        cartRef = db.collection("carts").document(uid).collection("items");
        placeButton.setOnClickListener(v -> placeOrder());
        deliveryChoice=findViewById(R.id.deliveryChoice);
        choosePickup=findViewById(R.id.choosePickup);chosenPickup=findViewById(R.id.chosenPickup);
        deliveryChoice.setOnCheckedChangeListener((g,id)->{pickup=id==R.id.deliveryPickup;updateDelivery();});
        choosePickup.setOnClickListener(v->startActivity(new Intent(this,PickupActivity.class)));
        updateDelivery();
    }
    private void updateDelivery(){
        cityWrap.setVisibility(pickup?View.GONE:View.VISIBLE);
        addressWrap.setVisibility(pickup?View.GONE:View.VISIBLE);
        choosePickup.setVisibility(pickup?View.VISIBLE:View.GONE);
        if(loaded){summary.setText(ShopMoney.rs(subtotal+(pickup?0:ShopMoney.delivery(subtotal))));
            deliveryLabel.setText(pickup?"Free":ShopMoney.deliveryLabel(subtotal));}
    }
    private TextInputEditText[] shippingFields() { return new TextInputEditText[]{name, phone, city, address}; }
    private boolean sameSession() { return checkoutUid != null && checkoutUid.equals(FirebaseAuth.getInstance().getUid()); }
    private boolean currentScreen() { return active && sameSession() && !isFinishing() && !isDestroyed(); }
    private void leaveChangedSession() {
        if (!sameSession()) AppUi.goAndClear(this, LoginActivity.class);
    }
    @Override protected void onResume() {
        super.onResume();
        if (cartRef == null) return;
        if (!sameSession()) { leaveChangedSession(); return; }
        active = true;
        // Android restores EditText values before onResume. Attach watchers only after restoration.
        if (!watchingFields) {
            TextInputEditText[] fields = shippingFields();
            for (int i = 0; i < fields.length; i++) {
                final int field = i;
                editWatchers[i] = new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        if (!fillingProfile) autofill.edited(field);
                    }
                    @Override public void afterTextChanged(Editable s) { }
                };
                fields[i].addTextChangedListener(editWatchers[i]);
            }
            watchingFields = true;
        }
        sessionListener = auth -> { if (active && !sameSession()) leaveChangedSession(); };
        FirebaseAuth.getInstance().addAuthStateListener(sessionListener);
        if (!profileResolved) loadSavedProfile();
        else profileHint.setText(R.string.checkout_profile_editable);
        if (!placing) refreshCart();
    }
    @Override protected void onPause() {
        active = false; profileRequest++; cartRequest++;
        if (sessionListener != null) FirebaseAuth.getInstance().removeAuthStateListener(sessionListener);
        sessionListener = null;
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (autofill != null) {
            out.putString("checkout.uid", checkoutUid);
            out.putInt("checkout.edits", autofill.mask());
            out.putBoolean("checkout.profileResolved", profileResolved);
        }
    }
    private void loadSavedProfile() {
        final long request = ++profileRequest;
        profileHint.setText(R.string.checkout_profile_loading);
        new FirebaseProfileStore().load(checkoutUid, (profile, error) -> {
            if (request != profileRequest || !currentScreen()) return;
            if (error != null || profile == null) {
                profileHint.setText(R.string.checkout_profile_unavailable);
                return; // Manual checkout remains available. Retry on next resume.
            }
            profileResolved = true;
            TextInputEditText[] fields = shippingFields();
            String[] saved = {profile.name, profile.phone, profile.city, profile.address};
            fillingProfile = true;
            try {
                for (int i = 0; i < fields.length; i++) {
                    String current = fields[i].getText() == null ? "" : fields[i].getText().toString();
                    if (autofill.shouldFill(i, current, saved[i])) fields[i].setText(saved[i]);
                }
            } finally { fillingProfile = false; }
            profileHint.setText(R.string.checkout_profile_editable);
        });
    }
    private void refreshCart() {
        loaded = false;
        placeButton.setEnabled(false);
        summary.setText("Refreshing your bag…");
        final long request = ++cartRequest;
        cartRef.get(Source.SERVER).addOnSuccessListener(this, snap -> {
            if (request != cartRequest || !currentScreen() || placing) return;
            applyCartSnapshot(snap);
            if (cartDocs.isEmpty()) AppUi.message(this, "Your bag is empty. Add something first.");
        }).addOnFailureListener(this, e -> {
            if (request != cartRequest || !currentScreen() || placing) return;
            FirestoreUiErrors.log("Read checkout cart", e);
            summary.setText("Bag unavailable — return to your bag to retry.");
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(FirestoreUiErrors.title(e, "Cart"))
                    .setMessage(FirestoreUiErrors.message(e))
                    .setPositiveButton("OK", (dialog, which) -> dialog.dismiss())
                    .show();
        });
    }
    private void applyCartSnapshot(QuerySnapshot snapshot) {
        cartDocs = snapshot.getDocuments();
        subtotal = 0;
        long items = 0;
        for (DocumentSnapshot doc : cartDocs) {
            Long price = doc.getLong("price");
            Long quantity = doc.getLong("quantity");
            if (price != null && quantity != null && price > 0 && quantity > 0) {
                subtotal += price * quantity;
                items += quantity;
            }
        }
        loaded = true;
        itemCount.setText(items + (items == 1 ? " item" : " items"));
        updateDelivery();
        placeButton.setEnabled(!placing && subtotal > 0 && !cartDocs.isEmpty());
    }

    private static String value(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
    private boolean validate() {
        nameWrap.setError(null); phoneWrap.setError(null); cityWrap.setError(null); addressWrap.setError(null);
        if (value(name).isEmpty()) { nameWrap.setError("Enter your full name"); name.requestFocus(); return false; }
        if (!value(phone).matches("03\\d{9}")) { phoneWrap.setError("Enter 11 digits starting with 03"); phone.requestFocus(); return false; }
        if(pickup){AppUi.message(this,"Pickup selection will be available in the next milestone");return false;}
        if (value(city).isEmpty()) { cityWrap.setError("Enter your city"); city.requestFocus(); return false; }
        if (value(address).isEmpty()) { addressWrap.setError("Enter your street address"); address.requestFocus(); return false; }
        return true;
    }
    private void setPlacing(boolean value) {
        placing = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        placeButton.setEnabled(!value && loaded && subtotal > 0 && !cartDocs.isEmpty());
        placeButton.setText(value ? "Placing your order…" : "Place order");
    }
    private void placeOrder() {
        if (placing || !loaded) return;
        if (!sameSession()) { leaveChangedSession(); return; }
        if (!validate()) return;
        if (cartDocs.isEmpty() || subtotal == 0) { AppUi.message(this, "Your bag is empty"); return; }
        setPlacing(true); // blocks a second tap during server re-check and batch commit
        // Re-read from the server before placing, so the cart snapshot is not stale.
        cartRef.get(Source.SERVER).addOnSuccessListener(this, latest -> {
            if (!sameSession()) { setPlacing(false); leaveChangedSession(); return; }
            applyCartSnapshot(latest);
            if (cartDocs.isEmpty() || subtotal <= 0) {
                setPlacing(false);
                AppUi.message(this, "Your bag is empty. Add something first.");
                return;
            }
            commitOrder();
        }).addOnFailureListener(this, error -> {
            setPlacing(false);
            AppUi.message(this, "Could not verify your bag. Please try again.");
        });
    }
    private void commitOrder() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null || !uid.equals(checkoutUid)) { setPlacing(false); AppUi.goAndClear(this, LoginActivity.class); return; }
        List<Map<String, Object>> items = new ArrayList<>();
        for (DocumentSnapshot doc : cartDocs) {
            Long unit = doc.getLong("price"), qty = doc.getLong("quantity");
            if (unit == null || qty == null || unit < 0 || qty <= 0) {
                setPlacing(false); AppUi.message(this, "Your bag contains an invalid item."); return;
            }
            Map<String, Object> item = new HashMap<>();
            item.put("productId", doc.getId()); item.put("title", doc.getString("title"));
            item.put("price", unit); item.put("quantity", qty);
            items.add(item);
        }
        Map<String, Object> shipping = new HashMap<>();
        shipping.put("name", value(name)); shipping.put("phone", value(phone));
        shipping.put("city", value(city)); shipping.put("street", value(address));
        long delivery = ShopMoney.delivery(subtotal);
        Map<String, Object> order = new HashMap<>();
        order.put("userId", uid); order.put("items", items);
        order.put("subtotal", subtotal); order.put("deliveryFee", delivery);
        order.put("total", subtotal + delivery); order.put("address", shipping);
        order.put("paymentMethod", "COD"); order.put("status", "placed");
        order.put("createdAt", FieldValue.serverTimestamp());
        WriteBatch batch = db.batch();
        DocumentReference orderRef = db.collection("orders").document();
        batch.set(orderRef, order);
        for (DocumentSnapshot doc : cartDocs) batch.delete(doc.getReference());
        Context appContext = getApplicationContext();
        String confirmedOrderId = orderRef.getId();
        // The notification listener is not activity-scoped: a committed order can finish while
        // the checkout screen is stopped or rotating. The UI listener remains lifecycle-scoped.
        batch.commit().addOnSuccessListener(unused ->
                OrderNotifier.show(appContext, uid, confirmedOrderId))
                .addOnSuccessListener(this, unused -> {
            if (!sameSession()) { leaveChangedSession(); return; }
            AppUi.message(this, "Order placed! ID: " + orderRef.getId());
            AppUi.goAndClear(this, ProductListActivity.class);
        }).addOnFailureListener(this, error -> {
            if (!sameSession()) { leaveChangedSession(); return; }
            setPlacing(false);
            AppUi.message(this, error.getLocalizedMessage() == null ? "Order failed. Try again." : error.getLocalizedMessage());
        });
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
