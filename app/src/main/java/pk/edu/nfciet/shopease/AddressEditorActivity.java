package pk.edu.nfciet.shopease;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import java.util.Locale;
import java.util.UUID;

/** One private saved-address form shared by Profile and checkout. */
public final class AddressEditorActivity extends AppCompatActivity {
    private String owner,id;
    private boolean replacingLegacy,saving,hasPin;
    private double lat,lng;
    private TextView pinStatus,mapStatus;
    private View choose,manual,save,progress;
    private TextInputEditText label,street,city,landmark;
    private TextInputLayout labelWrap,streetWrap,cityWrap;
    private CheckBox makeDefault;
    private FirebaseAuth.AuthStateListener authListener;
    private final ActivityResultLauncher<Intent> pickLocation=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
        if(!live()||saving||result.getResultCode()!=RESULT_OK||result.getData()==null)return;
        Intent data=result.getData();double a=data.getDoubleExtra("lat",Double.NaN),b=data.getDoubleExtra("lng",Double.NaN);
        if(!PickupPolicy.validCoordinates(a,b))return;
        boolean moved=AddressPinPolicy.moved(hasPin,lat,lng,a,b);
        hasPin=true;lat=a;lng=b;
        // A new pin must never keep an old street/city that belongs to another location.
        String line=DeliveryAddress.text(data.getStringExtra("street")),locality=DeliveryAddress.text(data.getStringExtra("city"));
        street.setText(AddressPinPolicy.field(moved,text(street),line));
        city.setText(AddressPinPolicy.field(moved,text(city),locality));
        if(moved)landmark.setText("");
        streetWrap.setError(null);cityWrap.setError(null);
        refreshPin();
        mapStatus.setText(line.isEmpty()||locality.isEmpty()?"Location selected. Complete any missing street and city details.":"Address filled from the map. Verify the house/flat, street and city.");
    });
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);AppUi.lightBars(this);owner=AddressBookStore.uid();
        if(owner==null||(state!=null&&!owner.equals(state.getString("owner")))){finish();return;}
        setContentView(R.layout.activity_address_editor);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);toolbar.setNavigationIcon(R.drawable.ic_arrow_back);toolbar.setNavigationOnClickListener(v->{if(!saving)finish();});
        pinStatus=findViewById(R.id.addressPinStatus);mapStatus=findViewById(R.id.addressMapStatus);
        choose=findViewById(R.id.chooseAddressMap);manual=findViewById(R.id.manualAddress);
        save=findViewById(R.id.confirmAddress);progress=findViewById(R.id.addressSaveProgress);
        label=findViewById(R.id.addressLabelInput);street=findViewById(R.id.addressStreetInput);city=findViewById(R.id.addressCityInput);landmark=findViewById(R.id.addressLandmarkInput);
        labelWrap=findViewById(R.id.addressLabelWrap);streetWrap=findViewById(R.id.addressStreetWrap);cityWrap=findViewById(R.id.addressCityWrap);
        makeDefault=findViewById(R.id.makeDefaultAddress);
        DeliveryAddress old=AddressTransfer.get(getIntent());
        replacingLegacy=old!=null&&DeliveryAddress.LEGACY_ID.equals(old.id);
        id=old==null||replacingLegacy?UUID.randomUUID().toString():old.id;
        label.setText(old==null?"Home":old.label);street.setText(old==null?"":old.street);city.setText(old==null?"":old.city);landmark.setText(old==null?"":old.landmark);
        if(old!=null){toolbar.setTitle("Edit delivery address");if(old.mapConfirmed){hasPin=true;lat=old.lat;lng=old.lng;}}
        if(state!=null){id=state.getString("addressId",id);replacingLegacy=state.getBoolean("replacingLegacy");hasPin=state.getBoolean("hasPin");lat=state.getDouble("lat");lng=state.getDouble("lng");}
        choose.setOnClickListener(v->{if(live()&&!saving)pickLocation.launch(new Intent(this,AddressMapActivity.class)
            .putExtra("hasPin",hasPin).putExtra("lat",lat).putExtra("lng",lng).putExtra("street",text(street)).putExtra("city",text(city)));});
        manual.setOnClickListener(v->{if(!saving)new MaterialAlertDialogBuilder(this).setTitle("Remove map pin?")
            .setMessage("Keep your typed address. No map coordinates will be saved.").setNegativeButton("Cancel",null)
            .setPositiveButton("Use manual address",(d,w)->{hasPin=false;refreshPin();}).show();});
        save.setOnClickListener(v->confirm());refreshPin();
    }
    private boolean live(){return AddressBookStore.owns(owner)&&!isFinishing()&&!isDestroyed();}
    private void refreshPin(){
        manual.setVisibility(hasPin?View.VISIBLE:View.GONE);
        ((TextView)choose).setText(hasPin?"Change location on map":"Choose location on map");
        pinStatus.setText(hasPin?String.format(Locale.ENGLISH,"Map pin confirmed · %.6f, %.6f",lat,lng):"Manual address · full street and city required");
        mapStatus.setText(hasPin?"Verify the delivery details below.":"Choose a map location to fill the fields, or enter your address manually.");
    }
    private static String text(TextInputEditText f){return f.getText()==null?"":f.getText().toString().trim();}
    private void setSaving(boolean value){saving=value;save.setEnabled(!value);choose.setEnabled(!value);manual.setEnabled(!value);label.setEnabled(!value);street.setEnabled(!value);city.setEnabled(!value);landmark.setEnabled(!value);makeDefault.setEnabled(!value);progress.setVisibility(value?View.VISIBLE:View.GONE);}
    private void confirm(){
        if(!live()||saving)return;
        labelWrap.setError(null);streetWrap.setError(null);cityWrap.setError(null);
        if(text(label).isEmpty()){labelWrap.setError("Enter an address label");return;}
        if(text(street).length()<5){streetWrap.setError("Enter the full house/flat, street and area");street.requestFocus();return;}
        if(text(city).length()<2){cityWrap.setError("Enter your city");city.requestFocus();return;}
        DeliveryAddress address=new DeliveryAddress(id,text(label),text(street),text(city),text(landmark),hasPin?lat:null,hasPin?lng:null,hasPin);
        if(!address.valid()){AppUi.message(this,"Please check the address details.");return;}
        setSaving(true);
        try{AddressBookStore.save(owner,address,makeDefault.isChecked(),replacingLegacy).addOnCompleteListener(t->{
            if(!live())return;setSaving(false);
            if(!t.isSuccessful()){AppUi.message(this,"Could not save your address. Make sure you're online and try again.");return;}
            setResult(RESULT_OK,AddressTransfer.put(new Intent(),address));finish();
        });}catch(RuntimeException e){setSaving(false);AppUi.message(this,"Address could not be saved.");}
    }
    @Override protected void onStart(){super.onStart();if(!AddressBookStore.owns(owner)){finish();return;}authListener=a->{if(!AddressBookStore.owns(owner))finish();};FirebaseAuth.getInstance().addAuthStateListener(authListener);}
    @Override protected void onStop(){if(authListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(authListener);authListener=null;super.onStop();}
    @Override protected void onSaveInstanceState(Bundle b){b.putString("owner",owner);b.putString("addressId",id);b.putBoolean("replacingLegacy",replacingLegacy);b.putBoolean("hasPin",hasPin);b.putDouble("lat",lat);b.putDouble("lng",lng);super.onSaveInstanceState(b);}
}
