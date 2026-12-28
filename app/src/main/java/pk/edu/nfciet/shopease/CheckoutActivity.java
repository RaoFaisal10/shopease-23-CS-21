package pk.edu.nfciet.shopease;

import android.content.Context;
import android.content.Intent;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.firebase.firestore.GeoPoint;
import com.google.firebase.firestore.FirebaseFirestoreException;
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
    private PickupPoint chosen;
    private String attemptId;
    private final ActivityResultLauncher<Intent> pickLauncher=registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),result->{
            Intent d=result.getData();
            if(result.getResultCode()!=RESULT_OK||d==null||!sameSession()||placing)return;
            String id=d.getStringExtra("id"), n=d.getStringExtra("name"), a=d.getStringExtra("address");
            double y=d.getDoubleExtra("lat",Double.NaN),x=d.getDoubleExtra("lng",Double.NaN);
            if(id==null||id.trim().isEmpty()||id.contains("/")||n==null||n.trim().isEmpty()||a==null||a.trim().isEmpty()||!PickupPoint.validCoordinates(y,x))return;
            chosen=new PickupPoint(id,n,a,y,x); updateDelivery();
        });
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
        toolbar.setNavigationOnClickListener(v -> {if(!placing)finish();});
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
        choosePickup.setOnClickListener(v->pickLauncher.launch(new Intent(this,PickupActivity.class)));
        if(savedInstanceState!=null){
            attemptId=savedInstanceState.getString("pickup.attempt");
            String id=savedInstanceState.getString("pickup.id");
            if(id!=null)chosen=new PickupPoint(id,savedInstanceState.getString("pickup.name",""),savedInstanceState.getString("pickup.address",""),
                savedInstanceState.getDouble("pickup.lat"),savedInstanceState.getDouble("pickup.lng"));
            pickup=savedInstanceState.getBoolean("pickup.selected");
            deliveryChoice.check(pickup?R.id.deliveryPickup:R.id.deliveryHome);
        }
        updateDelivery();
    }
    private void updateDelivery(){
        cityWrap.setVisibility(pickup?View.GONE:View.VISIBLE);
        addressWrap.setVisibility(pickup?View.GONE:View.VISIBLE);
        choosePickup.setVisibility(pickup?View.VISIBLE:View.GONE);
        chosenPickup.setVisibility(pickup&&chosen!=null?View.VISIBLE:View.GONE);
        if(chosen!=null)chosenPickup.setText(chosen.name+"\n"+chosen.address);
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
        if (!placing) {
            if(attemptId!=null){
                String prior=attemptId;
                db.collection("orders").document(prior).get(Source.SERVER).addOnCompleteListener(this,check->{
                    if(currentScreen()&&prior.equals(attemptId)&&check.isSuccessful()&&check.getResult().exists()
                        &&checkoutUid.equals(check.getResult().getString("userId"))){
                        AppUi.message(this,"Order already placed: "+prior);
                        AppUi.goAndClear(this,ProductListActivity.class);
                    }
                });
            }
            refreshCart();
        }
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
            out.putBoolean("pickup.selected",pickup);
            out.putString("pickup.attempt",attemptId);
            if(chosen!=null){out.putString("pickup.id",chosen.id);out.putString("pickup.name",chosen.name);out.putString("pickup.address",chosen.address);
                out.putDouble("pickup.lat",chosen.lat);out.putDouble("pickup.lng",chosen.lng);}
        }
    }
    private void loadSavedProfile() {
        final long request = ++profileRequest;
        profileHint.setText(R.string.checkout_profile_loading);
        new FirebaseProfileStore().load(checkoutUid, (profile, error) -> {
            if (request != profileRequest || !currentScreen() || placing) return;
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
        if(pickup){if(chosen==null){AppUi.message(this,"Choose a pickup point");return false;}return true;}
        if (value(city).isEmpty()) { cityWrap.setError("Enter your city"); city.requestFocus(); return false; }
        if (value(address).isEmpty()) { addressWrap.setError("Enter your street address"); address.requestFocus(); return false; }
        return true;
    }
    private void setPlacing(boolean value) {
        placing = value;
        if(deliveryChoice!=null){deliveryChoice.setEnabled(!value);for(int i=0;i<deliveryChoice.getChildCount();i++)deliveryChoice.getChildAt(i).setEnabled(!value);}
        if(choosePickup!=null)choosePickup.setEnabled(!value);
        for(TextInputEditText field:shippingFields())field.setEnabled(!value);
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        placeButton.setEnabled(!value && loaded && subtotal > 0 && !cartDocs.isEmpty());
        placeButton.setText(value ? "Placing your order…" : "Place order");
    }
    private void placeOrder() {
        if (placing || !loaded) return;
        if (!sameSession()) { leaveChangedSession(); return; }
        if (!validate()) return;
        if (cartDocs.isEmpty() || subtotal == 0) { AppUi.message(this, "Your bag is empty"); return; }
        if(attemptId==null)attemptId=db.collection("orders").document().getId();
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
        final boolean storePickup=pickup;
        final PickupPoint selected=chosen;
        final String customerName=value(name),customerPhone=value(phone);
        long delivery = storePickup?0:ShopMoney.delivery(subtotal);
        Map<String, Object> order = new HashMap<>();
        order.put("userId", uid); order.put("items", items);
        order.put("subtotal", subtotal); order.put("deliveryFee", delivery);
        order.put("total", subtotal + delivery);
        order.put("deliveryType",storePickup?"pickup":"home");
        if(!storePickup)order.put("address", shipping);
        order.put("paymentMethod", "COD"); order.put("status", "placed");
        order.put("createdAt", FieldValue.serverTimestamp());
        DocumentReference orderRef=db.collection("orders").document(attemptId);
        final List<DocumentSnapshot> expected=new ArrayList<>(cartDocs);
        final DocumentReference pickupRef=storePickup?db.collection("pickupPoints").document(selected.id):null;
        Context appContext=getApplicationContext();
        String confirmedOrderId=orderRef.getId();
        // Transaction revalidates the public pickup document and unchanged cart before any writes.
        db.runTransaction(tx->{
            if(storePickup){
                PickupPoint current=PickupPoint.from(tx.get(pickupRef));
                if(current==null)throw new FirebaseFirestoreException("Pickup point unavailable; choose another",FirebaseFirestoreException.Code.FAILED_PRECONDITION);
                Map<String,Object> pp=new HashMap<>();pp.put("id",current.id);pp.put("name",current.name);pp.put("address",current.address);
                pp.put("location",new GeoPoint(current.lat,current.lng));pp.put("customerName",customerName);pp.put("customerPhone",customerPhone);
                order.put("pickupPoint",pp);
            }
            for(DocumentSnapshot doc:expected){
                DocumentSnapshot live=tx.get(doc.getReference());
                if(!live.exists()||!java.util.Objects.equals(doc.getData(),live.getData()))
                    throw new FirebaseFirestoreException("Bag changed; refresh and retry",FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            tx.set(orderRef,order);
            for(DocumentSnapshot doc:expected)tx.delete(doc.getReference());
            return null;
        }).addOnSuccessListener(unused -> {
            Object pp=order.get("pickupPoint");
            String pickupName=pp instanceof Map?(String)((Map<?,?>)pp).get("name"):null;
            OrderNotifier.show(appContext,uid,confirmedOrderId,pickupName);
        })
                .addOnSuccessListener(this, unused -> {
            if (!sameSession()) { leaveChangedSession(); return; }
            AppUi.message(this, "Order placed! ID: " + orderRef.getId());
            AppUi.goAndClear(this, ProductListActivity.class);
        }).addOnFailureListener(this, error -> {
            if (!sameSession()) { leaveChangedSession(); return; }
            // If the response was interrupted after commit, the same ID prevents a second order.
            orderRef.get(Source.SERVER).addOnCompleteListener(this,check->{
                if(!sameSession()){leaveChangedSession();return;}
                if(check.isSuccessful()&&check.getResult().exists()&&uid.equals(check.getResult().getString("userId"))){
                    AppUi.message(this,"Order already placed: "+confirmedOrderId);
                    AppUi.goAndClear(this,ProductListActivity.class);return;
                }
                setPlacing(false);
                AppUi.message(this,"Order not confirmed. Check the bag or pickup point and retry.");
                refreshCart();
            });
        });
    }
    @Override public boolean onSupportNavigateUp() { if(!placing)finish(); return true; }
}
