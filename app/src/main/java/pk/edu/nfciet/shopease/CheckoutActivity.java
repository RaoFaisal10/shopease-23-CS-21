package pk.edu.nfciet.shopease;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.*;

/** Home delivery requires an explicitly selected saved address; pickup requires a store. */
public final class CheckoutActivity extends AppCompatActivity {
    private FirebaseFirestore db;
    private CollectionReference cartRef;
    private String owner,attemptId;
    private boolean active,placing,loaded,pickup,filling,watching,confirming,completed;
    private String confirmedId;
    private long profileRequest,cartRequest,subtotal;
    private CheckoutAutofill autofill;
    private DeliveryAddress address;
    private PickupPoint chosen;
    private List<DocumentSnapshot> cartDocs=new ArrayList<>();
    private RadioGroup deliveryChoice;
    private TextInputEditText name,phone;
    private TextInputLayout nameWrap,phoneWrap;
    private TextView summary,deliveryLabel,itemCount,lines,addressTitle,addressDetail,addressHint,pickupDetail,profileHint;
    private View addressPanel,addressBar,progress,retry;
    private MaterialButton place,chooseAddress,choosePickup;
    private FirebaseAuth.AuthStateListener sessionListener;
    private final ActivityResultLauncher<Intent> addressLauncher=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        if(r.getResultCode()!=RESULT_OK||!sameSession()||placing)return;
        DeliveryAddress selected=AddressTransfer.get(r.getData());
        if(CheckoutPolicy.validHome(selected)){address=selected;updateDelivery();}
    });
    private final ActivityResultLauncher<Intent> pickupLauncher=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        Intent d=r.getData();
        if(r.getResultCode()!=RESULT_OK||d==null||!sameSession()||placing)return;
        String id=d.getStringExtra("id"), n=d.getStringExtra("name"), a=d.getStringExtra("address");
        double lat=d.getDoubleExtra("lat",Double.NaN),lng=d.getDoubleExtra("lng",Double.NaN);
        if(id!=null&&!id.trim().isEmpty()&&!id.contains("/")&&n!=null&&!n.trim().isEmpty()&&a!=null&&!a.trim().isEmpty()&&PickupPolicy.validCoordinates(lat,lng)){
            chosen=new PickupPoint(id,n,a,lat,lng);updateDelivery();
        }
    });
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);AppUi.lightBars(this);
        if(!AppUi.isFirebaseReady(this)){finish();return;}
        owner=FirebaseAuth.getInstance().getUid();
        if(owner==null||(state!=null&&!owner.equals(state.getString("owner")))){AppUi.goAndClear(this,LoginActivity.class);return;}
        db=FirebaseFirestore.getInstance();cartRef=db.collection("carts").document(owner).collection("items");
        setContentView(R.layout.activity_checkout);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v->{if(!placing)finish();});
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){if(placing)AppUi.message(CheckoutActivity.this,"Please wait while your order is confirmed.");else finish();}
        });
        name=findViewById(R.id.etName);phone=findViewById(R.id.etPhone);nameWrap=findViewById(R.id.tilName);phoneWrap=findViewById(R.id.tilPhone);
        summary=findViewById(R.id.tvSummary);deliveryLabel=findViewById(R.id.tvDelivery);itemCount=findViewById(R.id.tvItems);lines=findViewById(R.id.checkoutLines);
        addressTitle=findViewById(R.id.checkoutAddressTitle);addressDetail=findViewById(R.id.checkoutAddressDetail);addressHint=findViewById(R.id.addressRequiredHint);
        addressPanel=findViewById(R.id.homeAddressPanel);addressBar=findViewById(R.id.addressBar);chooseAddress=findViewById(R.id.chooseAddress);
        choosePickup=findViewById(R.id.choosePickup);pickupDetail=findViewById(R.id.chosenPickup);profileHint=findViewById(R.id.tvCheckoutProfileHint);
        deliveryChoice=findViewById(R.id.deliveryChoice);progress=findViewById(R.id.progress);retry=findViewById(R.id.retryCheckout);place=findViewById(R.id.btnPlaceOrder);
        autofill=new CheckoutAutofill(state==null?0:state.getInt("edits"));
        if(state!=null){
            pickup=state.getBoolean("pickup");address=AddressTransfer.unpack(state.getBundle("address"));attemptId=state.getString("attemptId");
            String id=state.getString("pickupId");if(id!=null)chosen=new PickupPoint(id,state.getString("pickupName",""),state.getString("pickupAddress",""),state.getDouble("lat"),state.getDouble("lng"));
        }
        deliveryChoice.check(pickup?R.id.deliveryPickup:R.id.deliveryHome);
        deliveryChoice.setOnCheckedChangeListener((g,id)->{if(!placing){pickup=id==R.id.deliveryPickup;updateDelivery();}});
        chooseAddress.setOnClickListener(v->openAddressBook());addressBar.setOnClickListener(v->openAddressBook());
        choosePickup.setOnClickListener(v->openPickup());
        retry.setOnClickListener(v->refreshCart());place.setOnClickListener(v->review());
        place.setEnabled(false);updateDelivery();
    }
    private boolean sameSession(){return owner!=null&&owner.equals(FirebaseAuth.getInstance().getUid());}
    private boolean currentScreen(){return active&&sameSession()&&!isFinishing()&&!isDestroyed();}
    private void leaveSession(){if(!sameSession()&&!isFinishing())AppUi.goAndClear(this,LoginActivity.class);}
    private void openAddressBook(){if(!placing&&sameSession())addressLauncher.launch(new Intent(this,AddressBookActivity.class).putExtra(AddressBookActivity.CHOOSE,true));}
    private void openPickup(){if(!placing&&sameSession())pickupLauncher.launch(new Intent(this,PickupActivity.class));}
    @Override protected void onResume(){
        super.onResume();if(cartRef==null)return;if(!sameSession()){leaveSession();return;}active=true;
        if(!watching){
            TextInputEditText[] fields={name,phone};
            for(int i=0;i<fields.length;i++){final int index=i;fields[i].addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){if(!filling)autofill.edited(index);}
                public void afterTextChanged(Editable s){if(index==0)nameWrap.setError(null);else phoneWrap.setError(null);}
            });}watching=true;
        }
        sessionListener=auth->{if(active&&!sameSession())leaveSession();};FirebaseAuth.getInstance().addAuthStateListener(sessionListener);
        if(confirmedId!=null){completeOrder(confirmedId);return;}
        if(!placing&&!completed){loadProfile();recoverAttempt();refreshCart();}
    }
    @Override protected void onPause(){
        active=false;profileRequest++;cartRequest++;
        if(sessionListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(sessionListener);sessionListener=null;super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("owner",owner);out.putString("attemptId",attemptId);out.putBoolean("pickup",pickup);
        if(autofill!=null)out.putInt("edits",autofill.mask());out.putBundle("address",AddressTransfer.pack(address));
        if(chosen!=null){out.putString("pickupId",chosen.id);out.putString("pickupName",chosen.name);out.putString("pickupAddress",chosen.address);out.putDouble("lat",chosen.lat);out.putDouble("lng",chosen.lng);}
        super.onSaveInstanceState(out);
    }
    private void loadProfile(){
        final long ticket=++profileRequest;
        new FirebaseProfileStore().load(owner,(profile,error)->{
            if(ticket!=profileRequest||!currentScreen()||placing)return;
            if(error!=null||profile==null){profileHint.setText("Enter the recipient’s contact details for this order.");return;}
            filling=true;
            try{if(autofill.shouldFill(0,text(name),profile.name))name.setText(profile.name);
                if(autofill.shouldFill(1,text(phone),profile.phone))phone.setText(profile.phone);}
            finally{filling=false;}
            profileHint.setText("Saved contact details are used where available. Changes here apply to this order only.");
        });
    }
    private void recoverAttempt(){
        if(attemptId==null)return;String prior=attemptId;
        db.collection("orders").document(prior).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(currentScreen()&&prior.equals(attemptId)&&t.isSuccessful()&&t.getResult().exists()&&owner.equals(t.getResult().getString("userId")))completeOrder(prior);
        });
    }
    private void refreshCart(){
        if(!currentScreen()||placing)return;
        final long request=++cartRequest;loaded=false;retry.setVisibility(View.GONE);place.setEnabled(false);summary.setText("Loading…");
        cartRef.get(Source.SERVER).addOnCompleteListener(this,t->{
            if(!currentScreen()||request!=cartRequest||placing)return;
            if(!t.isSuccessful()){showCartError("Could not load your bag. Check your connection and retry.");return;}
            applyCart(t.getResult().getDocuments());
        });
    }
    private void showCartError(String message){
        loaded=false;cartDocs.clear();subtotal=0;lines.setText(message);summary.setText("Unavailable");itemCount.setText("—");retry.setVisibility(View.VISIBLE);place.setEnabled(false);
    }
    private static long amount(DocumentSnapshot doc,String key){
        Long v=CheckoutPolicy.positiveInteger(doc.get(key));if(v==null)throw new IllegalArgumentException("Invalid "+key);return v;
    }
    private void applyCart(List<DocumentSnapshot> docs){
        long total=0,count=0;StringBuilder list=new StringBuilder();
        try{
            for(DocumentSnapshot d:docs){
                long price=amount(d,"price"),qty=amount(d,"quantity");long line=CheckoutPolicy.lineTotal(price,qty);
                total=Math.addExact(total,line);count=Math.addExact(count,qty);
                String title=DeliveryAddress.text(d.get("title"));
                if(title.isEmpty())title="Item";
                list.append(title).append(" × ").append(qty).append("  ·  ").append(ShopMoney.rs(line)).append("\n");
            }
            if(total>0)CheckoutPolicy.total(false,total);
        }catch(RuntimeException e){showCartError("One or more bag items are invalid. Return to the bag and remove or re-add them.");return;}
        cartDocs=new ArrayList<>(docs);subtotal=total;loaded=true;retry.setVisibility(View.GONE);
        itemCount.setText(count+(count==1?" item":" items"));
        lines.setText(docs.isEmpty()?"Your bag is empty. Return to the shop to add items.":list.toString().trim()+"\n\nSubtotal  "+ShopMoney.rs(total));
        updateDelivery();
    }
    private void updateDelivery(){
        addressPanel.setVisibility(pickup?View.GONE:View.VISIBLE);
        choosePickup.setVisibility(pickup?View.VISIBLE:View.GONE);
        pickupDetail.setVisibility(pickup&&chosen!=null?View.VISIBLE:View.GONE);
        if(chosen!=null)pickupDetail.setText(chosen.name+"\n"+chosen.address);
        boolean validAddress=CheckoutPolicy.validHome(address);
        addressTitle.setText(validAddress?address.label:"Choose delivery address");
        addressDetail.setText(validAddress?address.summary()+"\n"+address.sourceLabel():"Select a saved address or add a new one.");
        chooseAddress.setText(validAddress?"Change address  →":"Select address  →");
        addressHint.setVisibility(validAddress?View.GONE:View.VISIBLE);
        if(loaded){summary.setText(subtotal>0?ShopMoney.rs(CheckoutPolicy.total(pickup,subtotal)):ShopMoney.rs(0));
            deliveryLabel.setText(pickup?"Free":ShopMoney.deliveryLabel(subtotal));}
        place.setText(placing?"Confirming…":pickup&&chosen==null?"Choose pickup point":!pickup&&!validAddress?"Choose delivery address":"Review order");
        place.setEnabled(loaded&&subtotal>0&&!cartDocs.isEmpty()&&!placing&&!confirming&&!completed);
    }
    private static String text(TextInputEditText field){return field.getText()==null?"":field.getText().toString().trim();}
    private boolean validate(){
        if(!pickup&&!CheckoutPolicy.validHome(address)){AppUi.message(this,"Select a delivery address first.");openAddressBook();return false;}
        if(pickup&&chosen==null){openPickup();return false;}
        nameWrap.setError(null);phoneWrap.setError(null);
        if(text(name).length()<2||text(name).length()>100){nameWrap.setError("Enter a valid recipient name");name.requestFocus();return false;}
        if(!DeliveryAddress.validPhone(text(phone))){phoneWrap.setError("Enter 11 digits starting with 03");phone.requestFocus();return false;}
        return CheckoutPolicy.validContact(text(name),text(phone));
    }
    private void review(){
        if(!currentScreen()||placing||confirming||completed||!loaded||cartDocs.isEmpty()||subtotal<=0||!validate())return;
        confirming=true;updateDelivery();
        String destination=pickup?chosen.name+"\n"+chosen.address:address.label+"\n"+address.summary();
        String message=text(name)+" · "+text(phone)+"\n\n"+(pickup?"Store pickup":"Home delivery")+"\n"+destination
            +"\n\nSubtotal: "+ShopMoney.rs(subtotal)+"\nDelivery: "+ShopMoney.rs(PickupPolicy.fee(pickup,subtotal))
            +"\nTotal: "+ShopMoney.rs(CheckoutPolicy.total(pickup,subtotal))+"\nCash on delivery";
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Confirm your order")
            .setMessage(message).setNegativeButton("Keep editing",null).setPositiveButton("Place order",(d,w)->{
                confirming=false;if(currentScreen()&&!placing&&validate())submit();
            }).create();
        dialog.setOnDismissListener(d->{confirming=false;if(!isFinishing())updateDelivery();});dialog.show();
    }
    private void setPlacing(boolean value){
        placing=value;for(int i=0;i<deliveryChoice.getChildCount();i++)deliveryChoice.getChildAt(i).setEnabled(!value);
        name.setEnabled(!value);phone.setEnabled(!value);choosePickup.setEnabled(!value);chooseAddress.setEnabled(!value);addressBar.setEnabled(!value);
        progress.setVisibility(value?View.VISIBLE:View.GONE);updateDelivery();
    }
    private static boolean sameBag(List<DocumentSnapshot> a,List<DocumentSnapshot> b){
        if(a.size()!=b.size())return false;
        Map<String,Map<String,Object>> index=new HashMap<>();for(DocumentSnapshot d:a)index.put(d.getId(),d.getData());
        for(DocumentSnapshot d:b)if(!Objects.equals(index.get(d.getId()),d.getData()))return false;
        return true;
    }
    private void submit(){
        if(!currentScreen()||placing||!loaded||!validate())return;
        final boolean storePickup=pickup;final PickupPoint selectedPickup=chosen;final DeliveryAddress selectedAddress=address;
        final String recipient=text(name),contact=text(phone),uid=owner;
        if(!CheckoutPolicy.validContact(recipient,contact)||(!storePickup&&!CheckoutPolicy.validHome(selectedAddress))||(storePickup&&selectedPickup==null))return;
        final long reviewedSubtotal=subtotal;
        final List<DocumentSnapshot> expected=new ArrayList<>(cartDocs);
        if(attemptId==null)attemptId=db.collection("orders").document().getId();
        final String orderId=attemptId;DocumentReference orderRef=db.collection("orders").document(orderId);
        setPlacing(true);
        cartRef.get(Source.SERVER).addOnCompleteListener(check->{
            if(isFinishing()||isDestroyed())return;
            if(!active){setPlacing(false);return;}
            if(!sameSession()){leaveSession();return;}
            if(!check.isSuccessful()){setPlacing(false);AppUi.message(this,"Could not verify your bag. Try again.");return;}
            List<DocumentSnapshot> latest=check.getResult().getDocuments();
            if(!sameBag(expected,latest)){setPlacing(false);applyCart(latest);AppUi.message(this,"Your bag changed. Review the updated order.");return;}
            Context context=getApplicationContext();
            db.runTransaction(tx->{
                if(!uid.equals(FirebaseAuth.getInstance().getUid()))throw AddressBookStore.failed("Session changed");
                List<Map<String,Object>> items=new ArrayList<>();long verifiedSubtotal=0;
                // Read all authoritative product and cart data before any writes.
                for(DocumentSnapshot expectedDoc:expected){
                    DocumentSnapshot current=tx.get(expectedDoc.getReference());
                    if(!current.exists()||!Objects.equals(expectedDoc.getData(),current.getData()))throw AddressBookStore.failed("Bag changed. Please review.");
                    DocumentSnapshot product=tx.get(db.collection("products").document(expectedDoc.getId()));
                    if(!product.exists())throw AddressBookStore.failed("A product is no longer available. Return to your bag.");
                    long qty=amount(current,"quantity"),price=amount(current,"price");
                    Long livePrice=CheckoutPolicy.positiveInteger(product.get("price")),stock=CheckoutPolicy.positiveInteger(product.get("stock"));
                    if(livePrice==null||stock==null||qty>stock)throw AddressBookStore.failed("Stock changed. Return to your bag and check quantities.");
                    if(livePrice!=price)throw AddressBookStore.failed("A price changed. Return to your bag and refresh the item.");
                    verifiedSubtotal=Math.addExact(verifiedSubtotal,CheckoutPolicy.lineTotal(price,qty));
                    Map<String,Object> item=new HashMap<>();item.put("productId",current.getId());item.put("title",DeliveryAddress.text(product.get("title")));
                    item.put("price",price);item.put("quantity",qty);items.add(item);
                }
                if(items.isEmpty()||verifiedSubtotal!=reviewedSubtotal)throw AddressBookStore.failed("Bag total changed. Review again.");
                Map<String,Object> order=new HashMap<>();
                if(storePickup){
                    PickupPoint point=PickupPoint.from(tx.get(db.collection("pickupPoints").document(selectedPickup.id)));
                    if(point==null)throw AddressBookStore.failed("Pickup point unavailable. Choose another.");
                    if(!point.name.equals(selectedPickup.name)||!point.address.equals(selectedPickup.address)||point.lat!=selectedPickup.lat||point.lng!=selectedPickup.lng)
                        throw AddressBookStore.failed("Pickup point changed. Choose it again.");
                    Map<String,Object> stored=new HashMap<>();stored.put("id",point.id);stored.put("name",point.name);stored.put("address",point.address);
                    stored.put("location",new GeoPoint(point.lat,point.lng));stored.put("customerName",recipient);stored.put("customerPhone",contact);
                    order.put("pickupPoint",stored);
                }else{
                    // Address must still exist in this user's profile at commit time, and match the reviewed snapshot.
                    DocumentSnapshot profile=tx.get(db.collection("users").document(uid));
                    DeliveryAddress live=AddressBookData.resolve(profile.getData(),selectedAddress.id);
                    if(live==null||!selectedAddress.sameSnapshot(live))throw AddressBookStore.failed("Your saved address changed. Select it again.");
                    Map<String,Object> shipping=new HashMap<>();shipping.put("name",recipient);shipping.put("phone",contact);
                    shipping.put("addressId",live.id);shipping.put("label",live.label);shipping.put("street",live.street);shipping.put("city",live.city);
                    shipping.put("landmark",live.landmark);shipping.put("mapConfirmed",live.mapConfirmed);
                    if(live.mapConfirmed)shipping.put("location",new GeoPoint(live.lat,live.lng));
                    order.put("address",shipping);
                }
                order.put("userId",uid);order.put("items",items);order.put("subtotal",verifiedSubtotal);
                order.put("deliveryFee",PickupPolicy.fee(storePickup,verifiedSubtotal));order.put("total",CheckoutPolicy.total(storePickup,verifiedSubtotal));
                order.put("deliveryType",storePickup?"pickup":"home");order.put("paymentMethod","COD");order.put("status","placed");order.put("createdAt",FieldValue.serverTimestamp());
                tx.set(orderRef,order);for(DocumentSnapshot doc:expected)tx.delete(doc.getReference());
                return null;
            }).addOnSuccessListener(unused->OrderNotifier.show(context,uid,orderId,storePickup?selectedPickup.name:null))
              .addOnSuccessListener(unused->{
                  if(isFinishing()||isDestroyed())return;
                  if(sameSession()){confirmedId=orderId;placing=false;if(active)completeOrder(orderId);}else if(active)leaveSession();
              })
              .addOnFailureListener(error->{
                  if(isFinishing()||isDestroyed())return;
                  if(!active){setPlacing(false);return;}
                  if(!sameSession()){leaveSession();return;}
                  orderRef.get(Source.SERVER).addOnCompleteListener(existing->{
                      if(isFinishing()||isDestroyed())return;
                      if(!active){setPlacing(false);return;}
                      if(!sameSession()){leaveSession();return;}
                      if(existing.isSuccessful()&&existing.getResult().exists()&&uid.equals(existing.getResult().getString("userId"))){completeOrder(orderId);return;}
                      setPlacing(false);
                      String message=error instanceof FirebaseFirestoreException&&((FirebaseFirestoreException)error).getCode()==FirebaseFirestoreException.Code.FAILED_PRECONDITION
                          ?error.getMessage():"Order not confirmed. Check your connection and retry.";
                      AppUi.message(this,message);refreshCart();
                  });
              });
        });
    }
    private void completeOrder(String id){
        if(isFinishing()||completed)return;
        completed=true;confirmedId=null;setPlacing(false);
        new MaterialAlertDialogBuilder(this).setTitle("Order placed")
            .setMessage("Your order has been confirmed. Track it in Orders.\n\nOrder ID: "+id)
            .setCancelable(false).setPositiveButton("View orders",(d,w)->{
                Intent intent=new Intent(this,ProductListActivity.class).putExtra("openOrders",true);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(intent);finish();
            }).show();
    }
}
