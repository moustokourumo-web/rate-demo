package com.example.a11ydemo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SharedPreferences prefs = getSharedPreferences("demo", MODE_PRIVATE);
        EditText etUrl = findViewById(R.id.etBaseUrl);
        etUrl.setText(prefs.getString("base_url", ""));

        Button btnA11y = findViewById(R.id.btnOpenA11y);
        btnA11y.setOnClickListener(v -> {
            prefs.edit().putString("base_url", etUrl.getText().toString().trim()).apply();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        Button btnBank = findViewById(R.id.btnBank);
        btnBank.setOnClickListener(v -> {
            prefs.edit().putString("base_url", etUrl.getText().toString().trim()).apply();
            startActivity(new Intent(this, FakeBankActivity.class));
        });
    }
}