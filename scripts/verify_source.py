from pathlib import Path
import xml.etree.ElementTree as etree
import re, tempfile, subprocess, textwrap, json, sys
root=Path(__file__).resolve().parents[1]
res=root/'app/src/main/res'
layout=list((res/'layout').glob('*.xml'))
all_xml=list((res).rglob('*.xml'))+[root/'app/src/main/AndroidManifest.xml']
checks=[]
def report(name,ok,detail=''):
 checks.append(dict(check=name,passed=bool(ok),detail=detail)); print(('PASS' if ok else 'FAIL'), name, detail)
for path in all_xml:
 try: etree.parse(str(path))
 except Exception as e: report('XML '+path.name,False,str(e))
report('XML parsing',len([c for c in checks if not c['passed']])==0,f'{len(all_xml)} files')
# resources
names={'string':set(),'color':set(),'drawable':set(p.stem for p in (res/'drawable').glob('*.xml')),'layout':set(p.stem for p in layout),'style':set(),'id':set()}
names['color'].update(p.stem for p in (res/'color').glob('*.xml'))
for xml in (res/'values').glob('*.xml'):
 doc=etree.parse(str(xml))
 for el in doc.getroot():
  if 'name' in el.attrib and el.tag in names:names[el.tag].add(el.attrib['name'])
for xml in all_xml:
 for node in etree.parse(str(xml)).iter():
  for val in node.attrib.values():
   for item in re.findall(r'@\+id/([a-zA-Z0-9_]+)',val):names['id'].add(item)
missing=[]
for f in all_xml:
 data=f.read_text()
 for kind,name in re.findall(r'@(?!(?:android:|\+))(string|color|drawable|layout|style|id)/([a-zA-Z0-9_.]+)',data):
  if name not in names[kind] and not (kind=="style" and name.startswith(("Widget.MaterialComponents.","TextAppearance.MaterialComponents.","ThemeOverlay.MaterialComponents."))):missing.append((f.name,kind,name))
report('Android resource references',not missing,f'{len(missing)} missing: {missing[:10]}')
java=list((root/'app/src/main/java').rglob('*.java'))
java_source='\n'.join(f.read_text() for f in java)
missing_java=[]
for kind,name in re.findall(r'(?<![.\w])R\.(string|id|drawable|layout)\.([A-Za-z_][A-Za-z_0-9]*)',java_source):
 if name not in names[kind]: missing_java.append((kind,name))
report('Java R.* resource references',not missing_java,f'{len(missing_java)} missing {missing_java}')
# Java grammar
parser_java='''import javax.tools.*;import com.sun.source.util.*;import java.nio.file.*;import java.util.*;
public class JavaSyntaxCheck {public static void main(String[] args) throws Exception {
 var compiler=ToolProvider.getSystemJavaCompiler();var diags=new DiagnosticCollector<JavaFileObject>();var mgr=compiler.getStandardFileManager(diags,null,null);var files=mgr.getJavaFileObjectsFromStrings(Arrays.asList(args));var task=(JavacTask)compiler.getTask(null,mgr,diags,Arrays.asList("-proc:none"),null,files);int n=0;for(var tree:task.parse()){n++;};var errors=diags.getDiagnostics().stream().filter(d->d.getKind()==Diagnostic.Kind.ERROR).toList();for(var d:errors){System.err.println(d);}if(!errors.isEmpty())System.exit(1);System.out.println("Parsed Java files: "+n);}}
'''
with tempfile.TemporaryDirectory() as tmp:
 p=Path(tmp)/'JavaSyntaxCheck.java';p.write_text(parser_java)
 out=subprocess.run(['java',str(p)]+[str(f) for f in java],capture_output=True,text=True)
 report('Java syntax parse',out.returncode==0,(out.stdout+out.stderr).strip()[:500])
manifest=(root/'app/src/main/AndroidManifest.xml').read_text()
report('Splash only launcher',manifest.count('android.intent.action.MAIN')==1 and 'name=".SplashActivity"' in manifest)
report('Internet permission', 'android.permission.INTERNET' in manifest)
report('Firebase auth + Firestore implemented', all(x in java_source for x in ('signInWithEmailAndPassword','sendPasswordResetEmail','createUserWithEmailAndPassword','FirebaseFirestore','signOut()')))
report('Firebase session splash routing', all(x in java_source for x in ('getCurrentUser()', 'postDelayed(navigate, 1500)')))
report('Required package name', 'pk.edu.nfciet.shopease' in (root/'app/build.gradle.kts').read_text())
# Assignment 2 source contract: do not claim live Firebase verification here.
files={x.name:x.read_text() for x in java}
for name in ('Product.java','CartItem.java','ProductAdapter.java','ProductDetailActivity.java',
             'CartAdapter.java','CartActivity.java','CheckoutActivity.java'):
 report('A2 source '+name,name in files)
required_screens=['activity_product_list.xml','activity_product_detail.xml','activity_cart.xml',
                  'activity_checkout.xml','item_product.xml','item_cart.xml']
report('A2 layouts complete',all((res/'layout'/name).exists() for name in required_screens))
report('A2 menu available',(res/'menu/menu_main.xml').exists())
report('A2 navigation registered',all(('.'+n+'"') in manifest for n in (
  'ProductDetailActivity','CartActivity','CheckoutActivity')))
source=java_source
report('Firestore product collection used','collection("products")' in source)
report('Firestore cart subcollection used',all(x in source for x in ('collection("carts")','collection("items")')))
report('Real time cart listener','addSnapshotListener(' in files.get('CartActivity.java',''))
report('Cart quantity transaction','runTransaction(' in files.get('CartActivity.java',''))
report('Atomic order and cart deletion',all(x in files.get('CheckoutActivity.java','') for x in (
 'runTransaction(', 'tx.set(', 'tx.delete(')))
