package pk.edu.nfciet.shopease;
import android.content.Intent;
import android.os.Bundle;
/** Explicit transport; no arbitrary Serializable or PII logging. */
final class AddressTransfer {
    static Intent put(Intent intent,DeliveryAddress a){return intent.putExtra("deliveryAddress",pack(a));}
    static Bundle pack(DeliveryAddress a){
        Bundle b=new Bundle();if(a==null)return b;
        b.putString("id",a.id);b.putString("label",a.label);b.putString("street",a.street);b.putString("city",a.city);b.putString("landmark",a.landmark);
        b.putBoolean("mapConfirmed",a.mapConfirmed);if(a.mapConfirmed){b.putDouble("lat",a.lat);b.putDouble("lng",a.lng);}return b;
    }
    static DeliveryAddress get(Intent i){return i==null?null:unpack(i.getBundleExtra("deliveryAddress"));}
    static DeliveryAddress unpack(Bundle b){
        if(b==null)return null;
        boolean map=b.getBoolean("mapConfirmed");
        DeliveryAddress a=new DeliveryAddress(b.getString("id"),b.getString("label"),b.getString("street"),b.getString("city"),b.getString("landmark"),
            map?b.getDouble("lat",Double.NaN):null,map?b.getDouble("lng",Double.NaN):null,map);
        return a.valid()?a:null;
    }
}
