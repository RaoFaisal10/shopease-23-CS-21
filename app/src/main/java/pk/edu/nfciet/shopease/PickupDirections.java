package pk.edu.nfciet.shopease;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.content.ActivityNotFoundException;
import java.util.Locale;
final class PickupDirections {
    static void open(Activity activity,double lat,double lng,String label){
        if(!PickupPoint.validCoordinates(lat,lng))return;
        String dest=String.format(Locale.US,"%.6f,%.6f",lat,lng);
        Intent maps=new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+dest+"?q="+Uri.encode(dest+"("+label+")")));
        try{activity.startActivity(maps);return;}catch(ActivityNotFoundException ignored){}
        Intent web=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/dir/?api=1&destination="+Uri.encode(dest)+"&hl=en"));
        try{activity.startActivity(web);}catch(ActivityNotFoundException ignored){AppUi.message(activity,"No map or browser app available.");}
    }
}
