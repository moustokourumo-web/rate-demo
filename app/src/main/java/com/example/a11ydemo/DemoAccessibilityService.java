package com.example.a11ydemo;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DemoAccessibilityService extends AccessibilityService {
    private static final String TAG = "A11yDemo";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastRequestTime = 0;
    private long lastScreenTime = 0;
    private int currentRequestId = 0;
    private volatile boolean running = false;

    private String getBaseUrl() {
        String u = getSharedPreferences("demo", MODE_PRIVATE).getString("base_url", "");
        u = u.trim();
        if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = true;
        sendAppsToPc();
        startCommandPoller();
    }

    private void sendAppsToPc() {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                PackageManager pm = getPackageManager();
                Intent intent = new Intent(Intent.ACTION_MAIN);
                intent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
                JSONArray arr = new JSONArray();
                for (ResolveInfo ri : list) {
                    JSONObject o = new JSONObject();
                    o.put("name", ri.loadLabel(pm).toString());
                    o.put("package", ri.activityInfo.packageName);
                    arr.put(o);
                }
                JSONObject body = new JSONObject();
                body.put("apps", arr);

                URL url = new URL(base + "/api/apps");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                OutputStream os = c.getOutputStream();
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
                c.getResponseCode();
                c.disconnect();
            } catch (Exception e) {
                Log.d(TAG, "sendApps error: " + e.getMessage());
            }
        });
    }

    private void startCommandPoller() {
        executor.execute(() -> {
            while (running) {
                try {
                    Thread.sleep(1500);
                    String base = getBaseUrl();
                    if (base.isEmpty()) continue;

                    URL url = new URL(base + "/api/command");
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(4000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    c.disconnect();

                    String resp = sb.toString().trim();
                    if (resp.isEmpty() || resp.equals("{}") || resp.contains("\"action\":null")) continue;

                    JSONObject cmd = new JSONObject(resp);
                    String action = cmd.optString("action", "");
                    if ("OPEN_APP".equals(action)) {
                        String pkg = cmd.optString("package", "");
                        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(launch);
                        }
                    } else if ("HOME".equals(action)) {
                        performGlobalAction(GLOBAL_ACTION_HOME);
                    } else if ("BACK".equals(action)) {
                        performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                } catch (Exception e) {
                    Log.d(TAG, "poller: " + e.getMessage());
                }
            }
        });
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString() : "";

        StringBuilder sb = new StringBuilder();
        if (event.getText() != null) {
            for (CharSequence t : event.getText()) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(t);
            }
        }
        String text = sb.toString();

        long now = System.currentTimeMillis();
        if (now - lastScreenTime > 600) {
            lastScreenTime = now;
            sendScreenToPc(pkg, cls, text);
        }

        if (pkg.equals("com.example.a11ydemo") && cls.contains("FakeBankActivity")) {
            if (now - lastRequestTime > 2500) {
                lastRequestTime = now;
                currentRequestId++;
                final int id = currentRequestId;
                handler.postDelayed(() -> {
                    FakeBankActivity.updateStatus("Envoi de la demande au PC...");
                    sendRequestToPc(id);
                    pollForDecision(id);
                }, 500);
            }
        }
    }

    private void sendScreenToPc(String pkg, String cls, String text) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                JSONObject j = new JSONObject();
                j.put("pkg", pkg);
                j.put("class", cls);
                j.put("text", text);
                URL url = new URL(base + "/api/screen");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                OutputStream os = c.getOutputStream();
                os.write(j.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
                c.getResponseCode();
                c.disconnect();
            } catch (Exception ignored) {}
        });
    }

    private void sendRequestToPc(int id) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                URL url = new URL(base + "/api/request");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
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
                Log.d(TAG, "sendRequest: " + e.getMessage());
            }
        });
    }

    private void pollForDecision(int id) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            for (int i = 0; i < 120; i++) {
                try {
                    Thread.sleep(500);
                    URL url = new URL(base + "/api/decision?id=" + id);
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(6000);
                    c.setReadTimeout(6000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    c.disconnect();

                    String resp = sb.toString();
                    if (resp.contains("\"decision\":\"OK\"")) {
                        handler.post(() -> {
                            FakeBankActivity.updateStatus("OK recu -> clic automatique !");
                            performAutoClick();
                        });
                        sendResultToPc(id, "CLIC AUTOMATIQUE EXECUTE SUR LE TELEPHONE");
                        return;
                    } else if (resp.contains("\"decision\":\"NON\"")) {
                        handler.post(() -> FakeBankActivity.updateStatus("Refuse par le PC (NON)."));
                        sendResultToPc(id, "ACTION REFUSEE PAR LE PC");
                        return;
                    }
                } catch (Exception ignored) {}
            }
        });
    }

    private void performAutoClick() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo btn = findText(root, "Payer fictif");
        if (btn != null) btn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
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
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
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
    @Override
    public boolean onUnbind(Intent intent) {
        running = false;
        return super.onUnbind(intent);
    }
}