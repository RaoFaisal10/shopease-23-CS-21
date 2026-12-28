import { readFile } from "node:fs/promises";
import { before, after, test } from "node:test";
import { initializeTestEnvironment, assertSucceeds, assertFails } from "@firebase/rules-unit-testing";
import { doc, setDoc, getDoc, GeoPoint } from "firebase/firestore";
// Guard against any accidental production execution.
if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Set FIRESTORE_EMULATOR_HOST to a local emulator; never use the real Firebase project.");
const demoProject="demo-shopease-store";
const [host,port]=process.env.FIRESTORE_EMULATOR_HOST.split(":");
if(!["localhost","127.0.0.1"].includes(host)||!Number(port))throw new Error("Only a locally running emulator is permitted.");
let env;
const saved={label:"Home",street:"House 10, Example Street",city:"Faisalabad",landmark:"",mapConfirmed:true,lat:31.4,lng:73.1};
const shipping={addressId:"home1",label:saved.label,street:saved.street,city:saved.city,landmark:"",mapConfirmed:true,
  location:new GeoPoint(saved.lat,saved.lng),name:"Test User",phone:"03001234567"};
const base={userId:"customer",items:[{productId:"test",price:4999,quantity:1}],subtotal:4999,deliveryFee:200,total:5199,
  deliveryType:"home",address:shipping,paymentMethod:"COD",status:"placed"};
before(async()=>{
 env=await initializeTestEnvironment({projectId:demoProject,firestore:{host,port:Number(port),rules:await readFile(new URL("../../firebase.rules",import.meta.url),"utf8")}});
 await env.clearFirestore();
 await env.withSecurityRulesDisabled(async c=>{
   await setDoc(doc(c.firestore(),"users/customer"),{name:"Test User",phone:"03001234567",city:"Faisalabad",address:"House 5, Example Road",deliveryAddresses:{home1:saved}});
   await setDoc(doc(c.firestore(),"users/other"),{deliveryAddresses:{other1:saved}});
   await setDoc(doc(c.firestore(),"pickupPoints/sample"),{name:"Test store",address:"Test road",lat:31.4,lng:73.1});
   await setDoc(doc(c.firestore(),"orders/old"),{userId:"customer",total:100});
 });
});
after(async()=>{if(env)await env.cleanup();});
function create(id,data,uid="customer"){return setDoc(doc(env.authenticatedContext(uid).firestore(),"orders/"+id),data);}
test("valid home address succeeds",()=>assertSucceeds(create("valid",base)));
test("blank street fails",()=>assertFails(create("empty",{...base,address:{...shipping,street:""}})));
test("missing address fails",()=>{const {address,...rest}=base;return assertFails(create("missing",rest));});
test("missing saved address id fails",()=>assertFails(create("unknown",{...base,address:{...shipping,addressId:"nonexistent"}})));
test("wrong pin fails",()=>assertFails(create("wrongPin",{...base,address:{...shipping,location:new GeoPoint(20,73)}})));
test("invalid phone fails",()=>assertFails(create("badPhone",{...base,address:{...shipping,phone:""}})));
test("wrong fee fails",()=>assertFails(create("fee",{...base,deliveryFee:0,total:4999})));
test("legacy matching profile address succeeds",()=>{
 const a={...shipping,addressId:"legacy",label:"Profile address",street:"House 5, Example Road",mapConfirmed:false};delete a.location;
 return assertSucceeds(create("legacy", {...base,address:a}));
});
test("other user's saved addresses are private",()=>assertFails(getDoc(doc(env.authenticatedContext("other").firestore(),"users/customer"))));
test("cross-user order creation denied",()=>assertFails(create("cross",base,"other")));
test("old orders remain readable by owner",()=>assertSucceeds(getDoc(doc(env.authenticatedContext("customer").firestore(),"orders/old"))));
test("old orders not readable by another user",()=>assertFails(getDoc(doc(env.authenticatedContext("other").firestore(),"orders/old"))));
test("valid pickup succeeds without home address",()=>{
 const {address,...rest}=base;
 return assertSucceeds(create("pickup",{...rest,deliveryType:"pickup",deliveryFee:0,total:4999,pickupPoint:{
   id:"sample",name:"Test store",address:"Test road",location:new GeoPoint(31.4,73.1),customerName:"Test User",customerPhone:"03001234567"}}));
});
test("cannot overwrite historical order",()=>assertFails(create("old",base)));
