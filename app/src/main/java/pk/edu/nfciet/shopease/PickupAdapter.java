package pk.edu.nfciet.shopease;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class PickupAdapter extends RecyclerView.Adapter<PickupAdapter.Holder> {
    interface Actions { void select(PickupPoint point); void directions(PickupPoint point); }
    final List<PickupPoint> rows=new ArrayList<>();
    final Actions actions;
    String nearestId;
    PickupAdapter(Actions actions){this.actions=actions;}
    void submit(List<PickupPoint> points){rows.clear(); rows.addAll(points); notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type){
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pickup,parent,false));
    }
    @Override public void onBindViewHolder(@NonNull Holder h,int position){
        PickupPoint p=rows.get(position);
        h.name.setText(p.name); h.address.setText(p.address);
        h.distance.setVisibility(p.distance>=0?View.VISIBLE:View.GONE);
        h.distance.setText(p.distance>=0?String.format(Locale.ENGLISH,"%s%.2f km",p.id.equals(nearestId)?"Nearest · ":"",p.distance/1000f):"");
        h.directions.setVisibility(View.VISIBLE);
        h.directions.setOnClickListener(v->actions.directions(p));
        h.select.setOnClickListener(v->actions.select(p));
        h.itemView.setOnClickListener(v->actions.select(p));
    }
    @Override public int getItemCount(){return rows.size();}
    static final class Holder extends RecyclerView.ViewHolder {
        final TextView name,address,distance;
        final View select,directions;
        Holder(View v){ super(v);name=v.findViewById(R.id.pickupName); address=v.findViewById(R.id.pickupAddress);
            distance=v.findViewById(R.id.pickupDistance);select=v.findViewById(R.id.pickupSelect);directions=v.findViewById(R.id.pickupDirections);}
    }
}
