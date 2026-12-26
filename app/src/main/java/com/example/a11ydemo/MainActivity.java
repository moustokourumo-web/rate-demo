package com.example.a11ydemo;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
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
            tvA11yStatus.setText("Accessibilite : ACTIVE");
            tvA11yStatus.setTextColor(0xFF22C55E);
        } else {
            tvA11yStatus.setText("Accessibilite : NON ACTIVE (Etape 0 puis 1)");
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

        findViewById(R.id.btnBank).setOnClickListener(v -> {
            String u = normalizeUrl(etUrl.getText().toString());
            prefs.edit().putString("base_url", u).apply();
            if (!isAccessibilityEnabled()) {
                new AlertDialog.Builder(this)
                        .setTitle("Accessibilite non activee")
                        .setMessage("Fais Etape 0 (3 points -> Autoriser les parametres restreints) puis Etape 1 (activer le service).")
                        .setPositiveButton("Ouvrir Infos Appli", (d, w) -> openAppDetails())
                        .setNegativeButton("Ouvrir Accessibilite", (d, w) ->
                                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                        .show();
                return;
            }
            startActivity(new Intent(this, FakeBankActivity.class));
        });

        // Blocage pedagogique au premier lancement : forcer l'etape parametres restreints
        boolean ack = prefs.getBoolean("restricted_ack", false);
        if (!ack) {
            showRestrictedSettingsGuide();
        }
    }

    private void openAppDetails() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        i.setData(Uri.parse("package:" + getPackageName()));
        startActivity(i);
    }

    private void showRestrictedSettingsGuide() {
        new AlertDialog.Builder(this)
                .setTitle("Etape 0 : Parametres restreints")
                .setMessage("Android 13+ bloque les APK hors Play Store.\n\n" +
                        "1. Clique sur 'Ouvrir Infos Appli'\n" +
                        "2. En haut a droite : 3 points (⋮)\n" +
                        "3. Choisis 'Autoriser les parametres restreints'\n" +
                        "4. Valide avec code / empreinte\n" +
                        "5. Reviens ici et clique sur 'J ai autorise'")
                .setPositiveButton("Ouvrir Infos Appli", (d, w) -> openAppDetails())
                .setNegativeButton("J ai autorise / Continuer", (d, w) -> {
                    prefs.edit().putBoolean("restricted_ack", true).apply();
                    Toast.makeText(this, "Etape 0 validee. Tu peux activer l accessibilite.", Toast.LENGTH_LONG).show();
                })
                .setCancelable(false)
                .show();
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
                while (br.readLine() != null) {}
                br.close();
                int code = c.getResponseCode();
                c.disconnect();
                runOnUiThread(() -> Toast.makeText(this, "PC OK : HTTP " + code, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }
}