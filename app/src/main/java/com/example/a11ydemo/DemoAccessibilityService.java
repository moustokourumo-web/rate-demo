package com.example.a11ydemo;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import java.util.List;

public class DemoAccessibilityService extends AccessibilityService {
    private static final String TAG = "A11yDemo";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        List<CharSequence> texts = event.getText();
        Log.d(TAG, "type=" + AccessibilityEvent.eventTypeToString(event.getEventType())
                + " pkg=" + event.getPackageName()
                + " class=" + event.getClassName()
                + " text=" + texts);
    }

    @Override
    public void onInterrupt() {
        // Demo pedagogique
    }
}