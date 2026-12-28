package pk.edu.nfciet.shopease;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import java.util.ArrayList;
import java.util.List;

/** Order history is server-confirmed and scoped to both the active view and current account. */
public class OrdersFragment extends Fragment {
    private View root, progress, retry;
    private TextView message;
    private RecyclerView list;
    private OrderAdapter adapter;
    private AlertDialog detail;
    private FirebaseAuth.AuthStateListener listener;
    private String activeUid;
    private boolean resumed;
    private long request;
    public OrdersFragment() { super(R.layout.fragment_orders); }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state) {
        super.onViewCreated(view,state); root=view;
        progress=view.findViewById(R.id.ordersProgress); message=view.findViewById(R.id.ordersMessage);
        retry=view.findViewById(R.id.ordersRetry); list=view.findViewById(R.id.rvOrders);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter=new OrderAdapter(); adapter.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        list.setAdapter(adapter); retry.setOnClickListener(v->load());
        view.findViewById(R.id.ordersRefresh).setOnClickListener(v->load());
    }
    @Override public void onResume() {
        super.onResume(); resumed=true;
        activeUid=FirebaseAuth.getInstance().getUid();
        listener=auth->{ if(resumed && !java.util.Objects.equals(activeUid,auth.getUid())) { activeUid=auth.getUid(); load(); } };
        FirebaseAuth.getInstance().addAuthStateListener(listener); load();
    }
    private boolean current(View view,String uid,long generation) {
        return resumed && isAdded() && root==view && generation==request && uid!=null && uid.equals(FirebaseAuth.getInstance().getUid());
    }
    private void clear() { if(detail!=null){detail.dismiss();detail=null;} if(adapter!=null)adapter.replace(new ArrayList<>()); }
    private void state(int text,boolean busy,boolean canRetry) {
        progress.setVisibility(busy?View.VISIBLE:View.GONE); retry.setVisibility(canRetry?View.VISIBLE:View.GONE);
        message.setVisibility(text==0?View.GONE:View.VISIBLE); if(text!=0)message.setText(text);
    }
    private void load() {
        if(!resumed || root==null) return;
        final View view=root; final long generation=++request; final String uid=FirebaseAuth.getInstance().getUid();
        activeUid=uid; clear();
        if(uid==null) { state(R.string.orders_signed_out,false,false); return; }
        state(R.string.orders_loading,true,false);
        new OrderHistoryStore().load(uid,(orders,error)->{
            if(!current(view,uid,generation))return;
            if(error!=null || orders==null){state(R.string.orders_error,false,true);return;}
            adapter.replace(orders); state(orders.isEmpty()?R.string.orders_empty:0,false,false);
        });
    }
    private void showDetails(OrderRecord order) {
        if(!current(root,activeUid,request) || !adapter.records.contains(order)) return;
        if(detail!=null)detail.dismiss();
        ScrollView scroll=new ScrollView(requireContext());
        TextView text=new TextView(requireContext()); text.setText(order.details()); text.setTextSize(15);
        int pad=(int)(24*getResources().getDisplayMetrics().density); text.setPadding(pad,pad,pad,pad);
        text.setTextIsSelectable(true); scroll.addView(text);
        detail=new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.orders_details)
            .setView(scroll).setPositiveButton(R.string.orders_close,(d,w)->d.dismiss()).create();
        detail.show();
    }
    @Override public void onPause() {
        resumed=false; request++; activeUid=null;
        if(listener!=null) FirebaseAuth.getInstance().removeAuthStateListener(listener);
        listener=null; clear(); super.onPause();
    }
    @Override public void onDestroyView() {
        request++; clear(); if(list!=null) list.setAdapter(null);
        root=progress=retry=null; message=null; list=null; adapter=null; super.onDestroyView();
    }
    private final class OrderAdapter extends RecyclerView.Adapter<OrderHolder> {
        private final List<OrderRecord> records=new ArrayList<>();
        void replace(List<OrderRecord> rows) { records.clear(); records.addAll(rows); notifyDataSetChanged(); }
        @NonNull @Override public OrderHolder onCreateViewHolder(@NonNull ViewGroup parent,int type) {
            return new OrderHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order,parent,false));
        }
        @Override public int getItemCount(){return records.size();}
        @Override public void onBindViewHolder(@NonNull OrderHolder h,int position){
            OrderRecord order=records.get(position);
            h.id.setText(getString(R.string.orders_id,order.id)); h.date.setText(order.dateLabel());
            h.status.setText(order.statusLabel()); h.summary.setText(order.itemSummary());
            h.total.setText(OrderRecord.money(order.total)); h.payment.setText(order.paymentLabel());
            h.itemView.setOnClickListener(v->showDetails(order)); h.open.setOnClickListener(v->showDetails(order));
        }
    }
    private static final class OrderHolder extends RecyclerView.ViewHolder {
        final TextView id,date,status,summary,total,payment; final View open;
        OrderHolder(View v){super(v); id=v.findViewById(R.id.orderId); date=v.findViewById(R.id.orderDate);
            status=v.findViewById(R.id.orderStatus); summary=v.findViewById(R.id.orderItems);
            total=v.findViewById(R.id.orderTotal); payment=v.findViewById(R.id.orderPayment); open=v.findViewById(R.id.orderOpen);}
    }
}
