package pk.edu.nfciet.shopease;

import android.content.Intent;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.*;
import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.MapEventsOverlay;
import java.io.File;
import java.util.List;

/** One interactive map surface, with independent provider lifecycle and explicit attribution. */
final class StoreMap {
    interface Events {
        void ready();
        void choose(double lat,double lng);
        void selectPickup(PickupPoint point);
    }
    private final AppCompatActivity activity;
    private final FrameLayout frame;
    private final TextView provider, attribution;
    private final Events events;
    private final boolean picker;
    private MapView googleView;
    private GoogleMap google;
    private org.osmdroid.views.MapView osm;
    private boolean started,resumed,closed,useGoogle;
    private int generation;
    private org.osmdroid.views.overlay.Marker osmPin;
    private android.location.Location pickupFix;
    private Marker googlePin;
    private double cameraLat=31.4187,cameraLng=73.0791,cameraZoom=12;
    StoreMap(AppCompatActivity activity,FrameLayout frame,TextView provider,TextView attribution,
             boolean picker,boolean preferGoogle,Events events){
        this.activity=activity;this.frame=frame;this.provider=provider;this.attribution=attribution;
        this.picker=picker;this.events=events;
        provider.setOnClickListener(v->{if(BuildConfig.MAPS_CONFIGURED){rememberCamera();open(!useGoogle);}else AppUi.message(activity,"OpenStreetMap is active. Google Maps requires a configured Maps SDK key.");});
        open(preferGoogle&&BuildConfig.MAPS_CONFIGURED);
    }
    boolean isGoogle(){return useGoogle;}
    private void rememberCamera(){
        if(google!=null){CameraPosition p=google.getCameraPosition();cameraLat=p.target.latitude;cameraLng=p.target.longitude;cameraZoom=p.zoom;}
        if(osm!=null){cameraLat=osm.getMapCenter().getLatitude();cameraLng=osm.getMapCenter().getLongitude();cameraZoom=osm.getZoomLevelDouble();}
    }
    private void open(boolean googleProvider){
        disposeProvider();useGoogle=googleProvider;int token=++generation;
        provider.setText(useGoogle?"Google Maps · switch to OpenStreetMap":BuildConfig.MAPS_CONFIGURED?"OpenStreetMap · switch to Google Maps":"OpenStreetMap");
        attribution.setVisibility(useGoogle?View.GONE:View.VISIBLE);
        attribution.setOnClickListener(v->{try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright")));}catch(RuntimeException e){AppUi.message(activity,"© OpenStreetMap contributors — openstreetmap.org/copyright");}});
        if(useGoogle){
            try{
                googleView=new MapView(activity);frame.addView(googleView,new FrameLayout.LayoutParams(-1,-1));googleView.onCreate(null);
                if(started)googleView.onStart();if(resumed)googleView.onResume();
                googleView.getMapAsync(map->{
                    if(closed||token!=generation)return;
                    google=map;
                    map.getUiSettings().setZoomControlsEnabled(true);map.getUiSettings().setMapToolbarEnabled(false);
                    map.getUiSettings().setMyLocationButtonEnabled(false);
                    boolean dark=(activity.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
                    if(dark)map.setMapStyle(new MapStyleOptions("[{\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#192638\"}]},{\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#b4c0d2\"}]},{\"elementType\":\"labels.text.stroke\",\"stylers\":[{\"color\":\"#101827\"}]}]"));
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(cameraLat,cameraLng),(float)cameraZoom));
                    if(picker){
                        map.setOnMapClickListener(p->events.choose(p.latitude,p.longitude));
                        map.setOnMapLongClickListener(p->events.choose(p.latitude,p.longitude));
                        map.setOnMarkerDragListener(new GoogleMap.OnMarkerDragListener(){
                            public void onMarkerDragStart(Marker m){}
                            public void onMarkerDrag(Marker m){}
                            public void onMarkerDragEnd(Marker m){events.choose(m.getPosition().latitude,m.getPosition().longitude);}
                        });
                    }else map.setOnInfoWindowClickListener(m->{if(m.getTag() instanceof PickupPoint)events.selectPickup((PickupPoint)m.getTag());});
                    frame.post(()->{if(!closed&&generation==token)events.ready();});
                });
                return;
            }catch(RuntimeException e){open(false);return;}
        }
        try{
            IConfigurationProvider c=Configuration.getInstance();
            c.load(activity.getApplicationContext(),activity.getSharedPreferences("shopease_map",0));
            File base=new File(activity.getCacheDir(),"shopease_osm");base.mkdirs();
            File tiles=new File(base,"tiles");tiles.mkdirs();
            c.setOsmdroidBasePath(base);c.setOsmdroidTileCache(tiles);
            c.setUserAgentValue("ShopEase/4.2.1 Android (pk.edu.nfciet.shopease)");
            osm=new org.osmdroid.views.MapView(activity);
            osm.setTileSource(new XYTileSource("OpenStreetMap",0,19,256,".png",new String[]{"https://tile.openstreetmap.org/"}));
            osm.setMultiTouchControls(true);
            osm.getController().setZoom(cameraZoom);osm.getController().setCenter(new GeoPoint(cameraLat,cameraLng));
            frame.addView(osm,new FrameLayout.LayoutParams(-1,-1));if(resumed)osm.onResume();
            if(picker)osm.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver(){
                public boolean singleTapConfirmedHelper(GeoPoint p){events.choose(p.getLatitude(),p.getLongitude());return true;}
                public boolean longPressHelper(GeoPoint p){events.choose(p.getLatitude(),p.getLongitude());return true;}
            }));
            final int openToken=token;
            frame.post(()->{if(!closed&&generation==openToken)events.ready();});
        }catch(RuntimeException e){AppUi.message(activity,"Map could not start. You can still enter an address or select a pickup point.");}
    }
    void center(double lat,double lng,double zoom){
        cameraLat=lat;cameraLng=lng;cameraZoom=zoom;
        if(google!=null)google.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(lat,lng),(float)zoom));
        if(osm!=null){osm.getController().setZoom(zoom);osm.getController().animateTo(new GeoPoint(lat,lng));}
    }
    void showPin(double lat,double lng){
        if(google!=null){
            if(googlePin==null)googlePin=google.addMarker(new MarkerOptions().position(new LatLng(lat,lng)).title("Delivery location").draggable(true).icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)));
            else googlePin.setPosition(new LatLng(lat,lng));
        }
        if(osm!=null){
            if(osmPin==null){
                osmPin=new org.osmdroid.views.overlay.Marker(osm);osmPin.setTitle("Delivery location");osmPin.setIcon(pinIcon(0xfff0a438,false));
                osmPin.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER,org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);osmPin.setDraggable(true);
                osmPin.setOnMarkerDragListener(new org.osmdroid.views.overlay.Marker.OnMarkerDragListener(){
                    public void onMarkerDragStart(org.osmdroid.views.overlay.Marker m){}
                    public void onMarkerDrag(org.osmdroid.views.overlay.Marker m){}
                    public void onMarkerDragEnd(org.osmdroid.views.overlay.Marker m){GeoPoint p=m.getPosition();events.choose(p.getLatitude(),p.getLongitude());}
                });
                osm.getOverlays().add(osmPin);
            }
            osmPin.setPosition(new GeoPoint(lat,lng));osm.invalidate();
        }
    }
    private BitmapDrawable pinIcon(int color,boolean dot){
        float d=activity.getResources().getDisplayMetrics().density;int size=Math.round(38*d);
        Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(3);
        float x=size/2f,r=size*.24f,y=dot?x:size*.30f;
        p.setColor(Color.WHITE);c.drawCircle(x,y,r+2*d,p);
        p.setColor(color);
        if(!dot){Path tip=new Path();tip.moveTo(x-r*.8f,y+r*.3f);tip.lineTo(x,size*.98f);tip.lineTo(x+r*.8f,y+r*.3f);tip.close();c.drawPath(tip,p);}
        c.drawCircle(x,y,r,p);return new BitmapDrawable(activity.getResources(),b);
    }
    void pickups(List<PickupPoint> points,android.location.Location fix){
        pickupFix=fix;
        if(google!=null){
            google.clear();
            for(PickupPoint p:points){
                Marker marker=google.addMarker(new MarkerOptions().position(new LatLng(p.lat,p.lng)).title(p.name).snippet(p.address+" · Tap to select").icon(BitmapDescriptorFactory.defaultMarker(p.distance>=0&&!points.isEmpty()&&p==points.get(0)?BitmapDescriptorFactory.HUE_GREEN:BitmapDescriptorFactory.HUE_ORANGE)));
                if(marker!=null)marker.setTag(p);
            }
            if(fix!=null&&!showGoogleDot())google.addMarker(new MarkerOptions().position(new LatLng(fix.getLatitude(),fix.getLongitude())).title("Your location").anchor(.5f,.5f).icon(BitmapDescriptorFactory.fromBitmap(pinIcon(0xff2385ef,true).getBitmap())));
        }
        if(osm!=null){
            org.osmdroid.views.overlay.infowindow.InfoWindow.closeAllInfoWindowsOn(osm);
            for(org.osmdroid.views.overlay.Overlay o:osm.getOverlays())o.onDetach(osm);
            osm.getOverlays().clear();
            for(PickupPoint p:points){
                org.osmdroid.views.overlay.Marker m=new org.osmdroid.views.overlay.Marker(osm);
                m.setPosition(new GeoPoint(p.lat,p.lng));m.setTitle(p.name);m.setSnippet(p.address+" · Tap again to select");
                m.setIcon(pinIcon(p.distance>=0&&p==points.get(0)?0xff14875a:0xfff0a438,false));m.setAnchor(.5f,1f);
                m.setOnMarkerClickListener((marker,map)->{if(marker.isInfoWindowShown())events.selectPickup(p);else{org.osmdroid.views.overlay.infowindow.InfoWindow.closeAllInfoWindowsOn(map);marker.showInfoWindow();}return true;});
                // The bubble itself is also tappable, matching Google Maps.
                m.setInfoWindow(new org.osmdroid.views.overlay.infowindow.MarkerInfoWindow(org.osmdroid.library.R.layout.bonuspack_bubble,osm){
                    @Override public void onOpen(Object item){super.onOpen(item);if(getView()!=null){getView().setOnTouchListener(null);getView().setOnClickListener(v->events.selectPickup(p));}}
                });
                osm.getOverlays().add(m);
            }
            if(fix!=null){
                org.osmdroid.views.overlay.Marker m=new org.osmdroid.views.overlay.Marker(osm);
                m.setPosition(new GeoPoint(fix.getLatitude(),fix.getLongitude()));m.setIcon(pinIcon(0xff2385ef,true));m.setAnchor(.5f,.5f);m.setTitle("Your location");osm.getOverlays().add(m);
            }
            osm.invalidate();
        }
    }
    void fit(List<PickupPoint> points,android.location.Location fix){
        if(points.isEmpty()){if(fix!=null)center(fix.getLatitude(),fix.getLongitude(),15);return;}
        if(fix==null&&points.size()==1){center(points.get(0).lat,points.get(0).lng,15);return;}
        double n=-90,s=90,e=-180,w=180;
        for(PickupPoint p:points){n=Math.max(n,p.lat);s=Math.min(s,p.lat);e=Math.max(e,p.lng);w=Math.min(w,p.lng);}
        if(fix!=null){n=Math.max(n,fix.getLatitude());s=Math.min(s,fix.getLatitude());e=Math.max(e,fix.getLongitude());w=Math.min(w,fix.getLongitude());}
        if(n-s<.0002){n=Math.min(90,n+.001);s=Math.max(-90,s-.001);}
        if(e-w<.0002){e=Math.min(180,e+.001);w=Math.max(-180,w-.001);}
        final double north=n,south=s,east=e,west=w;int token=generation;
        frame.post(()->{if(closed||token!=generation||frame.getWidth()==0||frame.getHeight()==0)return;int padding=Math.min(48,Math.min(frame.getWidth(),frame.getHeight())/5);
            try{if(google!=null)google.animateCamera(CameraUpdateFactory.newLatLngBounds(new LatLngBounds(new LatLng(south,west),new LatLng(north,east)),padding));
                if(osm!=null)osm.zoomToBoundingBox(new BoundingBox(north,east,south,west),true,padding);
            }catch(RuntimeException ignored){}
        });
    }
    private boolean showGoogleDot(){
        if(google==null||pickupFix==null||!started)return false;
        boolean permitted=ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
            ||ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        if(!permitted)return false;
        try{google.setMyLocationEnabled(true);return true;}catch(SecurityException denied){return false;}
    }
    void start(){started=true;if(googleView!=null){googleView.onStart();showGoogleDot();}}
    void resume(){resumed=true;if(googleView!=null)googleView.onResume();if(osm!=null)osm.onResume();}
    void pause(){resumed=false;if(googleView!=null)googleView.onPause();if(osm!=null)osm.onPause();}
    void stop(){started=false;if(google!=null)try{google.setMyLocationEnabled(false);}catch(RuntimeException ignored){}if(googleView!=null)googleView.onStop();}
    void lowMemory(){if(googleView!=null)googleView.onLowMemory();}
    void destroy(){closed=true;generation++;disposeProvider();}
    private void disposeProvider(){
        if(googleView!=null){if(google!=null)try{google.setMyLocationEnabled(false);}catch(RuntimeException ignored){}if(resumed)googleView.onPause();if(started)googleView.onStop();googleView.onDestroy();googleView=null;google=null;googlePin=null;}
        if(osm!=null){if(resumed)osm.onPause();osm.onDetach();osm=null;osmPin=null;}
        frame.removeAllViews();
    }
}
