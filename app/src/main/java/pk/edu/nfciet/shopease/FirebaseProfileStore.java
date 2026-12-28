package pk.edu.nfciet.shopease;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import java.util.Map;

/** Only accesses the authenticated user's existing document; never sends email or createdAt. */
final class FirebaseProfileStore implements ProfileViewModel.Store {
    @Override public String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }
    private DocumentReference document(String uid) {
        if (!uid.equals(currentUid())) throw new IllegalStateException("Session changed");
        return FirebaseFirestore.getInstance().collection("users").document(uid);
    }
    private static String text(DocumentSnapshot doc, String key) {
        Object value = doc.get(key);
        return value instanceof String ? (String) value : "";
    }
    @Override public void load(String uid, ProfileViewModel.Completion<ProfileViewModel.Fields> completion) {
        try {
            document(uid).get(Source.SERVER).addOnSuccessListener(doc -> {
                // Do not fabricate an existing profile when the signup document is missing.
                if (!doc.exists()) {
                    FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
                    completion.done(new ProfileViewModel.Fields(user==null?null:user.getDisplayName(),"","",""),null);return;
                }
                completion.done(new ProfileViewModel.Fields(text(doc,"name"), text(doc,"phone"),
                        text(doc,"city"), text(doc,"address")), null);
            }).addOnFailureListener(error -> {
                FirestoreUiErrors.log("Load profile", error); completion.done(null, error);
            });
        } catch (RuntimeException error) { completion.done(null, error); }
    }
    @Override public void merge(String uid, Map<String, Object> data, ProfileViewModel.Completion<Void> completion) {
        try {
            document(uid).set(data, SetOptions.merge()).addOnCompleteListener(task -> {
                if (task.isSuccessful()) completion.done(null, null);
                else {
                    Exception error = task.getException();
                    if (error == null) error = new IllegalStateException("Profile save cancelled");
                    FirestoreUiErrors.log("Save profile", error); completion.done(null, error);
                }
            });
        } catch (RuntimeException error) { completion.done(null, error); }
    }
}
