package pk.edu.nfciet.shopease;

import com.google.firebase.firestore.DocumentSnapshot;
import java.util.Map;

/** A public collection point; never contains a customer's GPS position. */
public final class PickupPoint {
    public final String id, name, address;
    public final double lat, lng;
    public float distance = -1;
    public PickupPoint(String id, String name, String address, double lat, double lng) {
        this.id=id; this.name=name; this.address=address; this.lat=lat; this.lng=lng;
    }
    public static boolean validCoordinates(double lat, double lng) {
        return Double.isFinite(lat) && Double.isFinite(lng) && Math.abs(lat)<=90 && Math.abs(lng)<=180;
    }
    public static PickupPoint from(DocumentSnapshot doc) {
        Map<String,Object> data=doc.getData();
        if(data==null) return null;
        Object name=data.get("name"), address=data.get("address"), lat=data.get("lat"), lng=data.get("lng");
        if(!(name instanceof String)||!(address instanceof String)||!(lat instanceof Number)||!(lng instanceof Number)) return null;
        double y=((Number)lat).doubleValue(), x=((Number)lng).doubleValue();
        if(((String)name).trim().isEmpty()||((String)address).trim().isEmpty()||!validCoordinates(y,x)) return null;
        return new PickupPoint(doc.getId(), ((String)name).trim(), ((String)address).trim(), y,x);
    }
}
