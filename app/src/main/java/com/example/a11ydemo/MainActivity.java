package com.example.a11ydemo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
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
    private TextView tvA11yStatus;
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

    private final ActivityResultLauncher<Intent> mirrorLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent svc = new Intent(this, ScreenStreamService.class);
                    svc.putExtra("resultCode", result.getResultCode());
                    svc.putExtra("data", result.getData());
                    startForegroundService(svc);
                    Toast.makeText(this, "Miroir ecran demarre !", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Miroir refuse", Toast.LENGTH_SHORT).show();
                }
            });

    private String normalizeUrl(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://" + s;
        return s;
    }

    private boolean isAccessibilityEnabled() {
        int enabled = 0;
        try {
            enabled = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
        } catch (Exception ignored) {}
        if (enabled != 1) return false;
        String service = getPackageName() + "/" + DemoAccessibilityService.class.getName();
        String setting = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (setting == null) return false;
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(setting);
        while (splitter.hasNext()) {
            if (splitter.next().equalsIgnoreCase(service)) return true;
        }
        return false;
    }

    private void refreshStatus() {
        boolean ok = isAccessibilityEnabled();
        if (ok) {
            tvA11yStatus.setText("Accessibilite : ACTIVE (clics a distance OK)");
            tvA11yStatus.setTextColor(0xFF22C55E);
        } else {
            tvA11yStatus.setText("Accessibilite : NON ACTIVE");
            tvA11yStatus.setTextColor(0xFFEF4444);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("demo", MODE_PRIVATE);
        etUrl = findViewById(R.id.etBaseUrl);
        tvA11yStatus = findViewById(R.id.tvA11yStatus);
        etUrl.setText(prefs.getString("base_url", ""));

        findViewById(R.id.btnScanQr).setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Scanne le QR code du PC");
            options.setBeepEnabled(true);
            options.setOrientationLocked(false);
            qrLauncher.launch(options);
        });

        findViewById(R.id.btnSaveTest).setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            etUrl.setText(u);
            prefs.edit().putString("base_url", u).apply();
            testConnection(u);
        });

        findViewById(R.id.btnRestrictedGuide).setOnClickListener(v -> showRestrictedSettingsGuide());

        findViewById(R.id.btnOpenA11y).setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        findViewById(R.id.btnStartMirror).setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (mpm != null) {
                mirrorLauncher.launch(mpm.createScreenCaptureIntent());
            }
        });

        findViewById(R.id.btnBank).setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            if (!isAccessibilityEnabled()) {
                Toast.makeText(this, "Active d'abord l'accessibilite (bouton 1)", Toast.LENGTH_LONG).show();
                return;
            }
            startActivity(new Intent(this, FakeBankActivity.class));
        });
    }

    private void openAppDetails() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        i.setData(Uri.parse("package:" + getPackageName()));
        startActivity(i);
    }

    private void showRestrictedSettingsGuide() {
        new AlertDialog.Builder(this)
                .setTitle("Parametres restreints")
                .setMessage("1. Ouvrir Infos Appli\n2. 3 points en haut a droite\n3. Autoriser les parametres restreints")
                .setPositiveButton("Ouvrir Infos Appli", (d, w) -> openAppDetails())
                .setNegativeButton("Fermer", null)
                .show();
    }

    private void testConnection(String base) {
        if (base.isEmpty()) return;
        ex.execute(() -> {
            try {
                URL url = new URL(base + "/api/state");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                while (c.getInputStream().read() != -1) {}
                int code = c.getResponseCode();
                c.disconnect();
                runOnUiThread(() -> Toast.makeText(this, "PC OK : HTTP " + code, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }
}