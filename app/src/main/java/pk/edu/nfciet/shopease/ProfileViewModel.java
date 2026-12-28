package pk.edu.nfciet.shopease;

import androidx.lifecycle.ViewModel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** View-scoped UI observer, rotation-retained state; no Activity or View is stored in the model. */
public final class ProfileViewModel extends ViewModel {
    enum State { SIGNED_OUT, LOADING, LOAD_ERROR, READY, SAVING, SAVED, SAVE_ERROR }
    interface Completion<T> { void done(T value, Exception error); }
    interface Store {
        String currentUid();
        void load(String uid, Completion<Fields> completion);
        void merge(String uid, Map<String, Object> data, Completion<Void> completion);
    }
    static final class Fields {
        final String name, phone, city, address;
        Fields(String name, String phone, String city, String address) {
            this.name = clean(name); this.phone = clean(phone);
            this.city = clean(city); this.address = clean(address);
        }
        private static String clean(String s) { return s == null ? "" : s; }
        Fields trimmed() { return new Fields(name.trim(), phone.trim(), city.trim(), address.trim()); }
        Map<String, Object> toMap() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("name", name); data.put("phone", phone);
            data.put("city", city); data.put("address", address);
            return data;
        }
    }
    private Store store;
    private Runnable observer;
    private long request;
    private String uid;
    String email = "";
    Fields fields = new Fields(null, null, null, null);
    State state = State.SIGNED_OUT;
    String nameError, phoneError;
    boolean dirty;

    // Firebase callbacks and all UI entry points run on Android's main thread.
    void initialize(Store source) { if (store == null) store = source; }
    void observe(Runnable callback) { observer = callback; publish(); }
    void detach(Runnable callback) { if (observer == callback) observer = null; }
    private void publish() { if (observer != null) observer.run(); }
    boolean editable() { return state == State.READY || state == State.SAVED || state == State.SAVE_ERROR; }

    void session(String nextUid, String nextEmail) {
        if (nextUid == null || store == null || !nextUid.equals(store.currentUid())) {
            clearSession(); return;
        }
        if (Objects.equals(uid, nextUid)) {
            email = nextEmail == null ? "" : nextEmail; publish(); return;
        }
        ++request;
        uid = nextUid; email = nextEmail == null ? "" : nextEmail;
        fields = new Fields(null, null, null, null); nameError = phoneError = null; dirty = false;
        load();
    }
    private void clearSession() {
        ++request; uid = null; email = "";
        fields = new Fields(null, null, null, null); nameError = phoneError = null; dirty = false;
        state = State.SIGNED_OUT; publish();
    }
    private boolean current(long ticket, String owner) {
        if (ticket != request || !Objects.equals(uid, owner)) return false;
        if (store == null || !owner.equals(store.currentUid())) { clearSession(); return false; }
        return true;
    }
    void retry() { if (state == State.LOAD_ERROR) load(); }
    private void load() {
        if (uid == null || store == null || !uid.equals(store.currentUid())) { clearSession(); return; }
        final String owner = uid; final long ticket = ++request;
        state = State.LOADING; publish();
        store.load(owner, (result, error) -> {
            if (!current(ticket, owner)) return;
            if (error != null || result == null) state = State.LOAD_ERROR;
            else { fields = result; dirty = false; state = State.READY; }
            publish();
        });
    }
    void edit(Fields draft) {
        if (!editable()) return;
        fields = draft; dirty = true; nameError = phoneError = null;
        // Do not trigger field re-binding on every keystroke.
        if (state == State.SAVED || state == State.SAVE_ERROR) state = State.READY;
    }
    void save(Fields input) {
        if (!editable()) return;
        if (uid == null || store == null || !uid.equals(store.currentUid())) { clearSession(); return; }
        fields = input.trimmed(); dirty = true;
        nameError = fields.name.isEmpty() ? "Enter your name" : null;
        phoneError = fields.phone.matches("03[0-9]{9}") ? null : "11 digits starting with 03";
        if (nameError != null || phoneError != null) { state = State.READY; publish(); return; }
        final String owner = uid; final long ticket = ++request;
        state = State.SAVING; publish();
        store.merge(owner, fields.toMap(), (unused, error) -> {
            if (!current(ticket, owner)) return;
            state = error == null ? State.SAVED : State.SAVE_ERROR;
            if (error == null) dirty = false;
            publish();
        });
    }
    @Override protected void onCleared() {
        ++request; observer = null; uid = null; store = null;
        email = ""; fields = new Fields(null, null, null, null);
        nameError = phoneError = null;
        super.onCleared();
    }
}
