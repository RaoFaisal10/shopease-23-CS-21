package pk.edu.nfciet.shopease;

/** Never silently reuse address text from an unrelated pin. */
final class AddressPinPolicy {
    static boolean moved(boolean previous,double oldLat,double oldLng,double newLat,double newLng){
        return !previous||Double.compare(oldLat,newLat)!=0||Double.compare(oldLng,newLng)!=0;
    }
    static String field(boolean moved,String oldValue,String geocoded){
        String value=DeliveryAddress.text(geocoded);
        return moved||!value.isEmpty()?value:DeliveryAddress.text(oldValue);
    }
}