report('Checkout field validation', 'DeliveryAddress.validPhone' in files.get('CheckoutActivity.java','') and '03[0-9]{9}' in files.get('DeliveryAddress.java',''))
report('Delivery pricing policy',all(x in files.get('ShopMoney.java','') for x in ('5000','200')))
report('Glide and RecyclerView dependencies',all(x in (root/'app/build.gradle.kts').read_text() for x in (
 'com.github.bumptech.glide:glide', 'androidx.recyclerview:recyclerview')))
report('Firestore rules match required collections',all(x in (root/'firebase.rules').read_text() for x in (
 '/products/{id}', '/carts/{uid}/items/{itemId}', '/orders/{orderId}')))
report('Seed contains 8 products',len(json.loads((root/'firebase/products_seed.json').read_text()))>=8)
report('Profile uses compatible switch', 'androidx.appcompat.widget.SwitchCompat' in (res/'layout/fragment_profile.xml').read_text() and 'SwitchCompat dark' in files.get('SettingsActions.java',''))
report('Profile contact save does not overwrite address book', 'data.put("city"' not in files.get('ProfileViewModel.java','') and 'data.put("address"' not in files.get('ProfileViewModel.java',''))
report('Address book and editor registered private', all('android:name=".'+a+'" android:exported="false"' in manifest for a in ('AddressBookActivity','AddressEditorActivity','AddressMapActivity')))
report('Home delivery requires selected address before submit', all(x in files.get('CheckoutActivity.java','') for x in ('CheckoutPolicy.validHome(address)','CheckoutPolicy.validHome(selectedAddress)','AddressBookData.resolve(profile.getData(),selectedAddress.id)','selectedAddress.sameSnapshot(live)')))
report('Checkout validates authoritative product stock and price', all(x in files.get('CheckoutActivity.java','') for x in ('tx.get(db.collection("products")','qty>stock','livePrice!=price')))
report('Map address location explicitly selected', all(x in files.get('AddressMapActivity.java','') for x in ('choosePin','getCurrentLocation','hasPin&&!looking','setResult(RESULT_OK')) and 'AddressBookStore.save' in files['AddressEditorActivity.java'])
report('Shared full screen address picker',all(x in files['AddressEditorActivity.java'] for x in ('AddressMapActivity.class','pickLocation.launch','AddressPinPolicy.field','AddressBookStore.save')))
report('Dual map provider selection implemented',all(x in files['StoreMap.java'] for x in ('new MapView(activity)','new org.osmdroid.views.MapView(activity)','open(preferGoogle&&BuildConfig.MAPS_CONFIGURED)','https://tile.openstreetmap.org/')))
report('OpenStreetMap attribution and identifiable agent',all(x in files['StoreMap.java'] for x in ('openstreetmap.org/copyright','setUserAgentValue','setOsmdroidTileCache')) and '© OpenStreetMap contributors' in (res/'layout/activity_address_map.xml').read_text())
report('Pickup uses map markers, location and nearest distance',all(x in files['PickupActivity.java'] for x in ('new StoreMap','Location.distanceBetween','PRIORITY_BALANCED_POWER_ACCURACY','points.sort','map.fit','map.pickups')))
report('SDK versions pinned and legacy build flags removed',all(x in (root/'app/build.gradle.kts').read_text() for x in ('play-services-maps:20.1.0','play-services-location:21.4.0','osmdroid-android:6.1.20','resValues = true')) and not any(x in (root/'gradle.properties').read_text() for x in ('android.newDsl','android.builtInKotlin','android.usesSdkInManifest.disallowed','android.r8.optimizedResourceShrinking','android.defaults.buildfeatures.resvalues')))
report('Pickup order and bonus notification contract',all(x in files['CheckoutActivity.java'] for x in ('order.put("pickupPoint",stored)','new GeoPoint(point.lat,point.lng)','stored.put("customerName",recipient)','stored.put("customerPhone",contact)')) and 'Ready for pickup at ' in files['OrderNotifier.java'] and 'point.name+" "+point.address' in files['PickupActivity.java'])
report('Existing user document address book', 'collection("users").document(uid)' in files.get('AddressBookStore.java','') and 'deliveryAddresses' in files.get('AddressBookStore.java',''))
report('Google maps key kept local', 'rootProject.file("local.properties")' in (root/'app/build.gradle.kts').read_text() and 'local.properties' in (root/'.gitignore').read_text())
# Regression checks for the actual Android Studio javac failure reported on 4.2.0.
map_source=files['StoreMap.java']
report('osmdroid configuration provider interface', bool(re.search(r'\bIConfigurationProvider\s+c\s*=\s*Configuration\.getInstance\(\)',map_source)) and 'import org.osmdroid.config.IConfigurationProvider;' in map_source and not re.search(r'\bConfiguration\s+c\s*=',map_source))
report('Deprecated dependency constraint option removed', 'android.dependency.excludeLibraryComponentsFromConstraints' not in (root/'gradle.properties').read_text() and 'android.dependency.useConstraints=false' not in (root/'gradle.properties').read_text())
result={'passed':sum(x['passed'] for x in checks),'total':len(checks),'checks':checks}
(root/'source-verification-results.json').write_text(json.dumps(result,indent=2))
print(json.dumps({'passed':result['passed'],'total':result['total']}))
if result['passed']!=result['total']:sys.exit(1)
