package com.example.a11ydemo;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private final ExecutorService ex = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        findViewById(R.id.btnOpenA11y).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        );

        findViewById(R.id.btnBank).setOnClickListener(v ->
                startActivity(new Intent(this, FakeBankActivity.class))
        );

        findViewById(R.id.btnTestPc).setOnClickListener(v -> testConnection());
    }

    private void testConnection() {
        Toast.makeText(this, "Test en cours...", Toast.LENGTH_SHORT).show();
        ex.execute(() -> {
            try {
                URL url = new URL(DemoAccessibilityService.BASE + "/api/request");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

                JSONObject j = new JSONObject();
                j.put("id", 999);
                j.put("title", "TEST CONNEXION PC");
                j.put("app", "Test manuel");
                j.put("texts", "Ceci est un test depuis le telephone");
                j.put("action", "Aucune (test)");

                OutputStream os = c.getOutputStream();
                os.write(j.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
                int code = c.getResponseCode();
                c.disconnect();

                runOnUiThread(() -> Toast.makeText(this,
                        "PC repond : HTTP " + code + " (regarde le tableau de bord PC)",
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }
}