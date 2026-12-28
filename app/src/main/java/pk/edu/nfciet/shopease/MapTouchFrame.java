package pk.edu.nfciet.shopease;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;
/** Let map gestures pan the map rather than scrolling the parent form. */
public final class MapTouchFrame extends FrameLayout {
    public MapTouchFrame(Context c,AttributeSet attrs){super(c,attrs);}
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(getParent()!=null){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)getParent().requestDisallowInterceptTouchEvent(true);
            if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL)getParent().requestDisallowInterceptTouchEvent(false);
        }
        return super.dispatchTouchEvent(event);
    }
}
