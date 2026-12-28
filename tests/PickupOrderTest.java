package pk.edu.nfciet.shopease;
import java.util.Map;
import java.util.HashMap;
public class PickupOrderTest {
    private static int count=0;
    private static void check(boolean value){ if(!value)throw new AssertionError("Case "+(count+1)); count++; }
    public static void main(String[] args){
        check(PickupPolicy.fee(true,100)==0);
        check(PickupPolicy.fee(true,5000)==0);
        check(PickupPolicy.fee(false,4999)==200);
        check(PickupPolicy.fee(false,5000)==0);
        check(PickupPolicy.validCoordinates(31.4187,73.0791));
        check(!PickupPolicy.validCoordinates(Double.NaN,73));
        check(!PickupPolicy.validCoordinates(91,73));
        check(!PickupPolicy.validCoordinates(31,181));
        check(!PickupPolicy.validCoordinates(Double.POSITIVE_INFINITY,1));
        Map<String,Object> data=new HashMap<>();
        data.put("userId","customer");data.put("deliveryType","pickup");data.put("deliveryFee",0L);
        data.put("pickupPoint",Map.of("name","Clock Tower","address","Kutchery Bazaar","customerName","Test User","customerPhone","03001234567"));
        OrderRecord pickup=OrderRecord.parse("order","customer",data,null);
        check(pickup!=null&&pickup.pickup);
        check(pickup.details().contains("Store pickup"));
        check(pickup.details().contains("Clock Tower"));
        check(pickup.details().contains("Test User"));
        check(OrderRecord.parse("order","other",data,null)==null);
        data.remove("pickupPoint");data.remove("deliveryType");
        data.put("address",Map.of("name","Home user","phone","03001234567","city","Faisalabad","street","Example Street"));
        OrderRecord legacy=OrderRecord.parse("old","customer",data,null);
        check(!legacy.pickup);
        check(legacy.details().contains("Example Street"));
        check(legacy.details().contains("Delivery information"));
        System.out.println("PASS: native pickup policy and order history ("+count+" checks)");
    }
}
