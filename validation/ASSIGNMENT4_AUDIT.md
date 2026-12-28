# Assignment 4 manual audit — native ShopEase 4.2.1
Baseline: exact previous v4.1.0 native ZIP. Existing Firebase client configuration, catalog, profile, cart, orders, settings, notifications, backend and original design retained. No Git or Firebase changes performed remotely. All results below are source-level evidence unless explicitly marked runtime.

| Manual criterion | Marks | Implementation / evidence |
|---|---:|---|
| Step 1: Delivery choice and Firestore list | 15 | CheckoutActivity switches address/pickup UI, PickupActivity reads pickupPoints; seed script validates Clock Tower, D Ground, Susan Road. Actual Firebase collection/read pending local verification. |
| Step 2: Map, markers, protected key | 15 | StoreMap uses native Google Maps SDK 20.1.0 MapView (programmatic equivalent to SupportMapFragment for provider switching) and Appendix B osmdroid 6.1.20. One marker per record; fit bounds; zoom; correct location center. OSM when no key. Google key only from local.properties or Gradle property. Real tiles pending device verification. |
| Step 3: Location | 20 | Coarse/fine explicit request; allow approximate or precise; balanced one-shot getCurrentLocation; denied/no fix handled; Google blue dot layer or OSM location marker; status with accuracy. No background location permission. Device permission cases pending. |
| Step 4: Nearest and directions | 15 | Location.distanceBetween for each point; nearest-first sorting and highlight; camera fit user and nearest; geo: intent and browser fallback. Device verification pending. |
| Step 5: Select and save | 15 | Marker bubble or row returns result; checkout requires point, validates against Firestore, pickup fee zero; pickupPoint id/name/address/GeoPoint/customerName/customerPhone; home preserves shipping details and requires complete saved address. Transaction and stale selection handling. Real Firebase write pending. |
| UI quality | 5 | Native current light/dark scheme, shared screen states, interactive map with attribution, responsive map layout. Device visual review pending. |
| Git and report | 15 | Intentionally not executed per user instructions. Requires assignment-4 branch, five exact commit messages listed below, merged PR, v4.0 release with APK, one-page report and submission. |
| Bonus | +5 | Pickup-specific notification and live name/address search preserved; checkout selection survives rotation. |

## Store enhancements beyond rubric
- Same full-screen AddressMapActivity via Profile and Checkout; OSM works without separately setting up Google credentials; Google provider available when correctly configured.
- Map selection returns coordinates and best-effort English Android Geocoder results. A new pin cannot silently retain an unrelated old street/city. User can correct or complete the fields; manual entry remains supported.
- Existing private address book, default, edit, delete, legacy address migration, strict checkout and authenticated order history retained.
- All product, cart and order code left in place. Not a commercial fulfillment system: no payment gateway, no trusted backend stock reservation, no live deployment.

## Final Git/report milestone (not performed)
Manual requires these exact ordered commit messages:
1. `chore(pickup): add delivery choice and pickup points list`
2. `feat(map): show pickup points on a Google map`
3. `feat(location): ask permission and show user location`
4. `feat(pickup): find nearest pickup point and open directions`
5. `feat(checkout): choose pickup point and save it with the order`

Use same repository and assignment-4 branch; each commit must build. Merge PR, publish v4.0 release with shopease-23-CS-21-v4.0.apk, then complete the provided A4 report using real screenshots and links. The 4.2.1 app revision can be the final code but the assignment tag stays v4.0 as requested by the manual. Do not fabricate commit history, test results or links. Wait for user authorization.

## Verification
- 4.2.1 compiler hotfix: IConfigurationProvider declaration matches osmdroid API; removed deprecated AGP dependency constraint exclusion opt-out. Targeted type-check against a signature model passed with negative control; not the Android AAR compile.
- 45/45 source/resource checks, including Java grammar parser for 43 files and XML parsing for 72 files.
- 70 JVM assertions passed (6 pricing, 17 pickup/order, 35 address/checkout/profile, 12 address pin cases).
- Validated 3 seed records with dry run; no changes to Firestore.
- Rules fixture syntax checked; emulator rule execution not available.
- Gradle :app:assembleDebug attempted; network/DNS failure while downloading Gradle 9.6.0, prior to Android compile. No Android SDK/emulator present here. No claim that the APK or Google/OSM tiles have been device-tested. Follow DEVICE_CHECKLIST.md.
