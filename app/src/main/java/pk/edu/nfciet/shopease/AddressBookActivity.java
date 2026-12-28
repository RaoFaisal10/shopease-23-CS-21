package pk.edu.nfciet.shopease;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.android.gms.tasks.Task;

/** Shared saved-address screen for Profile and Checkout, scoped to one authenticated user. */
public final class AddressBookActivity extends AppCompatActivity {
    static final String CHOOSE="chooseForCheckout";
    private String owner;
    private boolean choose,busy,active;
    private int ticket;
    private TextView status;
    private View progress,retry,add;
    private LinearLayout rows;
    private FirebaseAuth.AuthStateListener authListener;
    private final ActivityResultLauncher<Intent> editor=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
        if(result.getResultCode()!=RESULT_OK||!AddressBookStore.owns(owner))return;
        DeliveryAddress chosen=AddressTransfer.get(result.getData());
        if(choose&&chosen!=null){returnAddress(chosen);return;}
        if(active)load();
    });
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);AppUi.lightBars(this);
        owner=AddressBookStore.uid();
        if(owner==null||(state!=null&&!owner.equals(state.getString("owner")))){finish();return;}
        choose=getIntent().getBooleanExtra(CHOOSE,false);
        setContentView(R.layout.activity_address_book);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);toolbar.setNavigationOnClickListener(v->finish());
        status=findViewById(R.id.addressBookStatus);progress=findViewById(R.id.addressProgress);
        retry=findViewById(R.id.addressRetry);rows=findViewById(R.id.addressRows);add=findViewById(R.id.addAddress);
        if(!choose)((TextView)findViewById(R.id.addressBookTitle)).setText("Your saved addresses");
        retry.setOnClickListener(v->load());
        add.setOnClickListener(v->edit(null));
    }
    @Override protected void onStart(){
        super.onStart(); if(owner==null||!AddressBookStore.owns(owner)){finish();return;}
        active=true;authListener=auth->{if(!AddressBookStore.owns(owner))finish();};
        FirebaseAuth.getInstance().addAuthStateListener(authListener);load();
    }
    @Override protected void onStop(){
        active=false;ticket++; if(authListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(authListener);authListener=null;
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("owner",owner);super.onSaveInstanceState(state);}
    private boolean live(){return active&&AddressBookStore.owns(owner)&&!isFinishing()&&!isDestroyed();}
    private void load(){
        if(!live())return;
        int request=++ticket;busy=true; rows.removeAllViews();progress.setVisibility(View.VISIBLE);retry.setVisibility(View.GONE);add.setEnabled(false);
        status.setText("Loading saved addresses…");
        try{AddressBookStore.load(owner).addOnCompleteListener(this,task->{
            if(!live()||request!=ticket)return;
            busy=false; progress.setVisibility(View.GONE);add.setEnabled(true);
            if(!task.isSuccessful()){status.setText("Could not load your addresses. Retry, or add a new address.");retry.setVisibility(View.VISIBLE);return;}
            AddressBookData data=new AddressBookData(task.getResult().getData());
            status.setText(data.addresses.isEmpty()?"No addresses yet. Add a delivery location to get started.":choose?"Select an address for this order or add another.":"Edit, remove or choose your preferred address.");
            for(DeliveryAddress a:data.addresses)addRow(a,data.defaultId);
        });}catch(RuntimeException error){if(live()){busy=false;progress.setVisibility(View.GONE);add.setEnabled(true);retry.setVisibility(View.VISIBLE);status.setText("Address book unavailable.");}}
    }
    private void addRow(DeliveryAddress a,String defaultId){
        View row=getLayoutInflater().inflate(R.layout.item_delivery_address,rows,false);
        ((TextView)row.findViewById(R.id.addressLabel)).setText(a.label+(a.id.equals(defaultId)?"  ·  Default":""));
        ((TextView)row.findViewById(R.id.addressLine)).setText(a.summary());
        ((TextView)row.findViewById(R.id.addressSource)).setText(a.sourceLabel());
        View select=row.findViewById(R.id.selectAddress);
        select.setVisibility(choose?View.VISIBLE:View.GONE);select.setOnClickListener(v->{if(!busy)returnAddress(a);});
        row.findViewById(R.id.editAddress).setOnClickListener(v->{if(!busy)edit(a);});
        View mark=row.findViewById(R.id.defaultAddress);mark.setEnabled(!a.id.equals(defaultId));
        mark.setOnClickListener(v->{if(!busy)mutate(()->AddressBookStore.setDefault(owner,a.id));});
        row.findViewById(R.id.deleteAddress).setOnClickListener(v->{
            if(busy)return;
            new MaterialAlertDialogBuilder(this).setTitle("Remove address?")
                .setMessage("This removes it from your address book, not from previous orders.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{if(!busy)mutate(()->AddressBookStore.remove(owner,a.id));}).show();
        });
        rows.addView(row);
    }
    private void edit(DeliveryAddress a){
        if(!live()||busy)return;
        Intent i=new Intent(this,AddressEditorActivity.class);if(a!=null)AddressTransfer.put(i,a);editor.launch(i);
    }
    private void returnAddress(DeliveryAddress a){
        if(!AddressBookStore.owns(owner)||a==null||!a.valid())return;
        setResult(RESULT_OK,AddressTransfer.put(new Intent(),a));finish();
    }
    private interface Mutation {Task<Void> run();}
    private void mutate(Mutation mutation){
        if(!live()||busy)return;busy=true;add.setEnabled(false);progress.setVisibility(View.VISIBLE);
        try{mutation.run().addOnCompleteListener(this,task->{
            if(!live())return;if(!task.isSuccessful())AppUi.message(this,"Could not update address. Try again.");load();
        });}catch(RuntimeException e){load();}
    }
}
