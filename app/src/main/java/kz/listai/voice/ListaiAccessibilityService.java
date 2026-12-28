package kz.listai.voice;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;

public class ListaiAccessibilityService extends AccessibilityService {
    private static volatile ListaiAccessibilityService instance;
    @Override protected void onServiceConnected() { super.onServiceConnected(); instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }

    public static boolean swipe(String direction) {
        ListaiAccessibilityService service = instance;
        if (service == null) return false;
        android.util.DisplayMetrics dm = service.getResources().getDisplayMetrics();
        float x = dm.widthPixels / 2f, y = dm.heightPixels / 2f;
        Path path = new Path();
        switch (direction) {
            case "up": path.moveTo(x, y + dm.heightPixels * .22f); path.lineTo(x, y - dm.heightPixels * .22f); break;
            case "down": path.moveTo(x, y - dm.heightPixels * .22f); path.lineTo(x, y + dm.heightPixels * .22f); break;
            case "left": path.moveTo(x + dm.widthPixels * .22f, y); path.lineTo(x - dm.widthPixels * .22f, y); break;
            case "right": path.moveTo(x - dm.widthPixels * .22f, y); path.lineTo(x + dm.widthPixels * .22f, y); break;
            default: return false;
        }
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 350)).build();
        return service.dispatchGesture(gesture, null, null);
    }

    public static boolean back() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_BACK);
    }
    public static boolean home() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_HOME);
    }
}
