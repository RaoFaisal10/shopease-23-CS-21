package pk.edu.nfciet.shopease;

import android.os.Bundle;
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
        load();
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
        adapter.submit(points);status.setText(points.isEmpty()?"No pickup points available":points.size()+" pickup points");
    }
    @Override public void select(PickupPoint point){AppUi.message(this,point.name+" · "+point.address);}
    @Override public void directions(PickupPoint point){}
    @Override protected void onDestroy(){request++;if(listener!=null)FirebaseAuth.getInstance().removeAuthStateListener(listener);super.onDestroy();}
}
