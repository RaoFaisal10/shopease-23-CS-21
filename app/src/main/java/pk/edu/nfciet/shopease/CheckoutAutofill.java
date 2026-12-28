package pk.edu.nfciet.shopease;

/** Tracks explicit edits (including intentional clearing) independently for each field. */
final class CheckoutAutofill {
    static final int FIELD_COUNT = 4;
    private int editedMask;
    CheckoutAutofill(int restoredMask) { editedMask = restoredMask & 15; }
    void edited(int field) { editedMask |= 1 << field; }
    int mask() { return editedMask; }
    boolean shouldFill(int field, String current, String saved) {
        return (editedMask & (1 << field)) == 0 && (current == null || current.isEmpty())
                && saved != null && !saved.trim().isEmpty();
    }
}
