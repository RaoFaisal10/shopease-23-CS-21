package pk.edu.nfciet.shopease;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.EditText;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.*;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.auth.FirebaseAuth;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen pin picker. Coordinates are authoritative; English geocoding is best effort. */
public final class AddressMapActivity extends AppCompatActivity {
    private String owner,street="",city="";
    private boolean active,hasPin,looking;
    private double lat,lng;
    private int generation;
    private StoreMap map;
    private TextView status,pin;
    private EditText search;
    private View confirm,location;
    private CancellationTokenSource locationRequest;
    private FirebaseAuth.AuthStateListener authListener;
    private final ExecutorService legacyGeocoder=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> permissions=registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),r->{
        if(!live())return;if(hasLocation())locate();else status.setText("Location permission denied. Search or tap the map instead.");
    });
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);AppUi.lightBars(this);
        owner=AddressBookStore.uid();if(owner==null||(saved!=null&&!owner.equals(saved.getString("owner")))){finish();return;}
        setContentView(R.layout.activity_address_map);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);toolbar.setNavigationIcon(R.drawable.ic_arrow_back);toolbar.setNavigationOnClickListener(v->finish());
        status=findViewById(R.id.addressMapStatus);pin=findViewById(R.id.addressPinStatus);search=findViewById(R.id.mapSearchInput);
        confirm=findViewById(R.id.confirmLocation);location=findViewById(R.id.useCurrentLocation);
        Bundle initial=saved==null?getIntent().getExtras():saved;
        if(initial!=null&&initial.getBoolean("hasPin")){
            lat=initial.getDouble("lat",Double.NaN);lng=initial.getDouble("lng",Double.NaN);hasPin=PickupPolicy.validCoordinates(lat,lng);
            street=DeliveryAddress.text(initial.getString("street"));city=DeliveryAddress.text(initial.getString("city"));
        }
        confirm.setOnClickListener(v->{if(live()&&hasPin&&!looking){
            setResult(RESULT_OK,new Intent().putExtra("lat",lat).putExtra("lng",lng).putExtra("street",street).putExtra("city",city));finish();
        }});
        location.setOnClickListener(v->{if(hasLocation())locate();else permissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION});});
        findViewById(R.id.mapSearchButton).setOnClickListener(v->search());
        search.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        map=new StoreMap(this,findViewById(R.id.addressMap),findViewById(R.id.mapProvider),findViewById(R.id.mapAttribution),true,
            saved==null||saved.getBoolean("google",true),new StoreMap.Events(){
                public void ready(){if(isFinishing()||isDestroyed())return;if(hasPin){map.showPin(lat,lng);map.center(lat,lng,16);}}
                public void choose(double a,double b){if(live())choosePin(a,b,false);}
                public void selectPickup(PickupPoint p){}
            });
        updatePin();
    }
    private boolean live(){return active&&AddressBookStore.owns(owner)&&!isFinishing()&&!isDestroyed();}
    private void updatePin(){
        confirm.setEnabled(hasPin&&!looking);
        if(!hasPin){pin.setText("Tap the map to place a pin");return;}
        String coordinates=String.format(Locale.ENGLISH,"%.6f, %.6f",lat,lng);
        pin.setText(street.isEmpty()?coordinates:street+"\n"+coordinates);
        status.setText(looking?"Looking up the street and city…":street.isEmpty()||city.isEmpty()?"Pin selected. Complete any missing address fields after confirming.":"Check the suggested address and house/flat number after confirming.");
    }
    private void cancelLocation(){if(locationRequest!=null){locationRequest.cancel();locationRequest=null;}if(location!=null)location.setEnabled(true);}
    private void choosePin(double a,double b,boolean center){
        if(!PickupPolicy.validCoordinates(a,b))return;
        cancelLocation();hasPin=true;lat=a;lng=b;street="";city="";looking=true;map.showPin(a,b);
        if(center)map.center(a,b,16);updatePin();
        lookup(false,"",a,b);
    }
    private boolean hasLocation(){return ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private void locate(){
        if(!live()||!hasLocation())return;
        cancelLocation();generation++;looking=false;updatePin();
        CancellationTokenSource token=new CancellationTokenSource();locationRequest=token;location.setEnabled(false);
        status.setText("Finding your location…");
        try{
            CurrentLocationRequest opts=new CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY).setMaxUpdateAgeMillis(15000).setDurationMillis(15000).build();
            LocationServices.getFusedLocationProviderClient(this).getCurrentLocation(opts,token.getToken()).addOnCompleteListener(this,t->{
                if(!live()||locationRequest!=token)return;locationRequest=null;location.setEnabled(true);
                if(!t.isSuccessful()||t.getResult()==null){status.setText("Location unavailable. Enable location services or select a point manually.");return;}
                choosePin(t.getResult().getLatitude(),t.getResult().getLongitude(),true);
            });
        }catch(RuntimeException e){cancelLocation();status.setText("Location unavailable. Select a point manually.");}
    }
    private void search(){
        if(!live())return;String q=search.getText().toString().trim();if(q.length()<2){status.setText("Enter a city, street or area.");return;}
        cancelLocation();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        looking=true;confirm.setEnabled(false);status.setText("Searching for location…");lookup(true,q,0,0);
    }
    private void lookup(boolean forward,String q,double a,double b){
        int token=++generation;
        // Always allow recovery if a device geocoder is absent or stalls.
        confirm.postDelayed(()->{if(live()&&generation==token&&looking){generation++;looking=false;updatePin();status.setText("Address lookup timed out. Tap again or confirm the pin and type missing fields.");}},12000);
        try{
            if(!Geocoder.isPresent()){deliver(token,forward,null);return;}
            Geocoder g=new Geocoder(getApplicationContext(),Locale.ENGLISH);
            if(Build.VERSION.SDK_INT>=33){
                Geocoder.GeocodeListener callback=new Geocoder.GeocodeListener(){
                    @Override public void onGeocode(List<Address> results){deliver(token,forward,results);}
                    @Override public void onError(String error){deliver(token,forward,null);}
                };
                if(forward)g.getFromLocationName(q,1,callback);else g.getFromLocation(a,b,1,callback);
            }else legacyGeocoder.execute(()->deliver(token,forward,legacyLookup(g,forward,q,a,b)));
        }catch(RuntimeException e){deliver(token,forward,null);}
    }
    @SuppressWarnings("deprecation") // Legacy geocoder only on Android 26–32.
    private static List<Address> legacyLookup(Geocoder g,boolean forward,String q,double a,double b){
        try{return forward?g.getFromLocationName(q,1):g.getFromLocation(a,b,1);}catch(Exception e){return null;}
    }
    private void deliver(int token,boolean forward,List<Address> results){
        runOnUiThread(()->{
            if(!live()||token!=generation)return;looking=false;
            Address found=results==null||results.isEmpty()?null:results.get(0);
            if(forward){
                if(found!=null&&found.hasLatitude()&&found.hasLongitude()&&PickupPolicy.validCoordinates(found.getLatitude(),found.getLongitude())){
                    hasPin=true;lat=found.getLatitude();lng=found.getLongitude();map.showPin(lat,lng);map.center(lat,lng,16);
                }else{updatePin();status.setText("No matching location. Try a more specific search or pan and tap the map.");return;}
            }
            street=found==null||found.getMaxAddressLineIndex()<0?"":DeliveryAddress.text(found.getAddressLine(0));
            city=found==null?"":DeliveryAddress.text(found.getLocality());
            if(city.isEmpty()&&found!=null)city=DeliveryAddress.text(found.getSubAdminArea());
            updatePin();
        });
    }
    @Override protected void onStart(){super.onStart();active=true;if(!AddressBookStore.owns(owner)){finish();return;}if(map!=null)map.start();authListener=a->{if(!AddressBookStore.owns(owner))finish();};FirebaseAuth.getInstance().addAuthStateListener(authListener);}
    @Override protected void onResume(){super.onResume();if(map!=null)map.resume();}
    @Override protected void onPause(){if(map!=null)map.pause();super.onPause();}
    @Override protected void onStop(){active=false;generation++;looking=false;cancelLocation();if(map!=null)map.stop();if(authListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(authListener);super.onStop();}
    @Override protected void onRestart(){super.onRestart();updatePin();}
    @Override protected void onDestroy(){generation++;legacyGeocoder.shutdownNow();if(map!=null)map.destroy();super.onDestroy();}
    @Override public void onLowMemory(){super.onLowMemory();if(map!=null)map.lowMemory();}
    @Override protected void onSaveInstanceState(Bundle b){b.putString("owner",owner);b.putBoolean("hasPin",hasPin);b.putDouble("lat",lat);b.putDouble("lng",lng);b.putString("street",street);b.putString("city",city);b.putBoolean("google",map!=null&&map.isGoogle());super.onSaveInstanceState(b);}
}
