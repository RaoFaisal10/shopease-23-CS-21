package pk.edu.nfciet.shopease;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Assignment 3: the original live Firestore catalog, scoped to a fragment's view lifecycle. */
public class HomeFragment extends Fragment {
    private static final String STATE_QUERY = "home.query";
    private static final String STATE_CATEGORY = "home.category";
    private View activeView, progress, statePanel, btnRetry;
    private TextView greeting, stateTitle, stateBody, countText;
    private TextInputEditText search;
    private ChipGroup categoryGroup;
    private RecyclerView grid;
    private ProductAdapter adapter;
    private TextWatcher searchWatcher;
    private final List<Product> products = new ArrayList<>();
    private String category = "All", catalogUid;
    private boolean loaded, resumed;
    private long productRequest, greetingRequest;

    public HomeFragment() { super(R.layout.fragment_home); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activeView = view;
        progress = view.findViewById(R.id.progress);
        statePanel = view.findViewById(R.id.statePanel);
        btnRetry = view.findViewById(R.id.btnRetry);
        greeting = view.findViewById(R.id.tvGreeting);
        stateTitle = view.findViewById(R.id.tvStateTitle);
        stateBody = view.findViewById(R.id.tvStateBody);
        countText = view.findViewById(R.id.tvProductCount);
        search = view.findViewById(R.id.etSearch);
        categoryGroup = view.findViewById(R.id.categoryGroup);
        grid = view.findViewById(R.id.rvProducts);
        grid.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        grid.setHasFixedSize(false);
        adapter = new ProductAdapter(product -> {
            if (!resumed || activeView != view || !isAdded() || product.id == null || product.id.isEmpty()) return;
            Intent intent = new Intent(requireContext(), ProductDetailActivity.class);
            intent.putExtra("productId", product.id); // pass only the original Firestore document ID
            startActivity(intent);
        });
        // Restore RecyclerView position after the asynchronous catalog arrives.
        adapter.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        grid.setAdapter(adapter);
        btnRetry.setOnClickListener(v -> loadProducts());
        searchWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { filterProducts(); }
            @Override public void afterTextChanged(Editable s) { }
        };
        search.addTextChangedListener(searchWatcher);
        categoryGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            category = categoryFor(checkedIds.isEmpty() ? R.id.chipAll : checkedIds.get(0));
            filterProducts();
        });
    }

    @Override public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        if (savedInstanceState != null) {
            search.setText(savedInstanceState.getString(STATE_QUERY, ""));
            categoryGroup.check(savedInstanceState.getInt(STATE_CATEGORY, R.id.chipAll));
        }
        category = categoryFor(categoryGroup.getCheckedChipId());
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (activeView != null) {
            outState.putString(STATE_QUERY, search.getText() == null ? "" : search.getText().toString());
            outState.putInt(STATE_CATEGORY, categoryGroup.getCheckedChipId());
        }
    }

    private static String categoryFor(int checked) {
        if (checked == R.id.chipClothing) return "Clothing";
        if (checked == R.id.chipElectronics) return "Electronics";
        if (checked == R.id.chipGrocery) return "Grocery";
        return "All";
    }

    @Override public void onResume() {
        super.onResume();
        resumed = true;
        if (activeView == null) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            clearCatalog();
            catalogUid = null;
            greeting.setText("GOOD THINGS ARE HERE");
            progress.setVisibility(View.GONE);
            countText.setText("Products unavailable");
            showState("Sign in again", "Log out and sign in again to browse products.", false);
            return;
        }
        if (!user.getUid().equals(catalogUid)) {
            clearCatalog();
            greeting.setText("GOOD THINGS ARE HERE");
            catalogUid = user.getUid();
        }
        category = categoryFor(categoryGroup.getCheckedChipId());
        loadGreeting();
        loadProducts(); // refresh after returning from detail/cart and after tab recreation
    }

    @Override public void onPause() {
        resumed = false;
        productRequest++;
        greetingRequest++;
        super.onPause();
    }

    /** isAdded() alone is not sufficient: a Fragment may outlive its destroyed view. */
    private boolean isCurrent(View requestedView, String uid) {
        if (!resumed || !isAdded() || activeView != requestedView || activeView == null) return false;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && uid.equals(user.getUid());
    }

    private void loadGreeting() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (!resumed || activeView == null || user == null) return;
        final View requestedView = activeView;
        final String uid = user.getUid();
        final long request = ++greetingRequest;
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener(snapshot -> {
                    if (request != greetingRequest || !isCurrent(requestedView, uid)) return;
                    String name = DeliveryAddress.text(snapshot.get("name"));
                    if (name != null && !name.trim().isEmpty()) {
                        String first = name.trim().split("\\s+")[0];
                        greeting.setText("GOOD TO SEE YOU, " + first.toUpperCase(Locale.ROOT));
                    } else greeting.setText("GOOD THINGS ARE HERE");
                }); // profile read failure does not block shopping
    }

    private void loadProducts() {
        if (!resumed || activeView == null || !isAdded()) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        final View requestedView = activeView;
        final String uid = user.getUid();
        final long request = ++productRequest;
        loaded = false;
        progress.setVisibility(View.VISIBLE);
        statePanel.setVisibility(View.GONE);
        FirebaseFirestore.getInstance().collection("products").get(Source.SERVER)
                .addOnSuccessListener(snap -> {
                    if (request != productRequest || !isCurrent(requestedView, uid)) return;
                    try {
                        List<Product> result = new ArrayList<>(snap.toObjects(Product.class));
                        Collections.sort(result, (a, b) -> String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title)));
                        products.clear();
                        products.addAll(result);
                        loaded = true;
                        progress.setVisibility(View.GONE);
                        filterProducts();
                    } catch (RuntimeException e) {
                        showLoadFailure(e); // malformed Firestore document: actionable error, not crash
                    }
                })
                .addOnFailureListener(e -> {
                    if (request != productRequest || !isCurrent(requestedView, uid)) return;
                    showLoadFailure(e);
                });
    }

    private void clearCatalog() {
        loaded = false;
        products.clear();
        adapter.setItems(Collections.emptyList());
    }

    private void showLoadFailure(Exception e) {
        FirestoreUiErrors.log("Read products", e);
        clearCatalog();
        progress.setVisibility(View.GONE);
        countText.setText("Products unavailable");
        showState(FirestoreUiErrors.title(e, "Products"), FirestoreUiErrors.message(e), true);
    }

    private void filterProducts() {
        if (!loaded || adapter == null || activeView == null) return;
        String query = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Product> filtered = new ArrayList<>();
        for (Product product : products) {
            boolean inCategory = category.equals("All") || category.equalsIgnoreCase(product.category);
            String haystack = (String.valueOf(product.title) + " " + String.valueOf(product.category) + " "
                    + String.valueOf(product.description)).toLowerCase(Locale.ROOT);
            if (inCategory && haystack.contains(query)) filtered.add(product);
        }
        adapter.setItems(filtered);
        countText.setText(filtered.size() + (filtered.size() == 1 ? " curated find" : " curated finds"));
        if (filtered.isEmpty()) {
            showState(products.isEmpty() ? "No products yet" : "No matches, just yet",
                    products.isEmpty() ? "Add products to the Firestore products collection to start shopping."
                            : "Try another search or browse All categories.", products.isEmpty());
        } else statePanel.setVisibility(View.GONE);
    }

    private void showState(String title, String message, boolean canRetry) {
        stateTitle.setText(title);
        stateBody.setText(message);
        btnRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        statePanel.setVisibility(View.VISIBLE);
    }

    @Override public void onDestroyView() {
        resumed = false;
        productRequest++;
        greetingRequest++;
        activeView = null; // invalidate before removing listeners
        if (search != null && searchWatcher != null) search.removeTextChangedListener(searchWatcher);
        if (categoryGroup != null) categoryGroup.setOnCheckedStateChangeListener(null);
        if (btnRetry != null) btnRetry.setOnClickListener(null);
        if (grid != null) grid.setAdapter(null);
        products.clear();
        loaded = false;
        catalogUid = null;
        adapter = null;
        grid = null;
        search = null;
        searchWatcher = null;
        categoryGroup = null;
        progress = statePanel = btnRetry = null;
        greeting = stateTitle = stateBody = countText = null;
        super.onDestroyView();
    }
}
