package com.example.generated;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** همزادساز: از هر برنامه چند نسخهٔ مستقل می‌سازد. */
public class MainActivity extends Activity {

    static class Entry {
        String label;
        String pkg;
        Drawable icon;
        boolean split;
        int clones;
        boolean system;
        boolean isClone;
    }

    private static final int INDIGO = 0xFF283593;
    private static final int BG = 0xFFF4F6FB;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private BaseAdapter adapter;
    private TextView countView;
    private TextView statusView;
    private ProgressBar bar;
    private EditText searchBox;
    private TextView linkBanner;
    private String pendingUrl;
    private final TextView[] chips = new TextView[4];
    private int mode = 0; // 0 همه، 1 تک‌فایل، 2 چندبخشی، 3 همزادها
    private volatile boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(INDIGO);
        loadApps();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // ----- هدر -----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(20), dp(18), dp(16));
        header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF283593, 0xFF3F7CE0}));

        TextView title = new TextView(this);
        title.setText("همزادساز");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_foreground);
        LinearLayout.LayoutParams lpLogo = new LinearLayout.LayoutParams(dp(56), dp(56));
        lpLogo.setMarginEnd(dp(6));
        titleRow.addView(logo, lpLogo);
        titleRow.addView(title);
        header.addView(titleRow);

        TextView sub = new TextView(this);
        sub.setText("از هر برنامه چند نسخهٔ مستقل بساز");
        sub.setTextSize(13);
        sub.setTextColor(0xCCFFFFFF);
        sub.setPadding(0, dp(2), 0, dp(12));
        header.addView(sub);

        searchBox = new EditText(this);
        searchBox.setHint("جستجوی برنامه...");
        searchBox.setHintTextColor(0xFF9AA0B5);
        searchBox.setTextColor(0xFF1C1F33);
        searchBox.setSingleLine(true);
        searchBox.setTextSize(14);
        searchBox.setPadding(dp(16), dp(10), dp(16), dp(10));
        searchBox.setBackground(rounded(Color.WHITE, 24, 0, 0));
        header.addView(searchBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        statusView = new TextView(this);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(12);
        statusView.setPadding(dp(4), dp(8), dp(4), 0);
        statusView.setVisibility(View.GONE);
        header.addView(statusView);

        root.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setVisibility(View.GONE);
        root.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(4)));

        // ----- نوار لینک کپی‌شده -----
        linkBanner = new TextView(this);
        linkBanner.setTextSize(13);
        linkBanner.setTextColor(0xFF5D4300);
        linkBanner.setPadding(dp(16), dp(12), dp(16), dp(12));
        linkBanner.setBackground(rounded(0xFFFFF1D6, 14, 1, 0xFFF2C766));
        linkBanner.setVisibility(View.GONE);
        linkBanner.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pendingUrl == null) return;
                Intent i = new Intent(MainActivity.this, LinkActivity.class);
                i.setAction(Intent.ACTION_VIEW);
                i.setData(Uri.parse(pendingUrl));
                startActivity(i);
            }
        });
        LinearLayout.LayoutParams lpBanner = new LinearLayout.LayoutParams(MATCH, WRAP);
        lpBanner.setMargins(dp(12), dp(10), dp(12), 0);
        root.addView(linkBanner, lpBanner);

        // ----- فیلترها -----
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(dp(14), dp(12), dp(14), dp(4));
        String[] names = {"همه", "تک‌فایل", "چندبخشی", "همزادها"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView c = new TextView(this);
            c.setText(names[i]);
            c.setTextSize(13);
            c.setPadding(dp(16), dp(7), dp(16), dp(7));
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mode = idx;
                    applyFilter();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMarginEnd(dp(8));
            chipRow.addView(c, lp);
            chips[i] = c;
        }
        root.addView(chipRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        countView = new TextView(this);
        countView.setTextSize(12);
        countView.setTextColor(0xFF6B7088);
        countView.setPadding(dp(18), dp(6), dp(18), dp(2));
        root.addView(countView);

        // ----- لیست -----
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setClipToPadding(false);
        list.setPadding(0, dp(4), 0, dp(16));
        list.setVerticalScrollBarEnabled(false);
        root.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return buildRow(shown.get(position));
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showActions(shown.get(position));
            }
        });

        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });

        applyFilter();
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            all.clear();
            loadApps();
            applyFilter();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) checkClipboard();
    }

    /** اگر لینکی کپی شده باشد، نوار «باز کردن در همزاد» را نشان می‌دهد. */
    private void checkClipboard() {
        String url = null;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData clip = cm.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence t = clip.getItemAt(0).coerceToText(this);
                    if (t != null) {
                        Matcher m = Pattern.compile("https?://\\S+").matcher(t);
                        if (m.find()) url = m.group();
                    }
                }
            }
        } catch (Exception ignored) { }
        pendingUrl = url;
        if (url == null) {
            linkBanner.setVisibility(View.GONE);
        } else {
            String host = Uri.parse(url).getHost();
            linkBanner.setText("لینک کپی‌شده: " + (host == null ? url : host)
                    + "\nبزن تا در یکی از همزادها باز شود");
            linkBanner.setVisibility(View.VISIBLE);
        }
    }

    // ---------- ردیف هر برنامه ----------

    private View buildRow(final Entry e) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(12), dp(5), dp(12), dp(5));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(Color.WHITE, 16, 1, 0xFFE3E6F2));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(e.icon);
        card.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(8), 0);

        TextView name = new TextView(this);
        name.setText(e.label);
        name.setTextSize(15);
        name.setTextColor(0xFF1C1F33);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        col.addView(name);

        TextView pkg = new TextView(this);
        pkg.setText(e.pkg);
        pkg.setTextSize(11);
        pkg.setTextColor(0xFF8A8FA6);
        pkg.setSingleLine(true);
        col.addView(pkg);

        if (e.split || e.clones > 0 || e.isClone) {
            LinearLayout badges = new LinearLayout(this);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            badges.setPadding(0, dp(4), 0, 0);
            if (e.isClone) badges.addView(badge("همزاد", 0xFFEDE7F6, 0xFF5E35B1));
            if (e.split) badges.addView(badge("چندبخشی", 0xFFFFF1D6, 0xFF9A6200));
            if (e.clones > 0) badges.addView(badge(e.clones + " همزاد", 0xFFE6E9FF, INDIGO));
            col.addView(badges);
        }
        card.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView btn = new TextView(this);
        btn.setText(e.isClone ? "حذف" : "همزاد");
        btn.setTextSize(13);
        btn.setTextColor(Color.WHITE);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        btn.setBackground(rounded(e.isClone ? 0xFFC62828 : INDIGO, 20, 0, 0));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (e.isClone) uninstall(e); else cloneApp(e);
            }
        });
        card.addView(btn);

        wrap.addView(card, new FrameLayout.LayoutParams(MATCH, WRAP));
        return wrap;
    }

    private TextView badge(String text, int bg, int fg) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(10);
        t.setTextColor(fg);
        t.setPadding(dp(8), dp(2), dp(8), dp(2));
        t.setBackground(rounded(bg, 10, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.setMarginEnd(dp(6));
        t.setLayoutParams(lp);
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    // ---------- داده ----------

    private void loadApps() {
        PackageManager pm = getPackageManager();
        SharedPreferences prefs = getSharedPreferences("clones", MODE_PRIVATE);
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(main, 0);

        for (ResolveInfo ri : found) {
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            if (ai.packageName.equals(getPackageName())) continue;
            Entry e = new Entry();
            e.label = ri.loadLabel(pm).toString();
            e.pkg = ai.packageName;
            e.icon = ri.loadIcon(pm);
            e.split = ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0;
            e.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            all.add(e);
        }

        Set<String> cloneSet = prefs.getStringSet("set", new HashSet<String>());
        Set<String> installed = new HashSet<String>();
        for (Entry x : all) installed.add(x.pkg);
        for (Entry x : all) {
            x.isClone = cloneSet.contains(x.pkg);
            int c = 0;
            if (!x.isClone) {
                for (String cp : cloneSet) {
                    if (installed.contains(cp) && cp.startsWith(x.pkg + ".c")) c++;
                }
            }
            x.clones = c;
        }

        final Collator collator = Collator.getInstance();
        Collections.sort(all, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) { return collator.compare(a.label, b.label); }
        });
    }

    private void applyFilter() {
        String q = searchBox.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry e : all) {
            if (mode == 1 && e.split) continue;
            if (mode == 2 && !e.split) continue;
            if (mode == 3 && !e.isClone) continue;
            if (q.isEmpty()
                    || e.label.toLowerCase(Locale.ROOT).contains(q)
                    || e.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                shown.add(e);
            }
        }
        for (int i = 0; i < 4; i++) {
            boolean on = (i == mode);
            chips[i].setTextColor(on ? Color.WHITE : INDIGO);
            chips[i].setBackground(on ? rounded(INDIGO, 18, 0, 0) : rounded(Color.WHITE, 18, 1, 0xFFC5CAE9));
        }
        adapter.notifyDataSetChanged();
        countView.setText("تعداد برنامه‌ها: " + shown.size());
    }

    // ---------- عملیات ----------

    private void showActions(final Entry e) {
        final String[] items = e.isClone
                ? new String[]{"باز کردن همزاد", "حذف همزاد", "اطلاعات برنامه در تنظیمات",
                        "فعال‌سازی باز شدن لینک‌ها در این همزاد"}
                : new String[]{"ساخت همزاد جدید", "باز کردن برنامه", "اطلاعات برنامه در تنظیمات",
                        "برنامه‌های دوگانهٔ سیستم (Dual apps)"};
        new AlertDialog.Builder(this)
                .setTitle(e.label)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (e.isClone) {
                            if (which == 0) openApp(e);
                            else if (which == 1) uninstall(e);
                            else if (which == 2) openInfo(e);
                            else openLinkSettings(e);
                        } else {
                            if (which == 0) cloneApp(e);
                            else if (which == 1) openApp(e);
                            else if (which == 2) openInfo(e);
                            else openDualApps();
                        }
                    }
                })
                .show();
    }

    private void openLinkSettings(Entry e) {
        try {
            startActivity(new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                    Uri.parse("package:" + e.pkg)));
        } catch (Exception ex) {
            openInfo(e);
            toast("از بخش «Open by default» لینک‌های برنامه را فعال کن.");
        }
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
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + e.pkg)));
    }

    private void openDualApps() {
        try {
            Intent i = new Intent();
            i.setClassName("com.miui.securitycore",
                    "com.miui.xspace.ui.activity.XSpaceSettingActivity");
            startActivity(i);
        } catch (Exception ex) {
            toast("مسیر دستی: تنظیمات ← برنامه‌ها ← برنامه‌های دوگانه");
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS));
            } catch (Exception ignored) { }
        }
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() { Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show(); }
        });
    }

    private void setBusy(final boolean on, final String msg) {
        busy = on;
        runOnUiThread(new Runnable() {
            @Override public void run() {
                bar.setVisibility(on ? View.VISIBLE : View.GONE);
                statusView.setVisibility(on ? View.VISIBLE : View.GONE);
                statusView.setText(msg == null ? "" : msg);
            }
        });
    }

    private void uninstall(Entry e) {
        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + e.pkg)));
    }

    private boolean usesGoogleSignIn(String pkg) {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (pi.activities != null) {
                for (ActivityInfo a : pi.activities) {
                    if (a.name.startsWith("com.google.android.gms.auth.api.signin")
                            || a.name.startsWith("com.google.firebase.auth")) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** کوچک‌ترین شمارهٔ آزاد برای همزاد (زاپیا 1، زاپیا 2، ...). */
    private int nextNumber(Entry e) {
        Set<String> installed = new HashSet<String>();
        for (Entry x : all) installed.add(x.pkg);
        int n = 1;
        while (installed.contains(e.pkg + ".c" + n)) n++;
        return n;
    }

    private void cloneApp(final Entry e) {
        if (busy) {
            toast("یک همزاد در حال ساخت است. کمی صبر کن.");
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("اجازهٔ «نصب برنامه‌های ناشناس» را برای همزادساز روشن کن و برگرد.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        final int n = nextNumber(e);
        StringBuilder msg = new StringBuilder("نام همزاد: " + e.label + " " + n + "\n");
        if (usesGoogleSignIn(e.pkg)) {
            msg.append("\n• این برنامه ورود با حساب گوگل (Gmail) دارد و در همزاد ممکن است کار نکند. "
                    + "با ایمیل، شماره یا رمز خود برنامه وارد شو.");
        }
        if (e.system) msg.append("\n• برنامهٔ سیستمی است و معمولاً همزادش کار نمی‌کند.");
        if (e.split) msg.append("\n• برنامه چندبخشی است و ساخت کمی بیشتر طول می‌کشد.");
        msg.append("\n• برنامه‌هایی که امضا یا اینترنت خود را چک می‌کنند ممکن است در همزاد کار نکنند.");

        new AlertDialog.Builder(this)
                .setTitle("ساخت همزاد")
                .setMessage(msg.toString())
                .setPositiveButton("بساز", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { startClone(e, n); }
                })
                .setNegativeButton("انصراف", null)
                .show();
    }

    private void startClone(final Entry e, final int n) {
        final String tag = "c" + n;
        SharedPreferences prefs = getSharedPreferences("clones", MODE_PRIVATE);
        Set<String> set = new HashSet<String>(prefs.getStringSet("set", new HashSet<String>()));
        set.add(e.pkg + "." + tag);
        prefs.edit().putStringSet("set", set).apply();

        final String label = e.label + " " + n;
        setBusy(true, "در حال ساخت «" + label + "» ...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<File> apks = Cloner.build(MainActivity.this, e.pkg, tag, label);
                    installApks(apks);
                } catch (Throwable t) {
                    toast("خطا: " + t);
                } finally {
                    setBusy(false, null);
                }
            }
        }).start();
    }

    private void installApks(List<File> apks) throws IOException {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        int id = pi.createSession(sp);
        PackageInstaller.Session session = pi.openSession(id);
        try {
            for (int i = 0; i < apks.size(); i++) {
                File apk = apks.get(i);
                OutputStream os = session.openWrite(i == 0 ? "base.apk" : "split_" + i + ".apk", 0, apk.length());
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
