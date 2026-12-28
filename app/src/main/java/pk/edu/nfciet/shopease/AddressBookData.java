package pk.edu.nfciet.shopease;
import java.util.*;
/** Reads legacy city/address and modern address-book entries without a data migration. */
final class AddressBookData {
    final List<DeliveryAddress> addresses;
    final String defaultId;
    AddressBookData(Map<String,Object> profile){
        Map<String,Object> data=profile==null?Collections.emptyMap():profile;
        List<DeliveryAddress> rows=new ArrayList<>();
        Object saved=data.get("deliveryAddresses");
        if(saved instanceof Map)for(Map.Entry<?,?> entry:((Map<?,?>)saved).entrySet()){
            if(!(entry.getKey() instanceof String)||DeliveryAddress.LEGACY_ID.equals(entry.getKey()))continue;
            DeliveryAddress value=DeliveryAddress.from((String)entry.getKey(),entry.getValue());
            if(value!=null)rows.add(value);
        }
        DeliveryAddress legacy=DeliveryAddress.legacy(data);
        if(legacy!=null&&rows.stream().noneMatch(a->a.sameDestination(legacy)))rows.add(legacy);
        String preferred=DeliveryAddress.text(data.get("defaultAddressId"));
        defaultId=rows.stream().anyMatch(a->a.id.equals(preferred))?preferred:"";
        rows.sort((a,b)->{
            if(a.id.equals(defaultId)!=b.id.equals(defaultId))return a.id.equals(defaultId)?-1:1;
            int label=a.label.compareToIgnoreCase(b.label);return label!=0?label:a.id.compareTo(b.id);
        });
        addresses=Collections.unmodifiableList(rows);
    }
    DeliveryAddress find(String id){for(DeliveryAddress a:addresses)if(a.id.equals(id))return a;return null;}
    static DeliveryAddress resolve(Map<String,Object> profile,String id){
        if(DeliveryAddress.LEGACY_ID.equals(id))return DeliveryAddress.legacy(profile);
        Object values=profile==null?null:profile.get("deliveryAddresses");
        return values instanceof Map?DeliveryAddress.from(id,((Map<?,?>)values).get(id)):null;
    }
}
