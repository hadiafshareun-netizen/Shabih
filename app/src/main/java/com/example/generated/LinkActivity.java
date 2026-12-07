package com.example.generated;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** لینک را می‌گیرد و می‌پرسد در کدام همزاد (یا مرورگر) باز شود. */
public class LinkActivity extends Activity {

    static class Target {
        String label;
        String pkg;
        ComponentName browser;
        boolean copy;
    }

    private String url;
    private final List<Target> targets = new ArrayList<Target>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        url = extractUrl(getIntent());
        if (url == null) {
            Toast.makeText(this, "لینکی پیدا نشد.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        PackageManager pm = getPackageManager();
        SharedPreferences prefs = getSharedPreferences("clones", MODE_PRIVATE);
        for (String cp : prefs.getStringSet("set", new HashSet<String>())) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(cp, 0);
                Target t = new Target();
                t.label = "همزاد: " + pm.getApplicationLabel(ai);
                t.pkg = cp;
                targets.add(t);
            } catch (PackageManager.NameNotFoundException ignored) { }
        }

        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"));
        web.addCategory(Intent.CATEGORY_BROWSABLE);
        for (ResolveInfo ri : pm.queryIntentActivities(web, 0)) {
            if (ri.activityInfo.packageName.equals(getPackageName())) continue;
            Target t = new Target();
            t.label = "مرورگر: " + ri.loadLabel(pm);
            t.browser = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            targets.add(t);
        }

        Target copy = new Target();
        copy.label = "کپی کردن لینک";
        copy.copy = true;
        targets.add(copy);

        String[] items = new String[targets.size()];
        for (int i = 0; i < items.length; i++) items[i] = targets.get(i).label;

        String host = Uri.parse(url).getHost();
        new AlertDialog.Builder(this)
                .setTitle("باز کردن لینک" + (host == null ? "" : " (" + host + ")") + " با ...")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { pick(targets.get(which)); }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override public void onCancel(DialogInterface d) { finish(); }
                })
                .show();
    }

    private void pick(Target t) {
        if (t.copy) {
            copyLink();
            Toast.makeText(this, "لینک کپی شد.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addCategory(Intent.CATEGORY_BROWSABLE);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (t.browser != null) {
            i.setComponent(t.browser);
            try { startActivity(i); } catch (Exception e) { toast("باز نشد: " + e.getMessage()); }
            finish();
            return;
        }

        PackageManager pm = getPackageManager();
        String act = null;
        try {
            act = LinkFinder.findViewActivity(pm.getApplicationInfo(t.pkg, 0).sourceDir,
                    Uri.parse(url).getHost());
        } catch (Exception ignored) { }

        boolean ok = false;
        if (act != null) {
            i.setComponent(new ComponentName(t.pkg, act));
            try { startActivity(i); ok = true; } catch (Exception ignored) { }
        }
        if (!ok) {
            i.setComponent(null);
            i.setPackage(t.pkg);
            try { startActivity(i); ok = true; } catch (Exception ignored) { }
        }
        if (!ok) {
            copyLink();
            Intent launch = pm.getLaunchIntentForPackage(t.pkg);
            if (launch != null) startActivity(launch);
            toast("این همزاد لینک را مستقیم نگرفت. لینک کپی شد؛ داخل برنامه بچسبان.");
        }
        finish();
    }

    private void copyLink() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("link", url));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private static String extractUrl(Intent in) {
        if (in == null) return null;
        if (Intent.ACTION_VIEW.equals(in.getAction()) && in.getDataString() != null) {
            return in.getDataString();
        }
        CharSequence text = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text != null) {
            Matcher m = Pattern.compile("https?://\\S+").matcher(text);
            if (m.find()) return m.group();
        }
        return null;
    }
}
