package com.example.testapk;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("Hello depuis Test APK (GitHub Actions)");
        tv.setTextSize(20f);
        tv.setGravity(Gravity.CENTER);
        setContentView(tv);
    }
}