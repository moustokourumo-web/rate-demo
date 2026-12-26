package com.example.a11ydemo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;

import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private EditText etUrl;
    private SharedPreferences prefs;

    private final ActivityResultLauncher<ScanOptions> qrLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    String u = normalizeUrl(result.getContents());
                    etUrl.setText(u);
                    prefs.edit().putString("base_url", u).apply();
                    Toast.makeText(this, "URL enregistree !", Toast.LENGTH_SHORT).show();
                    testConnection(u);
                }
            });

    private String normalizeUrl(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = "https://" + s;
        }
        return s;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("demo", MODE_PRIVATE);
        etUrl = findViewById(R.id.etBaseUrl);
        etUrl.setText(prefs.getString("base_url", ""));

        Button btnScan = findViewById(R.id.btnScanQr);
        btnScan.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Scanne le QR code du PC");
            options.setBeepEnabled(true);
            options.setOrientationLocked(false);
            qrLauncher.launch(options);
        });

        Button btnSaveTest = findViewById(R.id.btnSaveTest);
        btnSaveTest.setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            etUrl.setText(u);
            prefs.edit().putString("base_url", u).apply();
            testConnection(u);
        });

        Button btnA11y = findViewById(R.id.btnOpenA11y);
        btnA11y.setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        Button btnBank = findViewById(R.id.btnBank);
        btnBank.setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            startActivity(new Intent(this, FakeBankActivity.class));
        });
    }

    private void testConnection(String base) {
        if (base.isEmpty()) {
            Toast.makeText(this, "URL vide", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Test en cours...", Toast.LENGTH_SHORT).show();
        ex.execute(() -> {
            try {
                URL url = new URL(base + "/api/state");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                int code = c.getResponseCode();
                c.disconnect();
                runOnUiThread(() -> Toast.makeText(this,
                        "PC OK : HTTP " + code, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }
}