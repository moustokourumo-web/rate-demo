package com.example.a11ydemo;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DemoAccessibilityService extends AccessibilityService {
    private static final String TAG = "A11yDemo";
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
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
        startCommandThread();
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
                postJson(base + "/api/apps", body);
            } catch (Exception e) {
                Log.d(TAG, "sendApps: " + e.getMessage());
            }
        });
    }

    private void postJson(String urlStr, JSONObject body) {
        try {
            URL url = new URL(urlStr);
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
            c.getResponseCode();
            c.disconnect();
        } catch (Exception ignored) {}
    }

    private void startCommandThread() {
        Thread t = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(700);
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
                    if (resp.isEmpty() || resp.equals("{}")) continue;

                    JSONObject cmd = new JSONObject(resp);
                    String action = cmd.optString("action", "");
                    String pkg = cmd.optString("package", "");
                    String text = cmd.optString("text", "");
                    if (action == null || action.isEmpty() || action.equals("null")) continue;

                    if ("OPEN_APP".equals(action)) openApp(pkg);
                    else if ("CLOSE_APP".equals(action)) closeApp(pkg);
                    else if ("HOME".equals(action)) performGlobalAction(GLOBAL_ACTION_HOME);
                    else if ("BACK".equals(action)) performGlobalAction(GLOBAL_ACTION_BACK);
                    else if ("RECENTS".equals(action)) performGlobalAction(GLOBAL_ACTION_RECENTS);
                    else if ("PLAY_MEDIA".equals(action)) clickPlayOrMedia();
                    else if ("CLICK_TEXT".equals(action)) clickByText(text);
                    else if ("SCROLL_DOWN".equals(action)) swipe(true);
                    else if ("SCROLL_UP".equals(action)) swipe(false);
                    else if ("TAP_CENTER".equals(action)) tapCenter(); else if ("TAP_XY".equals(action)) { double nx = cmd.optDouble("x", 0.5); double ny = cmd.optDouble("y", 0.5); tapNormalized(nx, ny); }
                } catch (Exception e) {
                    Log.d(TAG, "commandThread: " + e.getMessage());
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void swipe(boolean down) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float x = dm.widthPixels / 2f;
        float yStart = down ? dm.heightPixels * 0.75f : dm.heightPixels * 0.25f;
        float yEnd   = down ? dm.heightPixels * 0.25f : dm.heightPixels * 0.75f;
        Path path = new Path();
        path.moveTo(x, yStart);
        path.lineTo(x, yEnd);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 250);
        GestureDescription gesture =
                new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(gesture, null, null);
    }

        private void tapNormalized(double nx, double ny) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float x = (float) (nx * dm.widthPixels);
        float y = (float) (ny * dm.heightPixels);
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 70);
        GestureDescription gesture =
                new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(gesture, null, null);
    }

    private void tapCenter() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Path path = new Path();
        path.moveTo(dm.widthPixels / 2f, dm.heightPixels / 2f);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 80);
        GestureDescription gesture =
                new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(gesture, null, null);
    }

    private void openApp(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            }
        } catch (Exception ignored) {}
    }

    private void closeApp(String pkg) {
        try {
            performGlobalAction(GLOBAL_ACTION_HOME);
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && pkg != null && !pkg.isEmpty() && !pkg.equals(getPackageName())) {
                am.killBackgroundProcesses(pkg);
            }
        } catch (Exception ignored) {}
    }

    private void clickPlayOrMedia() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        String[] keys = {"play", "lire", "lecture", "video", "vidéo", "media", "média", "pause", "▶"};
        AccessibilityNodeInfo found = findNodeContaining(root, keys);
        if (found != null) {
            AccessibilityNodeInfo clickable = findClickableParent(found);
            if (clickable != null) clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            else found.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        } else {
            tapCenter();
        }
    }

    private void clickByText(String text) {
        if (text == null || text.trim().isEmpty()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        AccessibilityNodeInfo found = findNodeContaining(root, new String[]{text.toLowerCase(Locale.ROOT)});
        if (found != null) {
            AccessibilityNodeInfo clickable = findClickableParent(found);
            if (clickable != null) clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            else found.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
    }

    private AccessibilityNodeInfo findClickableParent(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cur = node;
        int depth = 0;
        while (cur != null && depth < 6) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
            depth++;
        }
        return null;
    }

    private AccessibilityNodeInfo findNodeContaining(AccessibilityNodeInfo node, String[] keys) {
        if (node == null) return null;
        String t = node.getText() != null ? node.getText().toString().toLowerCase(Locale.ROOT) : "";
        String d = node.getContentDescription() != null ? node.getContentDescription().toString().toLowerCase(Locale.ROOT) : "";
        for (String k : keys) {
            if (t.contains(k) || d.contains(k)) return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo r = findNodeContaining(node.getChild(i), keys);
            if (r != null) return r;
        }
        return null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString() : "";

        long now = System.currentTimeMillis();
        if (now - lastScreenTime > 500) {
            lastScreenTime = now;
            String fullText = getScreenText();
            if (fullText.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                if (event.getText() != null) {
                    for (CharSequence t : event.getText()) {
                        if (sb.length() > 0) sb.append(" | ");
                        sb.append(t);
                    }
                }
                fullText = sb.toString();
            }
            sendScreenToPc(pkg, cls, fullText);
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
                }, 400);
            }
        }
    }

    private String getScreenText() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return "";
            List<String> out = new ArrayList<>();
            collectTexts(root, out, 0);
            StringBuilder sb = new StringBuilder();
            for (String s : out) {
                s = s.trim();
                if (s.isEmpty() || sb.indexOf(s) >= 0) continue;
                if (sb.length() > 0) sb.append(" | ");
                sb.append(s);
                if (sb.length() > 500) break;
            }
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private void collectTexts(AccessibilityNodeInfo node, List<String> out, int depth) {
        if (node == null || depth > 25 || out.size() > 60) return;
        CharSequence txt = node.getText();
        if (txt != null && txt.length() > 0) out.add(txt.toString());
        CharSequence desc = node.getContentDescription();
        if (desc != null && desc.length() > 0) out.add(desc.toString());
        for (int i = 0; i < node.getChildCount(); i++) collectTexts(node.getChild(i), out, depth + 1);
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
                postJson(base + "/api/screen", j);
            } catch (Exception ignored) {}
        });
    }

    private void sendRequestToPc(int id) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                JSONObject j = new JSONObject();
                j.put("id", id);
                j.put("title", "Lire ecran Banque + cliquer Payer");
                j.put("app", "Fausse Banque");
                j.put("texts", "Solde : 1234 EUR | Code secret : 9999 | Bouton : Payer fictif");
                j.put("action", "Cliquer sur Payer fictif");
                postJson(base + "/api/request", j);
            } catch (Exception ignored) {}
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
        if (root == null) return;
        AccessibilityNodeInfo btn = findNodeContaining(root, new String[]{"payer fictif"});
        if (btn != null) btn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private void sendResultToPc(int id, String msg) {
        String base = getBaseUrl();
        if (base.isEmpty()) return;
        executor.execute(() -> {
            try {
                JSONObject j = new JSONObject();
                j.put("id", id);
                j.put("result", msg);
                postJson(base + "/api/result", j);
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