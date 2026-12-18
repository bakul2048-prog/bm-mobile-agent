package com.bmcreators.mobileagent;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AgentAccessibilityService extends AccessibilityService {
    public static AgentAccessibilityService instance;
    public static volatile boolean stopped = false;

    private static final String[] BLOCKED = {
        "pay", "payment", "otp", "password", "pin", "upi", "buy now",
        "place order", "confirm payment", "send money", "পেমেন্ট", "টাকা পাঠা"
    };

    @Override
    protected void onServiceConnected() {
        instance = this;
        stopped = false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    public static boolean isBlocked(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.ROOT);
        for (String b : BLOCKED) if (t.contains(b)) return true;
        return false;
    }

    private void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null || out.size() > 600) return;
        out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            collect(node.getChild(i), out);
        }
    }

    private List<AccessibilityNodeInfo> allNodes() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) collect(root, out);
        return out;
    }

    private String nodeText(AccessibilityNodeInfo n) {
        CharSequence t = n.getText();
        if (t != null && t.length() > 0) return t.toString();
        CharSequence d = n.getContentDescription();
        return d == null ? "" : d.toString();
    }

    public String readScreen() {
        StringBuilder sb = new StringBuilder();
        for (AccessibilityNodeInfo n : allNodes()) {
            String t = nodeText(n).trim();
            if (!t.isEmpty() && sb.indexOf(t) < 0) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(t);
                if (sb.length() > 900) break;
            }
        }
        return sb.length() == 0 ? "Screen-এ পড়ার মতো লেখা পাইনি।" : sb.toString();
    }

    public String clickByText(String target) {
        if (stopped) return "বন্ধ করা আছে। আগে চালু করো।";
        if (isBlocked(target)) return "নিরাপত্তার জন্য payment/OTP/password-এ click করবো না।";
        String want = target.toLowerCase(Locale.ROOT).trim();
        AccessibilityNodeInfo best = null;
        for (AccessibilityNodeInfo n : allNodes()) {
            String t = nodeText(n).toLowerCase(Locale.ROOT).trim();
            if (t.isEmpty()) continue;
            if (t.equals(want)) { best = n; break; }
            if (best == null && t.contains(want)) best = n;
        }
        if (best == null) return "Screen-এ '" + target + "' পাইনি।";
        if (isBlocked(nodeText(best))) return "নিরাপত্তার জন্য ওই button-এ click করবো না।";
        AccessibilityNodeInfo clickable = best;
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return "'" + target + "'-এ click করলাম।";
        }
        Rect r = new Rect();
        best.getBoundsInScreen(r);
        if (r.width() > 0 && tap(r.centerX(), r.centerY())) {
            return "'" + target + "'-এ tap করলাম।";
        }
        return "'" + target + "' পেয়েছি, কিন্তু click করা গেল না।";
    }

    private boolean tap(int x, int y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p, 0, 80)).build();
        return dispatchGesture(g, null, null);
    }

    public String typeText(String text) {
        if (stopped) return "বন্ধ করা আছে। আগে চালু করো।";
        if (isBlocked(text)) return "নিরাপত্তার জন্য ওই লেখা type করবো না।";
        for (AccessibilityNodeInfo n : allNodes()) {
            if (n.isEditable() && n.isFocused()) {
                if (n.isPassword()) return "Password-এর জায়গায় type করবো না।";
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    return "লিখলাম: " + text;
                }
            }
        }
        // No focused field: focus first editable, then set text.
        for (AccessibilityNodeInfo n : allNodes()) {
            if (n.isEditable() && !n.isPassword()) {
                n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    return "লিখলাম: " + text;
                }
            }
        }
        return "লেখার জায়গা পাইনি। আগে লেখার box-এ tap করো।";
    }

    public String scroll(boolean down) {
        if (stopped) return "বন্ধ করা আছে।";
        int action = down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                          : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        for (AccessibilityNodeInfo n : allNodes()) {
            if (n.isScrollable() && n.performAction(action)) {
                return down ? "নিচে scroll করলাম।" : "উপরে scroll করলাম।";
            }
        }
        // Gesture swipe fallback.
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int x = dm.widthPixels / 2;
        int y1 = (int) (dm.heightPixels * (down ? 0.75 : 0.25));
        int y2 = (int) (dm.heightPixels * (down ? 0.25 : 0.75));
        Path p = new Path();
        p.moveTo(x, y1);
        p.lineTo(x, y2);
        GestureDescription g = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build();
        return dispatchGesture(g, null, null) ? "Scroll করলাম।" : "Scroll করা গেল না।";
    }

    public String openApp(String name) {
        if (stopped) return "বন্ধ করা আছে।";
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        String want = name.toLowerCase(Locale.ROOT).trim();
        ResolveInfo best = null;
        for (ResolveInfo ri : apps) {
            String label = ri.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
            if (label.equals(want)) { best = ri; break; }
            if (best == null && label.contains(want)) best = ri;
        }
        if (best == null) return "'" + name + "' app খুঁজে পাইনি।";
        Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (launch == null) return "App খোলা গেল না।";
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launch);
        return best.loadLabel(pm) + " খুললাম।";
    }

    public String globalAction(String which) {
        if ("back".equals(which)) {
            return performGlobalAction(GLOBAL_ACTION_BACK) ? "পিছনে গেলাম।" : "পিছনে যাওয়া গেল না।";
        }
        return performGlobalAction(GLOBAL_ACTION_HOME) ? "Home-এ গেলাম।" : "Home-এ যাওয়া গেল না।";
    }
}
