package pk.edu.nfciet.shopease;

import android.os.Bundle;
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
        setupMap();
        load();
    }
    private void setupMap(){
        mapStatus=findViewById(R.id.mapStatus);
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
            map=ready; map.getUiSettings().setZoomControlsEnabled(true);
            map.getUiSettings().setMapToolbarEnabled(false);
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(31.4187,73.0791),12f));
            mapStatus.setText("Tap a marker to view the pickup point.");
            map.setOnInfoWindowClickListener(marker->{if(marker.getTag() instanceof PickupPoint)select((PickupPoint)marker.getTag());});
            renderMarkers();
        });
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
                refreshPoints();
                if(points.isEmpty())retry.setVisibility(View.VISIBLE);
            }).addOnFailureListener(error->{
                if(!alive()||token!=request)return;
                status.setText("Could not load pickup points. Check your connection and retry.");retry.setVisibility(View.VISIBLE);
            });
    }
    private void refreshPoints(){
        renderMarkers();adapter.submit(points);status.setText(points.isEmpty()?"No pickup points available":points.size()+" pickup points");
    }
    @Override public void select(PickupPoint point){AppUi.message(this,point.name+" · "+point.address);}
    @Override public void directions(PickupPoint point){}
    @Override protected void onDestroy(){request++;if(listener!=null)FirebaseAuth.getInstance().removeAuthStateListener(listener);super.onDestroy();}
}
