package pk.edu.nfciet.shopease;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Assignment 3 milestone 3: editable delivery profile with safe asynchronous state. */
public class ProfileFragment extends Fragment {
    private ProfileViewModel model;
    private View root, progress, save, retry;
    private TextView email, avatar, status;
    private TextInputEditText name, phone, city, address;
    private TextInputLayout nameLayout, phoneLayout;
    private FirebaseAuth auth;
    private FirebaseAuth.AuthStateListener authListener;
    private boolean rendering;
    private final Runnable observer = this::render;
    private final TextWatcher edits = new TextWatcher() {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(Editable s) {
            if (rendering || root == null || model == null || !model.editable()) return;
            model.edit(input()); nameLayout.setError(null); phoneLayout.setError(null);
            status.setText(R.string.profile_unsaved);
            avatar.setText(initial(model.fields.name, model.email));
        }
    };
    public ProfileFragment() { super(R.layout.fragment_profile); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;
        email = view.findViewById(R.id.tvEmail); avatar = view.findViewById(R.id.tvProfileAvatar);
        status = view.findViewById(R.id.tvProfileStatus); progress = view.findViewById(R.id.progress);
        name = view.findViewById(R.id.etName); phone = view.findViewById(R.id.etPhone);
        city = view.findViewById(R.id.etCity); address = view.findViewById(R.id.etAddress);
        nameLayout = view.findViewById(R.id.tilName); phoneLayout = view.findViewById(R.id.tilPhone);
        save = view.findViewById(R.id.btnSave); retry = view.findViewById(R.id.btnProfileRetry);
        model = new ViewModelProvider(this).get(ProfileViewModel.class);
        for (TextInputEditText field : new TextInputEditText[]{name,phone,city,address}) field.addTextChangedListener(edits);
        save.setOnClickListener(v -> model.save(input()));
        retry.setOnClickListener(v -> model.retry());
        if (AppUi.isFirebaseReady(requireContext())) {
            auth = FirebaseAuth.getInstance();
            model.initialize(new FirebaseProfileStore());
        }
        SettingsActions.bind(view, requireActivity(), () -> {
            if (auth != null) auth.signOut();
            AppUi.goAndClear(requireActivity(), LoginActivity.class);
        });
        // Sync identity before exposing retained values to a newly created view.
        syncSession();
        model.observe(observer);
    }
    @Override public void onStart() {
        super.onStart();
        if (auth != null) {
            authListener = ignored -> { if (root != null) syncSession(); };
            auth.addAuthStateListener(authListener);
        }
        syncSession();
    }
    @Override public void onStop() {
        if (auth != null && authListener != null) auth.removeAuthStateListener(authListener);
        authListener = null;
        super.onStop();
    }
    private void syncSession() {
        if (root == null || model == null) return;
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        model.session(user == null ? null : user.getUid(), user == null ? null : user.getEmail());
    }
    private static String entered(TextInputEditText field) { return field.getText() == null ? "" : field.getText().toString(); }
    private ProfileViewModel.Fields input() { return new ProfileViewModel.Fields(entered(name),entered(phone),entered(city),entered(address)); }
    private static void bind(TextInputEditText field, String value) { if (!entered(field).equals(value)) field.setText(value); }
    private static String initial(String name, String email) {
        String value = name.trim().isEmpty() ? email.trim() : name.trim();
        return value.isEmpty() ? "S" : new String(Character.toChars(value.codePointAt(0))).toUpperCase(java.util.Locale.ROOT);
    }
    private void render() {
        if (root == null || model == null) return;
        rendering = true;
        try {
            email.setText(model.email.isEmpty() ? getString(R.string.profile_email_unavailable) : model.email);
            avatar.setText(initial(model.fields.name,model.email));
            bind(name,model.fields.name); bind(phone,model.fields.phone); bind(city,model.fields.city); bind(address,model.fields.address);
            nameLayout.setError(model.nameError); phoneLayout.setError(model.phoneError);
            boolean editable = model.editable();
            for (TextInputEditText field : new TextInputEditText[]{name,phone,city,address}) field.setEnabled(editable);
            save.setEnabled(editable);
            progress.setVisibility(model.state == ProfileViewModel.State.LOADING || model.state == ProfileViewModel.State.SAVING ? View.VISIBLE : View.GONE);
            retry.setVisibility(model.state == ProfileViewModel.State.LOAD_ERROR ? View.VISIBLE : View.GONE);
            int message;
            switch (model.state) {
                case LOADING: message = R.string.profile_loading; break;
                case LOAD_ERROR: message = R.string.profile_load_error; break;
                case SAVING: message = R.string.profile_saving; break;
                case SAVED: message = R.string.profile_saved; break;
                case SAVE_ERROR: message = R.string.profile_save_error; break;
                case READY: message = model.nameError != null || model.phoneError != null ? R.string.profile_invalid : (model.dirty ? R.string.profile_unsaved : R.string.profile_ready); break;
                default: message = R.string.profile_signed_out;
            }
            status.setText(message);
        } finally { rendering = false; }
    }
    @Override public void onDestroyView() {
        if (auth != null && authListener != null) auth.removeAuthStateListener(authListener);
        authListener = null;
        if (model != null) model.detach(observer);
        for (TextInputEditText field : new TextInputEditText[]{name,phone,city,address}) if (field != null) field.removeTextChangedListener(edits);
        if (save != null) save.setOnClickListener(null);
        if (retry != null) retry.setOnClickListener(null);
        if (root != null) SettingsActions.unbind(root);
        root = progress = save = retry = null; email = avatar = status = null;
        name = phone = city = address = null; nameLayout = phoneLayout = null;
        auth = null; model = null;
        super.onDestroyView();
    }
}
