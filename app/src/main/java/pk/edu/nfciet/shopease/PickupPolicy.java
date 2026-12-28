package pk.edu.nfciet.shopease;
/** Pure business rules shared by the UI and the offline JVM test. */
final class PickupPolicy {
    private PickupPolicy(){}
    static long fee(boolean pickup,long subtotal){return pickup?0:ShopMoney.delivery(subtotal);}
    static boolean validCoordinates(double lat,double lng){
        return Double.isFinite(lat)&&Double.isFinite(lng)&&Math.abs(lat)<=90&&Math.abs(lng)<=180;
    }
}
