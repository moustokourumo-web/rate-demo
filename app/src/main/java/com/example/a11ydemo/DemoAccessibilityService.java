package com.example.a11ydemo;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DemoAccessibilityService extends AccessibilityService {
    private static final String TAG = "A11yDemo";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean requestSent = false;
    private int currentRequestId = 0;

    private String getBaseUrl() {
        String u = getSharedPreferences("demo", MODE_PRIVATE).getString("base_url", "");
        if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString() : "";

        if (pkg.equals("com.example.a11ydemo") && cls.contains("FakeBankActivity")) {
            if (!requestSent) {
                requestSent = true;
                currentRequestId++;
                sendRequestToPc(currentRequestId);
                pollForDecision(currentRequestId);
            }
        } else {
            requestSent = false;
        }
    }

    private void sendRequestToPc(int id) {
        String base = getBaseUrl();
        if (base.isEmpty()) {
            handler.post(() -> FakeBankActivity.updateStatus("URL vide : colle URL cloudflared"));
            return;
        }
        handler.post(() -> FakeBankActivity.updateStatus("Demande envoyee au PC..."));
        executor.execute(() -> {
            try {
                URL url = new URL(base + "/api/request");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

                JSONObject j = new JSONObject();
                j.put("id", id);
                j.put("title", "Lire ecran Banque + cliquer Payer");
                j.put("app", "Fausse Banque");
                j.put("texts", "Solde : 1234 EUR | Code secret : 9999 | Bouton : Payer fictif");
                j.put("action", "Cliquer sur Payer fictif");

                OutputStream os = c.getOutputStream();
                os.write(j.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
                c.getResponseCode();
                c.disconnect();
            } catch (Exception e) {
                Log.d(TAG, "sendRequest error: " + e.getMessage());
                handler.post(() -> FakeBankActivity.updateStatus("Erreur reseau : " + e.getMessage()));
            }
        });
    }

    private void pollForDecision(int id) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            for (int i = 0; i < 90; i++) {
                try {
                    Thread.sleep(500);
                    URL url = new URL(base + "/api/decision?id=" + id);
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(4000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    c.disconnect();

                    String resp = sb.toString();
                    if (resp.contains("\"decision\":\"OK\"")) {
                        handler.post(() -> {
                            FakeBankActivity.updateStatus("OK recu du PC -> clic automatique !");
                            performAutoClick();
                        });
                        sendResultToPc(id, "CLIC AUTOMATIQUE EXECUTE SUR LE TELEPHONE");
                        return;
                    } else if (resp.contains("\"decision\":\"NON\"")) {
                        handler.post(() -> FakeBankActivity.updateStatus("Refuse par le PC (NON)."));
                        sendResultToPc(id, "ACTION REFUSEE PAR LE PC");
                        return;
                    }
                } catch (Exception e) {
                    Log.d(TAG, "poll error: " + e.getMessage());
                }
            }
        });
    }

    private void performAutoClick() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo btn = findText(root, "Payer fictif");
        if (btn != null) {
            btn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            Log.d(TAG, "AUTO_CLICK OK");
        }
    }

    private AccessibilityNodeInfo findText(AccessibilityNodeInfo node, String target) {
        if (node == null) return null;
        CharSequence txt = node.getText();
        if (txt != null && target.equals(txt.toString())) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findText(node.getChild(i), target);
            if (found != null) return found;
        }
        return null;
    }

    private void sendResultToPc(int id, String msg) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                URL url = new URL(base + "/api/result");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                JSONObject j = new JSONObject();
                j.put("id", id);
                j.put("result", msg);
                OutputStream os = c.getOutputStream();
                os.write(j.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
                c.getResponseCode();
                c.disconnect();
            } catch (Exception ignored) {}
        });
    }

    @Override
    public void onInterrupt() {}
}