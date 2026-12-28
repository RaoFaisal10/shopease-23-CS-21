package pk.edu.nfciet.shopease;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Read-only order snapshot. Never re-price historical items from the current catalog. */
final class OrderRecord {
    final String id, status, payment, name, phone, city, street,addressLabel,landmark;
    final boolean pickup;
    final String pickupName,pickupAddress;
    final Long subtotal, delivery, total;
    final Date created;
    final List<Item> items;
    static final class Item {
        final String title, productId;
        final Long price, quantity;
        Item(Map<?,?> m) { title = text(m.get("title")); productId = text(m.get("productId"));
            price = amount(m.get("price")); quantity = amount(m.get("quantity")); }
        String label() { return !title.isEmpty() ? title : !productId.isEmpty() ? productId : "Item unavailable"; }
    }
    private OrderRecord(String id, Map<String,Object> m, Date created) {
        this.id=id; this.created=created;
        status=text(m.get("status")); payment=text(m.get("paymentMethod"));
        subtotal=amount(m.get("subtotal")); delivery=amount(m.get("deliveryFee")); total=amount(m.get("total"));
        Map<?,?> a=m.get("address") instanceof Map ? (Map<?,?>)m.get("address") : Collections.emptyMap();
        pickup="pickup".equals(m.get("deliveryType"));
        Map<?,?> point=m.get("pickupPoint") instanceof Map?(Map<?,?>)m.get("pickupPoint"):Collections.emptyMap();
        pickupName=text(point.get("name"));pickupAddress=text(point.get("address"));
        name=pickup?text(point.get("customerName")):text(a.get("name"));
        phone=pickup?text(point.get("customerPhone")):text(a.get("phone"));
        city=text(a.get("city")); street=text(a.get("street")); addressLabel=text(a.get("label"));landmark=text(a.get("landmark"));
        List<Item> parsed=new ArrayList<>();
        if(m.get("items") instanceof List) for(Object x:(List<?>)m.get("items"))
            if(x instanceof Map) parsed.add(new Item((Map<?,?>)x));
        items=Collections.unmodifiableList(parsed);
    }
    static OrderRecord parse(String id, String uid, Map<String,Object> data, Date created) {
        if(uid==null || uid.isEmpty() || id==null || id.isEmpty() || data==null || !uid.equals(data.get("userId"))) return null;
        return new OrderRecord(id,data,created);
    }
    static void newestFirst(List<OrderRecord> list) {
        list.sort((a,b)-> { int d = Long.compare(b.created==null?Long.MIN_VALUE:b.created.getTime(), a.created==null?Long.MIN_VALUE:a.created.getTime()); return d!=0?d:b.id.compareTo(a.id); });
    }
    private static String text(Object x) { return x instanceof String ? ((String)x).trim() : ""; }
    private static Long amount(Object x) {
        if (!(x instanceof Number)) return null;
        if(x instanceof Long || x instanceof Integer || x instanceof Short || x instanceof Byte) {
            long n=((Number)x).longValue(); return n>=0?n:null;
        }
        double n=((Number)x).doubleValue();
        return Double.isFinite(n) && n>=0 && n<0x1.0p63 && n==Math.rint(n) ? (long)n : null;
    }
    static String money(Long n) { return n==null?"Unavailable":ShopMoney.rs(n); }
    static String visible(String s) { return s.isEmpty()?"Unavailable":s; }
    String paymentLabel() { return "COD".equalsIgnoreCase(payment)?"Cash on Delivery":visible(payment); }
    String statusLabel() { return status.isEmpty()?"Status unavailable":status.substring(0,1).toUpperCase(Locale.ROOT)+status.substring(1); }
    String dateLabel() { return created==null?"Date unavailable":DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(created); }
    String itemSummary() { return items.isEmpty()?"Items unavailable":items.get(0).label()+(items.size()>1?" + "+(items.size()-1)+" more":""); }
    String details() {
        StringBuilder b=new StringBuilder("Order ID\n").append(id).append("\n\nDate\n").append(dateLabel())
            .append("\n\nStatus\n").append(statusLabel()).append("\n\nItems\n");
        if(items.isEmpty()) b.append("Items unavailable\n");
        for(Item i:items) {
            b.append(i.label()).append("\nQty: ").append(i.quantity==null?"Unavailable":i.quantity)
                .append(" · Unit price: ").append(money(i.price)).append("\n");
            if(i.price!=null && i.quantity!=null) {
                try { long line = Math.multiplyExact(i.price,i.quantity); b.append("Line total: ").append(money(line)).append("\n"); }
                catch(ArithmeticException e) { b.append("Line total: Unavailable\n"); }
            }
            b.append("\n");
        }
        return b.append("Subtotal: ").append(money(subtotal)).append("\nDelivery: ").append(money(delivery))
            .append("\nTotal: ").append(money(total)).append("\n\nPayment\n").append(paymentLabel())
            .append(pickup?"\n\nStore pickup\n":"\n\nDelivery information\n").append(visible(name)).append("\n").append(visible(phone))
            .append("\n").append(visible(pickup?pickupName:street)).append("\n").append(visible(pickup?pickupAddress:city))
            .append(!pickup&&!addressLabel.isEmpty()?"\n"+addressLabel:"").append(!pickup&&!landmark.isEmpty()?"\nInstructions: "+landmark:"").toString();
    }
}
