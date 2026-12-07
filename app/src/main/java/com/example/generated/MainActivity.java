package com.example.generated;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * مدیر کپی برنامه‌ها - مرحله ۱: فهرست برنامه‌های نصب‌شده + باز کردن + ساخت کپی با قابلیت سیستم.
 */
public class MainActivity extends Activity {

    static class Entry {
        String label;
        String pkg;
        Drawable icon;
        boolean split; // برنامه چندبخشی (Split APK)
    }

    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private BaseAdapter adapter;
    private TextView countView;
    private EditText searchBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadApps();
        shown.addAll(all);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));

        final EditText search = new EditText(this);
        searchBox = search;
        search.setHint("جستجوی برنامه...");
        search.setSingleLine(true);
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        countView = new TextView(this);
        countView.setPadding(0, dp(6), 0, dp(6));
        root.addView(countView);

        ListView list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                Entry e = shown.get(position);

                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(8), 0, dp(8));

                ImageView icon = new ImageView(MainActivity.this);
                icon.setImageDrawable(e.icon);
                row.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(12), 0, dp(12), 0);

                TextView name = new TextView(MainActivity.this);
                name.setText(e.label);
                name.setTextSize(16);
                col.addView(name);

                TextView info = new TextView(MainActivity.this);
                info.setText(e.pkg + (e.split ? "  •  چندبخشی" : ""));
                info.setTextSize(12);
                col.addView(info);

                row.addView(col);
                return row;
            }
        };
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showActions(shown.get(position));
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        updateCount();
        setContentView(root);
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(main, 0);

        for (ResolveInfo ri : found) {
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            if (ai.packageName.equals(getPackageName())) {
                continue;
            }
            Entry e = new Entry();
            e.label = ri.loadLabel(pm).toString();
            e.pkg = ai.packageName;
            e.icon = ri.loadIcon(pm);
            e.split = ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0;
            all.add(e);
        }

        final Collator collator = Collator.getInstance();
        Collections.sort(all, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return collator.compare(a.label, b.label);
            }
        });
    }

    private void filter(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry e : all) {
            if (q.isEmpty()
                    || e.label.toLowerCase(Locale.ROOT).contains(q)
                    || e.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                shown.add(e);
            }
        }
        adapter.notifyDataSetChanged();
        updateCount();
    }

    private void updateCount() {
        countView.setText("تعداد برنامه‌ها: " + shown.size());
    }

    private void showActions(final Entry e) {
        String[] items = {
                "ساخت همزاد (کپی نصب‌شونده)",
                "باز کردن برنامه",
                "اطلاعات برنامه در تنظیمات",
                "ساخت کپی با «برنامه‌های دوگانه» سیستم"
        };
        new AlertDialog.Builder(this)
                .setTitle(e.label)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            cloneApp(e);
                        } else if (which == 1) {
                            openApp(e);
                        } else if (which == 2) {
                            openInfo(e);
                        } else {
                            openDualApps();
                        }
                    }
                })
                .show();
    }

    private void openApp(Entry e) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(e.pkg);
        if (launch == null) {
            Toast.makeText(this, "این برنامه قابل اجرا نیست.", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(launch);
    }

    private void openInfo(Entry e) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + e.pkg));
        startActivity(i);
    }

    private void openDualApps() {
        try {
            Intent i = new Intent();
            i.setClassName("com.miui.securitycore",
                    "com.miui.xspace.ui.activity.XSpaceSettingActivity");
            startActivity(i);
        } catch (Exception ex) {
            Toast.makeText(this,
                    "مسیر دستی: تنظیمات ← برنامه‌ها ← برنامه‌های دوگانه (Dual apps)",
                    Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS));
            } catch (Exception ignored) {
                // چیزی برای انجام نیست
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            all.clear();
            loadApps();
            filter(searchBox.getText().toString());
        }
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() { Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show(); }
        });
    }

    private void cloneApp(final Entry e) {
        if (e.split) {
            toast("این برنامه چندبخشی (Split) است و هنوز پشتیبانی نمی‌شود.");
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("اجازهٔ «نصب برنامه‌های ناشناس» را برای این برنامه روشن کن و برگرد.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        SharedPreferences prefs = getSharedPreferences("clones", MODE_PRIVATE);
        final int n = prefs.getInt(e.pkg, 0) + 1;
        prefs.edit().putInt(e.pkg, n).apply();
        final String tag = "c" + n;

        toast("در حال ساخت همزاد شمارهٔ " + n + " ...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File apk = Cloner.build(MainActivity.this, e.pkg, tag);
                    installApk(apk);
                } catch (Throwable t) {
                    toast("خطا: " + t);
                }
            }
        }).start();
    }

    private void installApk(File apk) throws IOException {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        int id = pi.createSession(sp);
        PackageInstaller.Session session = pi.openSession(id);
        try {
            OutputStream os = session.openWrite("clone", 0, apk.length());
            InputStream is = new FileInputStream(apk);
            try {
                byte[] buf = new byte[65536];
                int len;
                while ((len = is.read(buf)) > 0) os.write(buf, 0, len);
                session.fsync(os);
            } finally {
                is.close();
                os.close();
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(
                    this, id, new Intent(this, InstallReceiver.class), flags);
            session.commit(pending.getIntentSender());
        } finally {
            session.close();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
