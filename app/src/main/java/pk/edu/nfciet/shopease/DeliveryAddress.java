package pk.edu.nfciet.shopease;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable, explicitly confirmed delivery destination. No Android/Firebase dependencies. */
public final class DeliveryAddress {
    public static final String LEGACY_ID="legacy";
    public final String id,label,street,city,landmark;
    public final Double lat,lng;
    public final boolean mapConfirmed;
    public DeliveryAddress(String id,String label,String street,String city,String landmark,Double lat,Double lng,boolean mapConfirmed){
        this.id=text(id);this.label=text(label);this.street=text(street);this.city=text(city);this.landmark=text(landmark);
        boolean coordinate=lat!=null&&lng!=null&&PickupPolicy.validCoordinates(lat,lng);
        this.lat=coordinate?lat:null;this.lng=coordinate?lng:null;this.mapConfirmed=mapConfirmed&&coordinate;
    }
    static String text(Object x){return x instanceof String?((String)x).trim():"";}
    static Double number(Object x){return x instanceof Number?((Number)x).doubleValue():null;}
    public boolean valid(){
        return id.matches("[A-Za-z0-9_-]{1,100}")&&!label.isEmpty()&&label.length()<=40
            &&street.length()>=5&&street.length()<=240&&city.length()>=2&&city.length()<=80&&landmark.length()<=160;
    }
    public String summary(){return street+", "+city+(landmark.isEmpty()?"":" · "+landmark);}
    public String sourceLabel(){return mapConfirmed?"Map pin confirmed":LEGACY_ID.equals(id)?"Saved profile address":"Manually confirmed";}
    Map<String,Object> toMap(){
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("label",label);m.put("street",street);m.put("city",city);m.put("landmark",landmark);
        m.put("mapConfirmed",mapConfirmed);
        if(mapConfirmed){m.put("lat",lat);m.put("lng",lng);}
        return m;
    }
    public static DeliveryAddress from(String id,Object raw){
        if(!(raw instanceof Map))return null;
        Map<?,?> m=(Map<?,?>)raw;
        DeliveryAddress address=new DeliveryAddress(id,text(m.get("label")),text(m.get("street")),text(m.get("city")),
            text(m.get("landmark")),number(m.get("lat")),number(m.get("lng")),Boolean.TRUE.equals(m.get("mapConfirmed")));
        return address.valid()&&(!Boolean.TRUE.equals(m.get("mapConfirmed"))||address.mapConfirmed)?address:null;
    }
    static DeliveryAddress legacy(Map<String,Object> user){
        if(user==null)return null;
        DeliveryAddress a=new DeliveryAddress(LEGACY_ID,"Profile address",text(user.get("address")),text(user.get("city")),"",null,null,false);
        return a.valid()?a:null;
    }
    boolean sameDestination(DeliveryAddress other){return other!=null&&street.equalsIgnoreCase(other.street)&&city.equalsIgnoreCase(other.city);}
    boolean sameSnapshot(DeliveryAddress other){return other!=null&&id.equals(other.id)&&toMap().equals(other.toMap());}
    static boolean validPhone(String phone){return text(phone).matches("03[0-9]{9}");}
}
