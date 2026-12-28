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
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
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
    private GoogleMap map;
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
        if(uid==null){finish();return;}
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
            public void onTextChanged(CharSequence s,int start,int before,int count){refreshPoints();}
            public void afterTextChanged(Editable e){}
        });
        setupMap();
        load();
    }
    private void setupMap(){
        mapStatus=findViewById(R.id.mapStatus);
        if(getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            View container=findViewById(R.id.pickupMap);
            android.view.ViewGroup.LayoutParams lp=container.getLayoutParams();
            lp.height=(int)(128*getResources().getDisplayMetrics().density);container.setLayoutParams(lp);
        }
        if(!BuildConfig.MAPS_CONFIGURED){
            findViewById(R.id.pickupMap).setVisibility(View.GONE);
            mapStatus.setText("Map unavailable — choose a pickup point from the list.");
            return;
        }
        SupportMapFragment fragment=(SupportMapFragment)getSupportFragmentManager().findFragmentById(R.id.pickupMap);
        if(fragment==null){
            fragment=SupportMapFragment.newInstance();
            getSupportFragmentManager().beginTransaction().replace(R.id.pickupMap,fragment).commitNow();
        }
        fragment.getMapAsync(ready->{
            if(!alive()) return;
            map=ready;
            boolean dark=(getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
            if(dark)map.setMapStyle(new com.google.android.gms.maps.model.MapStyleOptions(
                "[{\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#192638\"}]},{\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#b4c0d2\"}]},{\"elementType\":\"labels.text.stroke\",\"stylers\":[{\"color\":\"#101827\"}]},{\"featureType\":\"road\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#46576d\"}]},{\"featureType\":\"water\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#14223d\"}]}]"));
            if(lastFix!=null)enableBlueDot(); map.getUiSettings().setZoomControlsEnabled(true);
            map.getUiSettings().setMapToolbarEnabled(false);
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(31.4187,73.0791),12f));
            mapStatus.setText("Tap a marker to view the pickup point.");
            map.setOnInfoWindowClickListener(marker->{if(marker.getTag() instanceof PickupPoint)select((PickupPoint)marker.getTag());});
            if(lastFix!=null)showNearest();else renderMarkers();
        });
    }
    private boolean hasLocationPermission(){
        return ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            ||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void locationMessage(String message){
        locationStatus.setVisibility(View.VISIBLE); locationStatus.setText(message); nearestButton.setEnabled(true);
    }
    private void enableBlueDot(){
        if(map!=null&&hasLocationPermission())try{map.setMyLocationEnabled(true);map.getUiSettings().setMyLocationButtonEnabled(false);}catch(SecurityException ignored){}
    }
    private void findLocation(){
        if(!alive()||!hasLocationPermission())return;
        enableBlueDot();
        if(locationRequest!=null)locationRequest.cancel();
        CancellationTokenSource token=new CancellationTokenSource();locationRequest=token;
        locationMessage("Finding your location…");nearestButton.setEnabled(false);
        try{
            CurrentLocationRequest query=new CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY).setMaxUpdateAgeMillis(30000L).setDurationMillis(15000L).build();
            LocationServices.getFusedLocationProviderClient(this).getCurrentLocation(query,token.getToken())
                .addOnSuccessListener(location->{
                    if(!alive()||locationRequest!=token)return;
                    if(location==null){locationMessage("Location unavailable. Enable location services or choose manually.");return;}
                    lastFix=location; showNearest();
                }).addOnFailureListener(error->{
                    if(alive()&&locationRequest==token)locationMessage("Could not find your location. Choose manually or retry.");
                });
        }catch(SecurityException e){locationMessage("Location permission is unavailable. Choose manually.");}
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
        if(points.isEmpty()){locationMessage("Location found; no pickup points available.");return;}
        PickupPoint nearest=points.get(0);
        locationMessage(String.format(java.util.Locale.ENGLISH,"Nearest: %s · %.2f km (straight-line)",nearest.name,nearest.distance/1000f));
        if(map!=null){
            LatLngBounds bounds=new LatLngBounds.Builder()
                .include(new LatLng(lastFix.getLatitude(),lastFix.getLongitude()))
                .include(new LatLng(nearest.lat,nearest.lng)).build();
            findViewById(R.id.pickupMap).post(()->{if(alive()&&map!=null)try{map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds,48));}catch(IllegalStateException ignored){}});
        }
    }
    private void renderMarkers(){
        if(map==null)return;
        map.clear();
        LatLngBounds.Builder bounds=new LatLngBounds.Builder();
        for(PickupPoint p:points){
            LatLng pos=new LatLng(p.lat,p.lng); bounds.include(pos);
            Marker marker=map.addMarker(new MarkerOptions().position(pos).title(p.name).snippet(p.address)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)));
            if(marker!=null)marker.setTag(p);
        }
        if(lastFix!=null) return;
        if(points.size()==1)map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(points.get(0).lat,points.get(0).lng),15f));
        else if(points.size()>1){
            LatLngBounds area=bounds.build();
            findViewById(R.id.pickupMap).post(()->{
                if(alive()&&map!=null)try{map.animateCamera(CameraUpdateFactory.newLatLngBounds(area,48));}catch(IllegalStateException ignored){}
            });
        }
    }
    private boolean sameSession(){return uid!=null&&uid.equals(FirebaseAuth.getInstance().getUid());}
    private boolean alive(){return sameSession()&&!isFinishing()&&!isDestroyed();}
    private void load(){
        int token=++request; status.setText("Loading pickup points…");retry.setVisibility(View.GONE);
        FirebaseFirestore.getInstance().collection("pickupPoints").get(Source.SERVER)
            .addOnSuccessListener(snap->{
                if(!alive()||token!=request)return;
                points.clear();for(var doc:snap.getDocuments()){PickupPoint p=PickupPoint.from(doc);if(p!=null)points.add(p);}
                points.sort((a,b)->a.name.compareToIgnoreCase(b.name));
                if(lastFix!=null)showNearest();else refreshPoints();
                if(points.isEmpty())retry.setVisibility(View.VISIBLE);
            }).addOnFailureListener(error->{
                if(!alive()||token!=request)return;
                status.setText("Could not load pickup points. Check your connection and retry.");retry.setVisibility(View.VISIBLE);
            });
    }
    private void refreshPoints(){
        renderMarkers();
        String query=search==null?"":search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        List<PickupPoint> visible=new ArrayList<>();
        for(PickupPoint point:points)if(point.name.toLowerCase(java.util.Locale.ROOT).contains(query))visible.add(point);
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
    @Override protected void onStart(){super.onStart();if(lastFix!=null)enableBlueDot();}
    @Override protected void onStop(){if(locationRequest!=null){locationRequest.cancel();locationRequest=null;if(nearestButton!=null&&lastFix==null)locationMessage("Location request paused. Tap Find nearest to retry.");} if(map!=null)try{map.setMyLocationEnabled(false);}catch(SecurityException ignored){}super.onStop();}
    @Override protected void onDestroy(){request++;if(listener!=null)FirebaseAuth.getInstance().removeAuthStateListener(listener);super.onDestroy();}
}
