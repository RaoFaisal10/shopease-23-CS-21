package pk.edu.nfciet.shopease;
/** Shared fail-closed validation used immediately before order submission. */
final class CheckoutPolicy {
    private CheckoutPolicy(){}
    static boolean validContact(String name,String phone){
        return DeliveryAddress.text(name).length()>=2&&DeliveryAddress.text(name).length()<=100&&DeliveryAddress.validPhone(phone);
    }
    static boolean validHome(DeliveryAddress address){return address!=null&&address.valid();}
    static Long positiveInteger(Object n){
        if(!(n instanceof Number))return null;
        if(n instanceof Long||n instanceof Integer||n instanceof Short||n instanceof Byte){long v=((Number)n).longValue();return v>0?v:null;}
        double v=((Number)n).doubleValue();return Double.isFinite(v)&&v>0&&v<0x1.0p63&&Math.rint(v)==v?(long)v:null;
    }
    static long lineTotal(long price,long quantity){if(price<=0||quantity<=0)throw new IllegalArgumentException("Invalid cart line");return Math.multiplyExact(price,quantity);}
    static long total(boolean pickup,long subtotal){if(subtotal<=0)throw new IllegalArgumentException("Empty cart");return Math.addExact(subtotal,PickupPolicy.fee(pickup,subtotal));}
}
