package pk.edu.nfciet.shopease;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.content.Intent;
import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.List;

public final class PickupActivity extends AppCompatActivity implements PickupAdapter.Actions {
    private final List<PickupPoint> points=new ArrayList<>();
    private String uid;
    private PickupAdapter adapter;
    private TextView status;
    private View retry;
    private int request;
    private StoreMap map;
    private Location lastFix;
    private CancellationTokenSource locationRequest;
    private TextView locationStatus;
    private View nearestButton;
    private EditText search;
    private final ActivityResultLauncher<String[]> permissions=registerForActivityResult(
        new ActivityResultContracts.RequestMultiplePermissions(), result->{
            if(!alive())return;
            if(hasLocationPermission()) findLocation();
            else locationMessage("Location permission denied. You can still choose a point manually.");
        });
    private TextView mapStatus;
    private FirebaseAuth.AuthStateListener listener;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state); AppUi.lightBars(this);
        uid=FirebaseAuth.getInstance().getUid();
        if(uid==null||(state!=null&&!uid.equals(state.getString("owner")))){finish();return;}
        if(state!=null&&state.getBoolean("hadFix")&&hasLocationPermission()){
            double a=state.getDouble("fixLat"),b=state.getDouble("fixLng");if(PickupPolicy.validCoordinates(a,b)){lastFix=new Location("saved-session-fix");lastFix.setLatitude(a);lastFix.setLongitude(b);if(state.getBoolean("hadAccuracy"))lastFix.setAccuracy(state.getFloat("accuracy"));}
        }
        setContentView(R.layout.activity_pickup);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back); toolbar.setNavigationOnClickListener(v->finish());
        status=findViewById(R.id.pickupStatus); retry=findViewById(R.id.pickupRetry);
        RecyclerView list=findViewById(R.id.pickupList);list.setLayoutManager(new LinearLayoutManager(this));
        adapter=new PickupAdapter(this);list.setAdapter(adapter);
        retry.setOnClickListener(v->load());
        listener=auth->{if(!sameSession())finish();}; FirebaseAuth.getInstance().addAuthStateListener(listener);
        locationStatus=findViewById(R.id.locationStatus);
        nearestButton=findViewById(R.id.findNearest);
        nearestButton.setOnClickListener(v->{
            if(!hasLocationPermission())permissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION});
            else findLocation();
        });
        search=findViewById(R.id.pickupSearch);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){refreshList();}
            public void afterTextChanged(Editable e){}
        });
        setupMap(state);
        load();
    }
    private void setupMap(Bundle state){
        mapStatus=findViewById(R.id.mapStatus);
        if(getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            View container=findViewById(R.id.pickupMap);
            android.view.ViewGroup.LayoutParams lp=container.getLayoutParams();
            lp.height=(int)(128*getResources().getDisplayMetrics().density);container.setLayoutParams(lp);
        }
        map=new StoreMap(this,findViewById(R.id.pickupMap),findViewById(R.id.mapProvider),findViewById(R.id.mapAttribution),false,
            state==null||state.getBoolean("google",true),new StoreMap.Events(){
                public void ready(){if(!alive())return;mapStatus.setText("Tap a marker, then its information bubble to select.");renderMarkers();fitMap();}
                public void choose(double lat,double lng){}
                public void selectPickup(PickupPoint p){select(p);}
            });
    }
    private boolean hasLocationPermission(){
        return ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            ||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void locationMessage(String message){
        locationStatus.setVisibility(View.VISIBLE); locationStatus.setText(message); nearestButton.setEnabled(true);
    }
    private void findLocation(){
        if(!alive()||!hasLocationPermission())return;
        if(locationRequest!=null)locationRequest.cancel();
        CancellationTokenSource token=new CancellationTokenSource();locationRequest=token;
        locationMessage("Finding your location…");nearestButton.setEnabled(false);
        try{
            CurrentLocationRequest query=new CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY).setMaxUpdateAgeMillis(30000L).setDurationMillis(15000L).build();
            LocationServices.getFusedLocationProviderClient(this).getCurrentLocation(query,token.getToken())
                .addOnSuccessListener(location->{
                    if(!alive()||locationRequest!=token)return;
                    if(location==null){locationRequest=null;locationMessage("Location unavailable. Enable location services or choose manually.");return;}
                    locationRequest=null;lastFix=location; showNearest();
                }).addOnFailureListener(error->{
                    if(alive()&&locationRequest==token){locationRequest=null;locationMessage("Could not find your location. Choose manually or retry.");}
                });
        }catch(RuntimeException e){locationRequest=null;locationMessage("Location unavailable. Choose manually or retry.");}
    }
    private void showNearest(){
        if(lastFix==null)return;
        for(PickupPoint p:points){
            float[] result=new float[1];
            Location.distanceBetween(lastFix.getLatitude(),lastFix.getLongitude(),p.lat,p.lng,result);
            p.distance=result[0];
        }
        points.sort((a,b)->{int c=Float.compare(a.distance,b.distance);return c==0?a.name.compareToIgnoreCase(b.name):c;});
        refreshPoints();
        if(points.isEmpty()){locationMessage("Location found; no pickup points available.");fitMap();return;}
        PickupPoint nearest=points.get(0);
        locationMessage(String.format(java.util.Locale.ENGLISH,"Nearest: %s · %.2f km (straight-line) %s",nearest.name,nearest.distance/1000f,lastFix.hasAccuracy()?String.format(java.util.Locale.ENGLISH," · accuracy ±%.0f m",lastFix.getAccuracy()):""));
        fitMap();
    }
    private void renderMarkers(){if(map!=null)map.pickups(points,lastFix);}
    private void fitMap(){if(map!=null)map.fit(lastFix==null||points.isEmpty()?points:java.util.Collections.singletonList(points.get(0)),lastFix);}
    private boolean sameSession(){return uid!=null&&uid.equals(FirebaseAuth.getInstance().getUid());}
    private boolean alive(){return sameSession()&&!isFinishing()&&!isDestroyed();}
    private void load(){
        int token=++request; status.setText("Loading pickup points…");retry.setVisibility(View.GONE);
        FirebaseFirestore.getInstance().collection("pickupPoints").get(Source.SERVER)
            .addOnSuccessListener(snap->{
                if(!alive()||token!=request)return;
                points.clear();for(var doc:snap.getDocuments()){PickupPoint p=PickupPoint.from(doc);if(p!=null)points.add(p);}
                points.sort((a,b)->a.name.compareToIgnoreCase(b.name));
                if(lastFix!=null)showNearest();else{refreshPoints();fitMap();}
                if(points.isEmpty())retry.setVisibility(View.VISIBLE);
            }).addOnFailureListener(error->{
                if(!alive()||token!=request)return;
                status.setText("Could not load pickup points. Check your connection and retry.");retry.setVisibility(View.VISIBLE);
            });
    }
    private void refreshPoints(){renderMarkers();refreshList();}
    private void refreshList(){
        String query=search==null?"":search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        List<PickupPoint> visible=new ArrayList<>();
        for(PickupPoint point:points)if((point.name+" "+point.address).toLowerCase(java.util.Locale.ROOT).contains(query))visible.add(point);
        adapter.nearestId=points.isEmpty()||points.get(0).distance<0?null:points.get(0).id;
        adapter.submit(visible);
        status.setText(points.isEmpty()?"No pickup points available":visible.isEmpty()?"No matching pickup points":visible.size()+" pickup points");
    }
    @Override public void select(PickupPoint point){
        if(!alive())return;
        Intent result=new Intent().putExtra("id",point.id).putExtra("name",point.name).putExtra("address",point.address)
            .putExtra("lat",point.lat).putExtra("lng",point.lng);
        setResult(RESULT_OK,result);finish();
    }
    @Override public void directions(PickupPoint point){PickupDirections.open(this,point.lat,point.lng,point.name);}
    @Override protected void onStart(){super.onStart();if(map!=null){map.start();renderMarkers();}}
    @Override protected void onResume(){super.onResume();if(map!=null)map.resume();}
    @Override protected void onPause(){if(map!=null)map.pause();super.onPause();}
    @Override protected void onStop(){if(locationRequest!=null){locationRequest.cancel();locationRequest=null;if(nearestButton!=null)locationMessage("Location request paused. Tap Find nearest to retry.");}if(map!=null)map.stop();super.onStop();}
    @Override public void onLowMemory(){super.onLowMemory();if(map!=null)map.lowMemory();}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("owner",uid);state.putBoolean("google",map!=null&&map.isGoogle());state.putBoolean("hadFix",lastFix!=null);if(lastFix!=null){state.putDouble("fixLat",lastFix.getLatitude());state.putDouble("fixLng",lastFix.getLongitude());state.putBoolean("hadAccuracy",lastFix.hasAccuracy());state.putFloat("accuracy",lastFix.getAccuracy());}super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){request++;if(listener!=null)FirebaseAuth.getInstance().removeAuthStateListener(listener);if(map!=null)map.destroy();super.onDestroy();}
}
