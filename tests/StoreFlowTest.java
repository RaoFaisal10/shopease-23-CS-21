package pk.edu.nfciet.shopease;
import java.util.*;
public final class StoreFlowTest {
    private static int count;
    private static void check(boolean x){if(!x)throw new AssertionError("Case "+(count+1));count++;}
    private static void invalid(Runnable r){boolean caught=false;try{r.run();}catch(RuntimeException e){caught=true;}check(caught);}
    static final class Store implements ProfileViewModel.Store {
        String owner="userA"; ProfileViewModel.Completion<ProfileViewModel.Fields> load;
        ProfileViewModel.Completion<Void> save;Map<String,Object> written;
        public String currentUid(){return owner;}
        public void load(String uid,ProfileViewModel.Completion<ProfileViewModel.Fields> c){load=c;}
        public void merge(String uid,Map<String,Object> data,ProfileViewModel.Completion<Void> c){written=data;save=c;}
    }
    public static void main(String[] args){
        DeliveryAddress home=new DeliveryAddress("id-1","Home","House 12, Example Street","Faisalabad","Gate A",31.4,73.1,true);
        DeliveryAddress work=new DeliveryAddress("id-2","Work","Office 4, Example Road","Lahore","",null,null,false);
        check(home.valid()&&home.mapConfirmed);
        check(work.valid()&&!work.mapConfirmed);
        check(DeliveryAddress.from(home.id,home.toMap()).sameSnapshot(home));
        check(!CheckoutPolicy.validHome(null));
        check(!CheckoutPolicy.validHome(new DeliveryAddress("id","Home","","Faisalabad","",null,null,false)));
        check(!CheckoutPolicy.validHome(new DeliveryAddress("id","Home","House 10"," ","",null,null,false)));
        check(!CheckoutPolicy.validHome(new DeliveryAddress("bad/id","Home","House 10","Faisalabad","",null,null,false)));
        check(!CheckoutPolicy.validContact("Test",""));
        check(!CheckoutPolicy.validContact("","03001234567"));
        check(CheckoutPolicy.validContact("Test User","03001234567"));
        check(!work.toMap().containsKey("lat")&&!work.toMap().containsKey("lng"));
        check(DeliveryAddress.from("bad",Map.of("label","Home","street","House 10","city","Lahore","mapConfirmed",true,"lat",91,"lng",73))==null);
        Map<String,Object> profile=new HashMap<>();
        profile.put("address","Street 12, Old House");profile.put("city","Rawalpindi");
        AddressBookData legacy=new AddressBookData(profile);
        check(legacy.addresses.size()==1&&legacy.find("legacy")!=null);
        check(!legacy.find("legacy").mapConfirmed);
        profile.put("deliveryAddresses",Map.of(home.id,home.toMap(),work.id,work.toMap()));
        profile.put("defaultAddressId",work.id);
        AddressBookData book=new AddressBookData(profile);
        check(book.addresses.size()==3&&book.addresses.get(0).id.equals(work.id));
        check(AddressBookData.resolve(profile,home.id).sameSnapshot(home));
        check(AddressBookData.resolve(profile,"missing")==null);
        check(AddressBookData.resolve(profile,"legacy").sameSnapshot(legacy.find("legacy")));
        check(!home.sameSnapshot(work));
        check(new AddressBookData(Map.of("city","Lahore","address"," ")).addresses.isEmpty());
        check(CheckoutPolicy.total(false,4999)==5199);
        check(CheckoutPolicy.total(false,5000)==5000);
        check(CheckoutPolicy.total(true,4999)==4999);
        check(CheckoutPolicy.lineTotal(4999,2)==9998);
        invalid(()->CheckoutPolicy.lineTotal(Long.MAX_VALUE,2));
        invalid(()->CheckoutPolicy.total(false,0));
        check(CheckoutPolicy.positiveInteger(1.5)==null&&CheckoutPolicy.positiveInteger(-1)==null&&CheckoutPolicy.positiveInteger("1")==null);
        ProfileViewModel model=new ProfileViewModel();Store store=new Store();model.initialize(store);
        model.session("userA","test@example.invalid");check(model.state==ProfileViewModel.State.LOADING);
        store.load.done(new ProfileViewModel.Fields("Test","03001234567","Lahore","House 10"),null);
        check(model.editable()&&model.state==ProfileViewModel.State.READY);
        model.save(new ProfileViewModel.Fields("Test User","03001234567","Lahore","House 10"));
        check(store.written.size()==2&&store.written.containsKey("name")&&store.written.containsKey("phone"));
        check(!store.written.containsKey("address")&&!store.written.containsKey("city")&&!store.written.containsKey("deliveryAddresses"));
        store.save.done(null,null);check(model.state==ProfileViewModel.State.SAVED);
        model.save(new ProfileViewModel.Fields("","abc","",""));check(model.state==ProfileViewModel.State.READY&&model.nameError!=null&&model.phoneError!=null);
        store.owner="userB";model.session("userB","other@example.invalid");check(model.state==ProfileViewModel.State.LOADING&&model.fields.name.isEmpty());
        var stale=store.load;store.owner=null;model.session(null,null);stale.done(new ProfileViewModel.Fields("Private","03001234567","",""),null);
        check(model.state==ProfileViewModel.State.SIGNED_OUT&&model.fields.name.isEmpty());
        System.out.println("PASS: address book, strict checkout and profile lifecycle ("+count+" checks)");
    }
}
