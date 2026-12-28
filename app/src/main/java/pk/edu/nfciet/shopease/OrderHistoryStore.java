package pk.edu.nfciet.shopease;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.List;

/** The query must constrain userId to the current UID to satisfy Firestore security rules. */
final class OrderHistoryStore {
    interface Completion { void done(List<OrderRecord> orders, Exception error); }
    void load(String uid, Completion completion) {
        if (uid == null || !uid.equals(FirebaseAuth.getInstance().getUid())) {
            completion.done(null, new IllegalStateException("Session changed")); return;
        }
        try {
            // No orderBy here: existing orders need no new composite index. Sort after retrieval.
            FirebaseFirestore.getInstance().collection("orders").whereEqualTo("userId",uid).get(Source.SERVER)
                .addOnSuccessListener(snap -> {
                    if (!uid.equals(FirebaseAuth.getInstance().getUid())) { completion.done(null,new IllegalStateException("Session changed")); return; }
                    List<OrderRecord> records = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        Object ts=doc.get("createdAt");
                        OrderRecord record=OrderRecord.parse(doc.getId(),uid,doc.getData(),ts instanceof Timestamp?((Timestamp)ts).toDate():null);
                        if(record!=null) records.add(record);
                    }
                    OrderRecord.newestFirst(records);
                    completion.done(records,null);
                }).addOnFailureListener(error -> completion.done(null,error));
        } catch (RuntimeException error) { completion.done(null,error); }
    }
}
