package pk.edu.nfciet.shopease;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.*;
/** Uses the existing private users/{uid} document and owner-only rule. No new Firebase collection. */
final class AddressBookStore {
    private static final int MAX_ADDRESSES=20;
    static String uid(){return FirebaseAuth.getInstance().getUid();}
    static boolean owns(String uid){return uid!=null&&uid.equals(uid());}
    private static DocumentReference ref(String uid){
        if(!owns(uid))throw new IllegalStateException("Session changed");
        return FirebaseFirestore.getInstance().collection("users").document(uid);
    }
    static Task<DocumentSnapshot> load(String uid){return ref(uid).get(Source.SERVER);}
    private static Map<String,Object> entries(DocumentSnapshot d){
        Map<String,Object> copy=new LinkedHashMap<>();
        Object raw=d.get("deliveryAddresses");
        if(raw instanceof Map)for(Map.Entry<?,?> e:((Map<?,?>)raw).entrySet())if(e.getKey() instanceof String)copy.put((String)e.getKey(),e.getValue());
        return copy;
    }
    static Task<Void> save(String uid,DeliveryAddress address,boolean makeDefault,boolean replaceLegacy){
        if(address==null||!address.valid()||DeliveryAddress.LEGACY_ID.equals(address.id))throw new IllegalArgumentException("Invalid address");
        DocumentReference doc=ref(uid);
        return FirebaseFirestore.getInstance().runTransaction(tx->{
            if(!owns(uid))throw failed("Session changed");
            DocumentSnapshot snapshot=tx.get(doc);
            Map<String,Object> addresses=entries(snapshot);
            if(!addresses.containsKey(address.id)&&addresses.size()>=MAX_ADDRESSES)throw failed("You can save 20 addresses; remove one first.");
            addresses.put(address.id,address.toMap());
            String preferred=DeliveryAddress.text(snapshot.get("defaultAddressId"));
            if(makeDefault||preferred.isEmpty()||(replaceLegacy&&DeliveryAddress.LEGACY_ID.equals(preferred)))preferred=address.id;
            Map<String,Object> changes=new HashMap<>();changes.put("deliveryAddresses",addresses);changes.put("defaultAddressId",preferred);
            if(replaceLegacy){changes.put("city","");changes.put("address","");}
            if(snapshot.exists())tx.update(doc,changes);else tx.set(doc,changes);
            return null;
        });
    }
    static Task<Void> remove(String uid,String id){
        DocumentReference doc=ref(uid);
        return FirebaseFirestore.getInstance().runTransaction(tx->{
            if(!owns(uid))throw failed("Session changed");
            DocumentSnapshot snapshot=tx.get(doc);
            if(!snapshot.exists())return null;
            Map<String,Object> addresses=entries(snapshot);
            Map<String,Object> changes=new HashMap<>();
            if(DeliveryAddress.LEGACY_ID.equals(id)){changes.put("city","");changes.put("address","");}
            else addresses.remove(id);
            changes.put("deliveryAddresses",addresses);
            if(id.equals(DeliveryAddress.text(snapshot.get("defaultAddressId"))))changes.put("defaultAddressId","");
            tx.update(doc,changes);return null;
        });
    }
    static Task<Void> setDefault(String uid,String id){
        DocumentReference doc=ref(uid);
        return FirebaseFirestore.getInstance().runTransaction(tx->{
            if(!owns(uid))throw failed("Session changed");
            DocumentSnapshot snapshot=tx.get(doc);
            if(AddressBookData.resolve(snapshot.getData(),id)==null)throw failed("Address no longer exists");
            tx.update(doc,"defaultAddressId",id);return null;
        });
    }
    static FirebaseFirestoreException failed(String message){return new FirebaseFirestoreException(message,FirebaseFirestoreException.Code.FAILED_PRECONDITION);}
}
