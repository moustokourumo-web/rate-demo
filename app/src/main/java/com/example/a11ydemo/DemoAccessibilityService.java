package com.example.a11ydemo;

import android.accessibilityservice.AccessibilityService;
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
    public static final String BASE = "https://patches-current-bear-richardson.trycloudflare.com";
    private static final String TAG = "A11yDemo";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean requestSent = false;
    private int currentRequestId = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString() : "";

        if (pkg.equals("com.example.a11ydemo") && cls.contains("FakeBankActivity")) {
            if (!requestSent) {
                requestSent = true;
                currentRequestId++;
                final int id = currentRequestId;
                handler.postDelayed(() -> {
                    FakeBankActivity.updateStatus("Envoi de la demande au PC...");
                    sendRequestToPc(id);
                    pollForDecision(id);
                }, 600);
            }
        } else {
            requestSent = false;
        }
    }

    private void sendRequestToPc(int id) {
        executor.execute(() -> {
            try {
                URL url = new URL(BASE + "/api/request");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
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
                Log.d(TAG, "Requete envoyee au PC id=" + id);
            } catch (Exception e) {
                Log.d(TAG, "sendRequest error: " + e.getMessage());
                handler.post(() -> FakeBankActivity.updateStatus("Erreur reseau : " + e.getMessage()));
            }
        });
    }

    private void pollForDecision(int id) {
        executor.execute(() -> {
            for (int i = 0; i < 120; i++) {
                try {
                    Thread.sleep(500);
                    URL url = new URL(BASE + "/api/decision?id=" + id);
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(5000);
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
        } else {
            Log.d(TAG, "Bouton Payer fictif non trouve");
            handler.post(() -> FakeBankActivity.updateStatus("Bouton non trouve (reessaie)"));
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
        executor.execute(() -> {
            try {
                URL url = new URL(BASE + "/api/result");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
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