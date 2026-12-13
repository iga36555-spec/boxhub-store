package com.appinfo.hub;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * BoxHub – new dark interface. Same server, catalog format and install logic as the
 * original app; only the presentation layer was rewritten.
 */
public class MainActivity extends Activity {

    static final String ACTION_INSTALL = "com.appinfo.hub.INSTALL_STATUS";

    // ---- palette
    static final int BG = 0xFF0B0B0F;
    static final int RAIL = 0xFF0F0F14;
    static final int LINE = 0xFF1C1C24;
    static final int PANEL = 0xFF15151C;
    static final int PANEL_LINE = 0xFF23232D;
    static final int CHIP = 0xFF17171E;
    static final int ICON_BG = 0xFF22222C;
    static final int TEXT = 0xFFF2F2F5;
    static final int TEXT2 = 0xFFB4B4C2;
    static final int MUTED = 0xFF8A8A99;
    static final int UPDATE = 0xFFF5A524;
    static final int OK = 0xFF3DD68C;

    int accent = 0xFFE5484D;
    String brandName = "BoxHub";
    String brandTagline = "Aplikacje na Twój TV";
    String brandLogoUrl = "";
    String ctaText = "";

    final Handler ui = new Handler(Looper.getMainLooper());
    final HashMap<String, Bitmap> iconCache = new HashMap<String, Bitmap>();
    final List<JSONObject> queue = new ArrayList<JSONObject>();

    boolean tv;
    boolean updatingAll;
    int animSeq;
    JSONArray catalog;
    JSONObject hubEntry;
    JSONArray categories;
    boolean selfUpdateAsked;
    boolean oldStoreAsked;
    String filter = null; // selected category, null = all

    FrameLayout root;
    ScrollView scroll;
    LinearLayout content;   // header + body
    LinearLayout body;      // hero + sections (rebuilt by render)
    LinearLayout chipsRow;
    TextView statusText;
    View statusDot;
    TextView brandView;
    FrameLayout logoBox;
    ImageView logoImage;
    TextView updBadge;
    ActionButton phoneUpdateAll;
    ActionButton tvUpdateAll;
    FrameLayout overlay;
    JSONObject overlayApp;
    View updatesHeader;

    // =====================================================================
    // lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            getWindow().getDecorView().setSystemUiVisibility(5894);
            if (Build.VERSION.SDK_INT >= 21) {
                getWindow().setStatusBarColor(BG);
                getWindow().setNavigationBarColor(BG);
            }
        } catch (Exception ignored) {
        }
        tv = getResources().getConfiguration().screenWidthDp >= 600;

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setClipChildren(false);
        scroll.setFillViewport(true);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroll.addView(content, new ViewGroup.LayoutParams(-1, -2));

        if (tv) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            scroll.setPadding(dp(56), dp(30), dp(56), dp(40));
            row.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
            root.addView(row, mp());
            content.addView(buildHeaderTv());
        } else {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(buildTopbarPhone());
            scroll.setPadding(dp(16), dp(4), dp(16), dp(28));
            col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
            root.addView(col, mp());
        }

        if (!tv) {
            chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.setClipChildren(false);
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(chipsRow);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(14);
            content.addView(hs, lp);
        }

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);
        body.setClipToPadding(false);
        content.addView(body, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        handleInstallResult(getIntent());
        load();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleInstallResult(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (finishReinstall()) return;
        try {
            SharedPreferences sp = getSharedPreferences("hub", 0);
            String pending = sp.getString("pending_install", null);
            if (pending != null && (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls())) {
                sp.edit().remove("pending_install").apply();
                File f = new File(pending);
                if (f.exists()) {
                    doInstall(f);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        if (catalog != null && !updatingAll) refresh();
    }

    @Override
    public void onBackPressed() {
        if (overlay != null) {
            closeDetail();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) {
            load();
            return true;
        }
        return super.onKeyDown(code, e);
    }

    // =====================================================================
    // chrome: TV rail + header, phone top bar

    View buildRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setBackgroundColor(RAIL);
        rail.setPadding(0, dp(28), 0, dp(28));
        rail.setLayoutParams(new LinearLayout.LayoutParams(dp(92), -1));

        logoBox = buildLogo(44);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lp.bottomMargin = dp(30);
        rail.addView(logoBox, lp);

        rail.addView(railButton(IconView.HOME, "Start", new View.OnClickListener() {
            public void onClick(View v) {
                closeDetail();
                filter = null;
                render();
                scroll.smoothScrollTo(0, 0);
            }
        }, null));
        updBadge = new TextView(this);
        rail.addView(railButton(IconView.DOWNLOAD, "Aktualizuj wszystkie", new View.OnClickListener() {
            public void onClick(View v) {
                startUpdateAll();
            }
        }, updBadge));
        rail.addView(railButton(IconView.REFRESH, "Odśwież", new View.OnClickListener() {
            public void onClick(View v) {
                load();
            }
        }, null));
        return rail;
    }

    View railButton(int icon, String label, View.OnClickListener click, TextView badge) {
        final FrameLayout f = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(56));
        lp.bottomMargin = dp(10);
        f.setLayoutParams(lp);
        f.setFocusable(true);
        f.setClickable(true);
        f.setContentDescription(label);
        f.setBackground(rounded(0x00000000, 14));
        final IconView iv = new IconView(this, icon, MUTED);
        f.addView(iv, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        if (badge != null) {
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(11);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(rounded(accent, 9));
            badge.setPadding(dp(5), 0, dp(5), 0);
            badge.setMinWidth(dp(18));
            badge.setVisibility(View.GONE);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, dp(18), Gravity.TOP | Gravity.END);
            bl.topMargin = dp(8);
            bl.rightMargin = dp(8);
            f.addView(badge, bl);
        }
        f.setOnClickListener(click);
        f.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                GradientDrawable g = rounded(has ? 0xFF1E1E27 : 0x00000000, 14);
                if (has) g.setStroke(dp(2), TEXT);
                f.setBackground(g);
                iv.setColor(has ? TEXT : MUTED);
            }
        });
        return f;
    }

    FrameLayout buildLogo(int sizeDp) {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(rounded(accent, sizeDp * 12 / 44));
        clip(box, sizeDp * 12 / 44);
        IconView iv = new IconView(this, IconView.BOX, Color.WHITE);
        box.addView(iv, new FrameLayout.LayoutParams(dp(sizeDp * 24 / 44), dp(sizeDp * 24 / 44), Gravity.CENTER));
        logoImage = new ImageView(this);
        logoImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logoImage.setVisibility(View.GONE);
        box.addView(logoImage, mp());
        return box;
    }

    View buildHeaderTv() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.bottomMargin = dp(26);
        h.setLayoutParams(lp);

        logoBox = buildLogo(40);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(dp(40), dp(40));
        lb.rightMargin = dp(14);
        h.addView(logoBox, lb);
        brandView = text("", 24, TEXT, true);
        h.addView(brandView);

        // chips live inside the header on TV
        chipsRow = new LinearLayout(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = dp(26);
        h.addView(chipsRow, cl);

        View sp = new View(this);
        h.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        statusDot = new View(this);
        statusDot.setBackground(rounded(MUTED, 4));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(8), dp(8));
        dl.rightMargin = dp(8);
        h.addView(statusDot, dl);
        statusText = text("Łączenie…", 13, MUTED, false);
        h.addView(statusText);

        tvUpdateAll = new ActionButton(this, "Aktualizuj wszystkie", true, accent);
        tvUpdateAll.setVisibility(View.GONE);
        tvUpdateAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startUpdateAll();
            }
        });
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, dp(48));
        ul.leftMargin = dp(22);
        h.addView(tvUpdateAll, ul);
        ActionButton refresh = new ActionButton(this, "Odśwież", false, accent);
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                load();
            }
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, dp(48));
        rl.leftMargin = dp(10);
        h.addView(refresh, rl);

        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextColor(TEXT);
        clock.setTextSize(22);
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
        kl.leftMargin = dp(22);
        h.addView(clock, kl);
        updateBrandTitle();
        return h;
    }

    View buildTopbarPhone() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(16), dp(16), dp(12), dp(12));

        logoBox = buildLogo(36);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(dp(36), dp(36));
        ll.rightMargin = dp(10);
        h.addView(logoBox, ll);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        brandView = text("", 21, TEXT, true);
        titles.addView(brandView);
        LinearLayout st = new LinearLayout(this);
        st.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        statusDot.setBackground(rounded(MUTED, 3));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(6), dp(6));
        dl.rightMargin = dp(6);
        st.addView(statusDot, dl);
        statusText = text("Łączenie…", 12, MUTED, false);
        st.addView(statusText);
        titles.addView(st);
        h.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

        phoneUpdateAll = new ActionButton(this, "Aktualizuj", true, accent);
        phoneUpdateAll.setVisibility(View.GONE);
        phoneUpdateAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startUpdateAll();
            }
        });
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, dp(44));
        ul.rightMargin = dp(8);
        h.addView(phoneUpdateAll, ul);

        final FrameLayout rf = new FrameLayout(this);
        rf.setBackground(rounded(CHIP, 12));
        rf.setClickable(true);
        rf.setFocusable(true);
        rf.setContentDescription("Odśwież");
        rf.addView(new IconView(this, IconView.REFRESH, TEXT2), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        rf.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                load();
            }
        });
        h.addView(rf, new LinearLayout.LayoutParams(dp(44), dp(44)));
        updateBrandTitle();
        return h;
    }

    void updateBrandTitle() {
        if (brandView == null) return;
        String n = brandName == null || brandName.length() == 0 ? "BoxHub" : brandName;
        // Two-tone wordmark: last part in the accent colour ("Box" + "Hub").
        int cut = -1;
        if (n.toLowerCase().endsWith("hub") && n.length() > 3) cut = n.length() - 3;
        else if (n.indexOf(' ') > 0) cut = n.lastIndexOf(' ') + 1;
        if (cut > 0) {
            android.text.SpannableString s = new android.text.SpannableString(n);
            s.setSpan(new android.text.style.ForegroundColorSpan(accent), cut, n.length(), 0);
            brandView.setText(s);
        } else {
            brandView.setText(n);
        }
    }

    void setStatus(String t, int dotColor) {
        if (statusText != null) statusText.setText(t);
        if (statusDot != null) statusDot.setBackground(rounded(dotColor, 4));
    }

    // =====================================================================
    // data

    void load() {
        showStatus("Ładowanie sklepu…", true, false);
        setStatus("Łączenie…", MUTED);
        final String mac = Hub.deviceId(this);
        new Thread(new Runnable() {
            public void run() {
                try {
                    final JSONObject o = Hub.fetchCatalog(mac, getPackageName());
                    ui.post(new Runnable() {
                        public void run() {
                            applyBrand(o.optJSONObject("brand"));
                            hubEntry = o.optJSONObject("hub");
                            categories = o.optJSONArray("categories");
                            catalog = o.optBoolean("assigned", true) ? o.optJSONArray("apps") : null;
                            if (catalog == null) catalog = new JSONArray();
                            setStatus("Połączono", OK);
                            render();
                            checkSelfUpdate();
                            if (!selfUpdateAsked) offerRemoveOldStore();
                        }
                    });
                } catch (Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            setStatus("Brak połączenia", accent);
                            showStatus("Brak połączenia z internetem", false, true);
                        }
                    });
                }
            }
        }).start();
    }

    /** New version of the store itself: catalog "hub": {"versionCode": 3, "url": "..."} */
    void checkSelfUpdate() {
        if (hubEntry == null || selfUpdateAsked) return;
        String hp = hubEntry.optString("package", "");
        if (hp.length() > 0 && !hp.equals(getPackageName())) return;
        long mine = Hub.installedVc(this, getPackageName());
        final int latest = hubEntry.optInt("versionCode", 0);
        final String url = hubEntry.optString("url", "");
        if (mine < 0 || latest <= mine || url.length() == 0) return;
        if (getSharedPreferences("hub", 0).getInt("bad_self_vc", -1) == latest) return;
        selfUpdateAsked = true;
        new android.app.AlertDialog.Builder(this)
                .setTitle("Nowa wersja sklepu")
                .setMessage("Dostępna jest nowa wersja " + brandName + ". Zaktualizować teraz?")
                .setPositiveButton("Aktualizuj", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            JSONObject me = new JSONObject();
                            me.put("url", url);
                            me.put("package", getPackageName());
                            me.put("name", brandName);
                            me.put("versionCode", latest);
                            setStatus("Pobieranie nowej wersji sklepu…", UPDATE);
                            installFromUrl(me, null, null);
                        } catch (Exception ignored) {
                        }
                    }
                })
                .setNegativeButton("Później", null)
                .show();
    }

    void applyBrand(JSONObject b) {
        if (b == null) return;
        String a = b.optString("accent", "");
        if (a.length() > 0) accent = parseColor(a, accent);
        String n = b.optString("name", "");
        if (n.length() > 0) brandName = n;
        String t = b.optString("tagline", "");
        if (t.length() > 0) brandTagline = t;
        brandLogoUrl = b.optString("logo", "");
        ctaText = b.optString("cta", "");
        updateBrandTitle();
        if (logoBox != null) logoBox.setBackground(rounded(accent, 12));
        if (updBadge != null) updBadge.setBackground(rounded(accent, 9));
        if (phoneUpdateAll != null) phoneUpdateAll.accent = accent;
        if (brandLogoUrl.length() > 0) {
            final String url = Hub.abs(brandLogoUrl);
            new Thread(new Runnable() {
                public void run() {
                    final Bitmap bm = download(url);
                    if (bm != null) ui.post(new Runnable() {
                        public void run() {
                            logoImage.setImageBitmap(bm);
                            logoImage.setVisibility(View.VISIBLE);
                            logoBox.setBackground(rounded(0x00000000, 12));
                        }
                    });
                }
            }).start();
        }
    }

    static int parseColor(String s, int def) {
        try {
            if (s == null || s.length() == 0) return def;
            if (s.charAt(0) != '#') s = "#" + s;
            int c = Color.parseColor(s);
            if ((c >>> 24) == 0) c |= 0xFF000000;
            return c;
        } catch (Exception e) {
            return def;
        }
    }

    static String category(JSONObject a) {
        return a.optString("category", "").trim();
    }

    int state(JSONObject a) { // 0 = not installed, 1 = update, 2 = up to date
        long vc = Hub.installedVc(this, a.optString("package"));
        if (vc < 0) return 0;
        return vc < a.optInt("versionCode") ? 1 : 2;
    }

    void refresh() {
        render();
        if (overlay != null && overlayApp != null) openDetail(overlayApp, false);
    }

    // =====================================================================
    // rendering

    void showStatus(String msg, boolean spinner, boolean retry) {
        body.removeAllViews();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(tv ? 150 : 120);
        if (spinner) {
            ProgressBar pb = new ProgressBar(this);
            if (Build.VERSION.SDK_INT >= 21) pb.setIndeterminateTintList(ColorStateList.valueOf(accent));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(44), dp(44));
            pl.bottomMargin = dp(18);
            box.addView(pb, pl);
        }
        TextView t = text(msg, 17, TEXT2, false);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        if (retry) {
            ActionButton b = new ActionButton(this, "Spróbuj ponownie", true, accent);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    load();
                }
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, dp(52));
            bl.topMargin = dp(22);
            box.addView(b, bl);
            focusLater(b);
        }
        body.addView(box, lp);
    }

    boolean isSelf(JSONObject a) {
        return getPackageName().equals(a.optString("package"));
    }

    List<String> categoryOrder() {
        LinkedHashSet<String> cats = new LinkedHashSet<String>();
        if (categories != null)
            for (int i = 0; i < categories.length(); i++) {
                String c = categories.optString(i, "").trim();
                if (c.length() > 0) cats.add(c);
            }
        for (int i = 0; i < catalog.length(); i++) {
            JSONObject a = catalog.optJSONObject(i);
            if (a != null) cats.add(category(a).length() > 0 ? category(a) : "Inne");
        }
        return new ArrayList<String>(cats);
    }

    List<JSONObject> appsIn(String cat) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (int i = 0; i < catalog.length(); i++) {
            JSONObject a = catalog.optJSONObject(i);
            if (a == null || a.optBoolean("hidden", false)) continue;
            String c = category(a).length() > 0 ? category(a) : "Inne";
            if (cat == null || cat.equals(c)) out.add(a);
        }
        java.util.Collections.sort(out, new java.util.Comparator<JSONObject>() {
            public int compare(JSONObject x, JSONObject y) {
                int ox = x.optInt("order", 9999), oy = y.optInt("order", 9999);
                if (ox != oy) return ox < oy ? -1 : 1;
                return x.optString("name").compareToIgnoreCase(y.optString("name"));
            }
        });
        return out;
    }

    void render() {
        if (catalog == null) return;
        body.removeAllViews();
        animSeq = 0;

        List<String> cats = new ArrayList<String>();
        for (String c : categoryOrder()) if (!c.equals("Inne") && !appsIn(c).isEmpty()) cats.add(c);
        if (filter != null && !cats.contains(filter)) filter = null;
        buildChips(cats);

        List<JSONObject> upd = new ArrayList<JSONObject>(), fresh = new ArrayList<JSONObject>(), ok = new ArrayList<JSONObject>();
        int totalUpd = 0;
        for (JSONObject a : appsIn(null)) if (!isSelf(a) && state(a) == 1) totalUpd++;
        for (JSONObject a : appsIn(filter)) {
            if (isSelf(a)) continue;
            int st = state(a);
            if (st == 1) upd.add(a);
            else if (st == 0) fresh.add(a);
            else ok.add(a);
        }

        String upLabel = "Aktualizuj wszystkie (" + totalUpd + ")";
        if (tvUpdateAll != null) {
            tvUpdateAll.setText(upLabel);
            tvUpdateAll.setVisibility(totalUpd > 0 ? View.VISIBLE : View.GONE);
        }
        if (phoneUpdateAll != null) {
            phoneUpdateAll.setText("Aktualizuj (" + totalUpd + ")");
            phoneUpdateAll.setVisibility(totalUpd > 0 ? View.VISIBLE : View.GONE);
        }

        int shown = upd.size() + fresh.size() + ok.size();
        if (shown == 0) {
            showStatus(catalog.length() == 0 ? "Brak aplikacji dla tego urządzenia" : "Brak aplikacji w tej kategorii", false, catalog.length() == 0);
            return;
        }
        if (!upd.isEmpty()) addSection("Aktualizacje", upd, true);
        if (!fresh.isEmpty()) addSection("Polecane dla Ciebie", fresh, false);
        if (!ok.isEmpty()) addSection("Zainstalowane", ok, false);

        if (overlay == null) focusFirstTile();
        if (!updatingAll) setStatus(shown + " " + plApps(shown), OK);
    }

    void focusFirstTile() {
        for (int i = 0; i < body.getChildCount(); i++) {
            View v = body.getChildAt(i);
            if (v instanceof LinearLayout && ((LinearLayout) v).getChildCount() > 0) {
                View c = ((LinearLayout) v).getChildAt(0);
                if (c.isFocusable() && c.getTag() != null && "tile".equals(c.getTag())) {
                    focusLater(c);
                    return;
                }
            }
        }
    }

    void buildChips(List<String> cats) {
        chipsRow.removeAllViews();
        if (cats.size() < 2) {
            chipsRow.setVisibility(View.GONE);
            return;
        }
        chipsRow.setVisibility(View.VISIBLE);
        chipsRow.addView(chip("Wszystkie", null));
        for (String c : cats) chipsRow.addView(chip(c, c));
    }

    View chip(String label, final String value) {
        final boolean sel = value == null ? filter == null : value.equals(filter);
        final TextView t = text(label, 14, sel ? BG : TEXT2, sel);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        t.setBackground(rounded(sel ? TEXT : CHIP, 999));
        t.setFocusable(true);
        t.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                filter = value;
                render();
            }
        });
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                GradientDrawable g = rounded(sel ? TEXT : (has ? 0xFF262631 : CHIP), 999);
                if (has) g.setStroke(dp(2), sel ? accent : TEXT);
                t.setBackground(g);
            }
        });
        return t;
    }

    View heroCard(final JSONObject a) {
        final int st = state(a);
        FrameLayout card = new FrameLayout(this);
        card.setClipChildren(false);
        GradientDrawable bg = rounded(PANEL, 24);
        bg.setStroke(dp(1), PANEL_LINE);
        card.setBackground(bg);
        clip(card, 24);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(tv ? 248 : 214));
        lp.bottomMargin = dp(tv ? 26 : 22);
        card.setLayoutParams(lp);

        // right-hand art: soft circles + app icon
        HeroArt art = new HeroArt(this);
        int artW = tv ? 480 : 200;
        card.addView(art, new FrameLayout.LayoutParams(dp(artW), -1, Gravity.END));
        int iconSize = tv ? 132 : 92;
        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(rounded(accent, iconSize * 26 / 100));
        clip(iconBox, iconSize * 26 / 100);
        if (Build.VERSION.SDK_INT >= 21) iconBox.setElevation(dp(10));
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = iconSize / 6;
        icon.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        iconBox.addView(icon, mp());
        loadIcon(icon, a, iconSize);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.END | Gravity.CENTER_VERTICAL);
        il.rightMargin = dp(tv ? 120 : 26);
        card.addView(iconBox, il);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.setPadding(dp(tv ? 40 : 20), dp(20), dp(tv ? 20 : 0), dp(20));
        card.addView(col, new FrameLayout.LayoutParams(dp(tv ? 600 : 210), -1));

        String tag = st == 1 ? "AKTUALIZACJA" : (st == 0 ? "POLECANE" : "TWOJA APLIKACJA");
        TextView tagV = text(tag, 11, lighten(accent), true);
        tagV.setLetterSpacing(0.08f);
        tagV.setPadding(dp(11), dp(5), dp(11), dp(5));
        tagV.setBackground(rounded(withAlpha(accent, 0x2E), 999));
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.addView(tagV);
        col.addView(tagRow);

        TextView name = text(a.optString("name"), tv ? 36 : 25, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(0, dp(10), 0, 0);
        col.addView(name);

        String d = a.optString("desc", "");
        if (d.length() == 0) d = brandTagline;
        TextView desc = text(d, tv ? 16 : 13, TEXT2, false);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        desc.setLineSpacing(0, 1.15f);
        desc.setPadding(0, dp(8), 0, 0);
        col.addView(desc);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setClipChildren(false);
        btns.setPadding(0, dp(tv ? 18 : 12), 0, 0);
        String label = st == 1 ? "Aktualizuj" : (st == 2 ? openLabel(a) : (ctaText.length() > 0 ? ctaText : "Zainstaluj"));
        final ActionButton primary = new ActionButton(this, label, true, accent);
        primary.setTag("primary");
        primary.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act(a, primary, null);
            }
        });
        btns.addView(primary, new LinearLayout.LayoutParams(-2, dp(tv ? 52 : 46)));
        if (tv) {
            ActionButton more = new ActionButton(this, "Szczegóły", false, accent);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openDetail(a, true);
                }
            });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, dp(52));
            ml.leftMargin = dp(10);
            btns.addView(more, ml);
        }
        col.addView(btns);
        entrance(card);
        return card;
    }

    void addSection(String title, List<JSONObject> apps, boolean updates) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.bottomMargin = dp(12);
        head.setLayoutParams(hl);
        head.addView(text(title, tv ? 20 : 18, TEXT, true));
        TextView cnt = text(apps.size() + " " + plApps(apps.size()), 14, MUTED, false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = dp(12);
        head.addView(cnt, cl);
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (false) {
            ActionButton all = new ActionButton(this, "Aktualizuj wszystkie", false, accent);
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    startUpdateAll();
                }
            });
            head.addView(all, new LinearLayout.LayoutParams(-2, dp(44)));
        }
        body.addView(head);
        entrance(head);

        if (tv) {
            int cols = 6;
            LinearLayout row = null;
            for (int i = 0; i < apps.size(); i++) {
                if (i % cols == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setClipChildren(false);
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                    rl.bottomMargin = dp(14);
                    body.addView(row, rl);
                }
                row.addView(tile(apps.get(i), i % cols == cols - 1));
            }
            int rest = (cols - apps.size() % cols) % cols;
            for (int i = 0; i < rest && row != null; i++) {
                View sp = new View(this);
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, 1, 1f);
                if (i < rest - 1) sl.rightMargin = dp(14);
                row.addView(sp, sl);
            }
            View gap = new View(this);
            body.addView(gap, new LinearLayout.LayoutParams(1, dp(12)));
        } else {
            for (JSONObject a : apps) body.addView(listRow(a));
            body.addView(new View(this), new LinearLayout.LayoutParams(1, dp(14)));
        }
    }

    /** TV tile: icon, name, status. Click = details, long press = uninstall. */
    View tile(final JSONObject a, boolean last) {
        int st = state(a);
        final LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(16), dp(16), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(140), 1f);
        if (!last) lp.rightMargin = dp(14);
        t.setLayoutParams(lp);
        t.setBackground(panel(false));
        t.setFocusable(true);
        t.setClickable(true);
        t.setContentDescription(a.optString("name"));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(rounded(ICON_BG, 15));
        clip(icon, 15);
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        loadIcon(icon, a, 56);

        TextView name = text(a.optString("name"), 15, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = dp(12);
        t.addView(name, nl);
        View sr = statusRow(a, st);
        final TextView stText = (TextView) ((LinearLayout) sr).getChildAt(1);
        t.addView(sr);
        t.setTag("tile");

        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                t.setBackground(panel(has));
                t.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(140).start();
                if (Build.VERSION.SDK_INT >= 21) t.setTranslationZ(has ? dp(8) : 0);
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act(a, null, stText);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                return uninstall(a.optString("package"));
            }
        });
        entrance(t);
        return t;
    }

    /** Phone row: icon, name + status, action button. */
    View listRow(final JSONObject a) {
        int st = state(a);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable g = rounded(PANEL, 16);
        g.setStroke(dp(1), PANEL_LINE);
        r.setBackground(g);
        r.setClickable(true);
        r.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(68));
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);

        ImageView icon = new ImageView(this);
        icon.setBackground(rounded(ICON_BG, 13));
        clip(icon, 13);
        icon.setPadding(dp(6), dp(6), dp(6), dp(6));
        loadIcon(icon, a, 44);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(44), dp(44));
        il.rightMargin = dp(14);
        r.addView(icon, il);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(a.optString("name"), 15, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        final View status = statusRow(a, st);
        mid.addView(status);
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));

        String label = st == 1 ? "Aktualizuj" : (st == 2 ? openLabel(a) : "Pobierz");
        final ActionButton b = new ActionButton(this, label, st != 2, accent);
        b.tp.setTextSize(13 * getResources().getDisplayMetrics().density);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act(a, b, null);
            }
        });
        r.addView(b, new LinearLayout.LayoutParams(-2, dp(40)));

        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act(a, b, null);
            }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                return uninstall(a.optString("package"));
            }
        });
        entrance(r);
        return r;
    }

    View statusRow(JSONObject a, int st) {
        LinearLayout s = new LinearLayout(this);
        s.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        s.setLayoutParams(lp);
        int c = st == 1 ? UPDATE : (st == 2 ? MUTED : lighten(accent));
        String label = st == 1 ? "Nowa wersja" : (st == 2 ? "Aktualna" : "Pobierz");
        String vn = a.optString("versionName", "");
        if (st == 1 && vn.length() > 0) label = "Nowa wersja " + vn;
        View dot = new View(this);
        dot.setBackground(rounded(c, 3));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(6), dp(6));
        dl.rightMargin = dp(6);
        s.addView(dot, dl);
        TextView t = text(label, 12, c, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        s.addView(t);
        return s;
    }

    // =====================================================================
    // detail screen

    void openDetail(final JSONObject a, boolean animate) {
        if (overlay != null) root.removeView(overlay);
        overlayApp = a;
        final int st = state(a);
        final String pkg = a.optString("package");

        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(BG);
        overlay.setClickable(true);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(dp(tv ? 64 : 18), dp(tv ? 30 : 18), dp(tv ? 64 : 18), dp(32));
        overlay.addView(sv, mp());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));

        // back
        final LinearLayout back = new LinearLayout(this);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(10), 0, dp(16), 0);
        back.setBackground(rounded(CHIP, 10));
        back.setFocusable(true);
        back.setClickable(true);
        back.setContentDescription("Wróć");
        back.addView(new IconView(this, IconView.BACK, TEXT2), new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView bt = text("Wróć", 14, TEXT2, true);
        bt.setPadding(dp(6), 0, 0, 0);
        back.addView(bt);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                closeDetail();
            }
        });
        back.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                GradientDrawable g = rounded(has ? 0xFF262631 : CHIP, 10);
                if (has) g.setStroke(dp(2), TEXT);
                back.setBackground(g);
            }
        });
        LinearLayout backRow = new LinearLayout(this);
        backRow.addView(back, new LinearLayout.LayoutParams(-2, dp(40)));
        LinearLayout.LayoutParams brl = new LinearLayout.LayoutParams(-1, -2);
        brl.bottomMargin = dp(tv ? 24 : 18);
        col.addView(backRow, brl);

        // head: icon + info
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(tv ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        head.setGravity(tv ? Gravity.CENTER_VERTICAL : Gravity.START);
        head.setClipChildren(false);
        int isz = tv ? 168 : 112;
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(rounded(ICON_BG, isz * 26 / 100));
        clip(ib, isz * 26 / 100);
        ImageView icon = new ImageView(this);
        icon.setPadding(dp(isz / 7), dp(isz / 7), dp(isz / 7), dp(isz / 7));
        ib.addView(icon, mp());
        loadIcon(icon, a, isz);
        LinearLayout.LayoutParams ibl = new LinearLayout.LayoutParams(dp(isz), dp(isz));
        if (tv) ibl.rightMargin = dp(32);
        else ibl.bottomMargin = dp(16);
        head.addView(ib, ibl);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setClipChildren(false);
        String cat = category(a);
        if (cat.length() > 0) {
            TextView c = text(cat.toUpperCase(), 13, lighten(accent), true);
            c.setLetterSpacing(0.08f);
            info.addView(c);
        }
        TextView name = text(a.optString("name"), tv ? 44 : 30, TEXT, true);
        name.setPadding(0, dp(4), 0, dp(10));
        info.addView(name);

        LinearLayout meta = new LinearLayout(this);
        String vn = a.optString("versionName", "");
        if (vn.length() > 0) meta.addView(metaChip("Wersja " + vn));
        String size = a.optString("size", "");
        if (size.length() > 0) meta.addView(metaChip(size));
        if (st == 1) meta.addView(metaChip("Masz starszą wersję"));
        if (st == 2) meta.addView(metaChip("Zainstalowana"));
        if (meta.getChildCount() > 0) info.addView(meta);

        LinearLayout btns = new LinearLayout(this);
        btns.setClipChildren(false);
        btns.setPadding(0, dp(18), 0, 0);
        String label = st == 1 ? "Aktualizuj" : (st == 2 ? openLabel(a) : "Zainstaluj");
        final ActionButton primary = new ActionButton(this, label, true, accent);
        primary.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act(a, primary, null);
            }
        });
        btns.addView(primary, new LinearLayout.LayoutParams(-2, dp(52)));
        if (st != 0 && !pkg.equals(getPackageName())) {
            ActionButton rm = new ActionButton(this, "Odinstaluj", false, accent);
            rm.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    uninstall(pkg);
                }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, dp(52));
            rl.leftMargin = dp(10);
            btns.addView(rm, rl);
        }
        info.addView(btns);
        head.addView(info, new LinearLayout.LayoutParams(tv ? 0 : -1, -2, tv ? 1f : 0f));
        col.addView(head);

        // cards
        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(tv ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(tv ? 30 : 22);
        col.addView(cards, cl);
        String desc = a.optString("desc", "");
        if (desc.length() > 0) cards.addView(card("Opis", desc));
        String news = a.optString("changelog", a.optString("whatsnew", ""));
        if (news.length() > 0) cards.addView(card("Co nowego", news));
        StringBuilder sec = new StringBuilder("Pobierane z serwera Twojego dostawcy\nInstalacja przez instalator systemu Android");
        if (a.optString("sha256", "").length() > 0) sec.append("\nPlik sprawdzany sumą SHA-256");
        cards.addView(card("Bezpieczeństwo", sec.toString()));
        int n = cards.getChildCount();
        for (int i = 0; i < n; i++) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) cards.getChildAt(i).getLayoutParams();
            if (tv && i < n - 1) p.rightMargin = dp(16);
            if (!tv) p.bottomMargin = dp(12);
        }

        root.addView(overlay, mp());
        if (animate) {
            overlay.setAlpha(0f);
            overlay.setTranslationY(dp(24));
            overlay.animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
        }
        focusLater(primary);
    }

    View metaChip(String s) {
        TextView t = text(s, 13, TEXT2, false);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setBackground(rounded(CHIP, 999));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    View card(String title, String body) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(20), dp(22), dp(22));
        GradientDrawable g = rounded(PANEL, 20);
        g.setStroke(dp(1), PANEL_LINE);
        c.setBackground(g);
        c.addView(text(title, 18, TEXT, true));
        TextView b = text(body, 14, TEXT2, false);
        b.setLineSpacing(0, 1.3f);
        b.setPadding(0, dp(10), 0, 0);
        c.addView(b);
        c.setLayoutParams(new LinearLayout.LayoutParams(tv ? 0 : -1, -2, tv ? 1f : 0f));
        return c;
    }

    void closeDetail() {
        if (overlay == null) return;
        final View o = overlay;
        overlay = null;
        overlayApp = null;
        o.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            public void run() {
                root.removeView(o);
            }
        }).start();
        if (body.getChildCount() > 0) {
            View first = body.getChildAt(0).findViewWithTag("primary");
            focusLater(first != null ? first : body.getChildAt(0));
        }
    }

    // =====================================================================
    // actions (same behaviour as the original app)

    void act(JSONObject a, ActionButton btn, TextView status) {
        String pkg = a.optString("package");
        long vc = Hub.installedVc(this, pkg);
        if (pkg.equals(getPackageName())) {
            checkStoreUpdateNow();
            return;
        }
        if (vc >= 0 && vc >= a.optInt("versionCode")) {
            openApp(pkg);
        } else {
            installFromUrl(a, btn, status);
        }
    }

    String openLabel(JSONObject a) {
        return getPackageName().equals(a.optString("package")) ? "Sprawdź aktualizację" : "Otwórz";
    }

    /** "Sprawdź aktualizację" on the store's own card: reload the catalog and compare versions. */
    void checkStoreUpdateNow() {
        toast("Sprawdzam…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    final JSONObject o = Hub.fetchCatalog(Hub.deviceId(MainActivity.this), getPackageName());
                    ui.post(new Runnable() {
                        public void run() {
                            hubEntry = o.optJSONObject("hub");
                            long mine = Hub.installedVc(MainActivity.this, getPackageName());
                            int latest = hubEntry == null ? 0 : hubEntry.optInt("versionCode", 0);
                            if (latest > mine) {
                                selfUpdateAsked = false;
                                checkSelfUpdate();
                            } else {
                                toast("Masz najnowszą wersję sklepu");
                            }
                        }
                    });
                } catch (Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            toast("Brak połączenia z internetem");
                        }
                    });
                }
            }
        }).start();
    }

    void openApp(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null && Build.VERSION.SDK_INT >= 21) i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) {
            toast("Nie można otworzyć aplikacji");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    boolean uninstall(String pkg) {
        if (Hub.installedVc(this, pkg) < 0 || pkg.equals(getPackageName())) return false;
        try {
            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            toast("Nie można odinstalować");
        }
        return true;
    }

    void installFromUrl(final JSONObject a, final ActionButton btn, final TextView status) {
        final String url = Hub.abs(a.optString("url"));
        final String sha = a.optString("sha256", "").trim().toLowerCase();
        if (btn != null) {
            btn.setProgress(0, "Pobieranie…");
            btn.setEnabled(false);
        }
        new Thread(new Runnable() {
            public void run() {
                try {
                    final File f = new File(getCacheDir(), "download.apk");
                    httpDownload(url, f, new Progress() {
                        public void on(final int pct) {
                            ui.post(new Runnable() {
                                public void run() {
                                    if (btn != null) btn.setProgress(pct, "Pobieranie…");
                                    if (status != null) status.setText("Pobieranie… " + pct + "%");
                                }
                            });
                        }
                    });
                    if (sha.length() == 64 && !sha.equals(sha256(f))) {
                        f.delete();
                        throw new Exception("checksum");
                    }
                    final String pkg = a.optString("package", "");
                    final boolean mismatch = signatureMismatch(f, pkg);
                    ui.post(new Runnable() {
                        public void run() {
                            if (mismatch) {
                                if (btn != null) {
                                    btn.setEnabled(true);
                                    btn.reset("Aktualizuj");
                                }
                                if (status != null) status.setText("Inny podpis");
                                if (pkg.equals(getPackageName())) {
                                    getSharedPreferences("hub", 0).edit().putInt("bad_self_vc", a.optInt("versionCode")).apply();
                                    setStatus("Połączono", OK);
                                    toast("Plik sklepu w panelu ma inny podpis. Wgraj w panelu BoxHub.apk z GitHuba.");
                                    return;
                                }
                                askReinstall(pkg, a.optString("name", "Aplikacja"), f);
                                return;
                            }
                            if (btn != null) btn.setProgress(100, "Instalacja…");
                            if (status != null) status.setText("Instalacja…");
                            getSharedPreferences("hub", 0).edit().putString("installing_pkg", pkg)
                                    .putString("installing_name", a.optString("name", "")).apply();
                            beginInstall(f);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (btn != null) {
                                btn.setEnabled(true);
                                btn.reset("Spróbuj ponownie");
                            }
                            if (status != null) status.setText("Błąd pobierania");
                            toast("checksum".equals(e.getMessage()) ? "Plik uszkodzony – spróbuj ponownie" : "Błąd pobierania");
                            if (updatingAll) {
                                updatingAll = false;
                                toast("Aktualizacja przerwana");
                                render();
                            }
                        }
                    });
                }
            }
        }).start();
    }

    interface Progress {
        void on(int pct);
    }

    void httpDownload(String url, File out, Progress cb) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        int len = c.getContentLength();
        InputStream in = c.getInputStream();
        FileOutputStream fo = new FileOutputStream(out);
        byte[] buf = new byte[65536];
        long done = 0;
        int last = -1, n;
        while ((n = in.read(buf)) > 0) {
            fo.write(buf, 0, n);
            done += n;
            if (len > 0 && cb != null) {
                int pct = (int) (done * 100 / len);
                if (pct != last) {
                    cb.on(pct);
                    last = pct;
                }
            }
        }
        fo.flush();
        fo.close();
        in.close();
        c.disconnect();
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        in.close();
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    void beginInstall(File f) {
        if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
            doInstall(f);
            return;
        }
        getSharedPreferences("hub", 0).edit().putString("pending_install", f.getAbsolutePath()).apply();
        updatingAll = false;
        try {
            startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES"));
            } catch (Exception ignored) {
            }
        }
        toast("Włącz zgodę i wróć – instalacja dokończy się sama.");
    }

    void doInstall(File f) {
        try {
            PackageInstaller pi = getPackageManager().getPackageInstaller();
            int id = pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
            PackageInstaller.Session s = pi.openSession(id);
            OutputStream out = s.openWrite("apk", 0, f.length());
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            s.fsync(out);
            in.close();
            out.close();
            Intent i = new Intent(this, MainActivity.class).setAction(ACTION_INSTALL);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0);
            s.commit(PendingIntent.getActivity(this, id, i, flags).getIntentSender());
            s.close();
        } catch (Exception e) {
            toast("Instalacja nieudana");
            updatingAll = false;
            refresh();
        }
    }

    void handleInstallResult(Intent i) {
        if (i == null || !ACTION_INSTALL.equals(i.getAction())) return;
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(confirm);
                } catch (Exception e) {
                    toast("Nie można pokazać instalatora");
                }
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            if (updatingAll) {
                processQueue();
                return;
            }
            toast("Zainstalowano");
            refresh();
        } else if ((status == PackageInstaller.STATUS_FAILURE_CONFLICT
                || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                && conflictPkg(i) != null) {
            updatingAll = false;
            SharedPreferences sp = getSharedPreferences("hub", 0);
            askReinstall(conflictPkg(i), sp.getString("installing_name", "Aplikacja"),
                    new File(getCacheDir(), "download.apk"));
        } else if (status != -999) {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            toast("Nie zainstalowano" + (m == null ? "" : ": " + m));
            if (updatingAll) updatingAll = false;
            refresh();
        }
    }

    // ---- signature conflicts: uninstall the old copy, then install the new one

    String conflictPkg(Intent i) {
        String p = i.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME);
        if (p == null || p.length() == 0) p = getSharedPreferences("hub", 0).getString("installing_pkg", null);
        if (p == null || p.length() == 0 || Hub.installedVc(this, p) < 0) return null;
        return p;
    }

    @SuppressWarnings("deprecation")
    android.content.pm.Signature[] signers(android.content.pm.PackageInfo pi) {
        if (pi == null) return null;
        if (Build.VERSION.SDK_INT >= 28) {
            if (pi.signingInfo == null) return null;
            return pi.signingInfo.getApkContentsSigners();
        }
        return pi.signatures;
    }

    /** True when the downloaded APK is signed with a different key than the installed copy. */
    @SuppressWarnings("deprecation")
    boolean signatureMismatch(File apk, String pkg) {
        try {
            if (pkg == null || pkg.length() == 0 || Hub.installedVc(this, pkg) < 0) return false;
            android.content.pm.PackageManager pm = getPackageManager();
            int flag = Build.VERSION.SDK_INT >= 28
                    ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                    : android.content.pm.PackageManager.GET_SIGNATURES;
            android.content.pm.Signature[] have = signers(pm.getPackageInfo(pkg, flag));
            android.content.pm.Signature[] got = signers(pm.getPackageArchiveInfo(apk.getAbsolutePath(), flag));
            if (have == null || got == null || have.length == 0 || got.length == 0) return false;
            java.util.HashSet<android.content.pm.Signature> a = new java.util.HashSet<android.content.pm.Signature>(java.util.Arrays.asList(have));
            java.util.HashSet<android.content.pm.Signature> b = new java.util.HashSet<android.content.pm.Signature>(java.util.Arrays.asList(got));
            return !a.equals(b);
        } catch (Exception e) {
            return false;
        }
    }

    void askReinstall(final String pkg, String name, final File apk) {
        if (pkg == null || !apk.exists()) {
            toast("Nie zainstalowano: inna wersja jest już na urządzeniu");
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Podmiana: " + name)
                .setMessage("Ta aplikacja była zainstalowana z innego źródła, więc Android nie pozwala jej nadpisać.\n\n"
                        + "Sklep odinstaluje starą wersję i od razu zainstaluje nową. Zapisane w niej ustawienia i logowanie trzeba będzie podać ponownie.")
                .setPositiveButton("Podmień", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            File keep = new File(getCacheDir(), "reinstall.apk");
                            copy(apk, keep);
                            getSharedPreferences("hub", 0).edit()
                                    .putString("reinstall_pkg", pkg)
                                    .putString("reinstall_apk", keep.getAbsolutePath()).apply();
                            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
                        } catch (Exception e) {
                            toast("Nie można odinstalować");
                        }
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    /** Called on return from the system uninstall screen. */
    boolean finishReinstall() {
        SharedPreferences sp = getSharedPreferences("hub", 0);
        String pkg = sp.getString("reinstall_pkg", null);
        String path = sp.getString("reinstall_apk", null);
        if (pkg == null || path == null) return false;
        sp.edit().remove("reinstall_pkg").remove("reinstall_apk").apply();
        if (Hub.installedVc(this, pkg) >= 0) {
            toast("Podmiana anulowana");
            return false;
        }
        File f = new File(path);
        if (!f.exists()) return false;
        sp.edit().putString("installing_pkg", pkg).apply();
        toast("Instaluję nową wersję…");
        beginInstall(f);
        return true;
    }

    static void copy(File from, File to) throws Exception {
        FileInputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        out.close();
    }

    // ---- the old BoxHub (other package / other key) can be removed once

    static final String[] OLD_STORES = {"com.boxhub.store"};

    void offerRemoveOldStore() {
        if (oldStoreAsked) return;
        for (final String old : OLD_STORES) {
            if (old.equals(getPackageName()) || Hub.installedVc(this, old) < 0) continue;
            oldStoreAsked = true;
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Stara wersja BoxHub")
                    .setMessage("Na urządzeniu jest jeszcze poprzedni BoxHub. Nowy sklep działa bez niego. Usunąć starą wersję?")
                    .setPositiveButton("Usuń", new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            uninstall(old);
                        }
                    })
                    .setNegativeButton("Nie teraz", null)
                    .show();
            return;
        }
    }

    void startUpdateAll() {
        if (catalog == null) return;
        queue.clear();
        for (int i = 0; i < catalog.length(); i++) {
            JSONObject a = catalog.optJSONObject(i);
            if (a != null && state(a) == 1) queue.add(a);
        }
        if (queue.isEmpty()) {
            toast("Wszystko aktualne");
            return;
        }
        updatingAll = true;
        processQueue();
    }

    void processQueue() {
        if (queue.isEmpty()) {
            updatingAll = false;
            toast("Zaktualizowano wszystkie");
            load();
            return;
        }
        JSONObject a = queue.remove(0);
        setStatus("Aktualizuję: " + a.optString("name") + "…", UPDATE);
        installFromUrl(a, null, null);
    }

    // =====================================================================
    // icons

    void loadIcon(final ImageView iv, JSONObject a, int sizeDp) {
        final String pkg = a.optString("package");
        final String iconPath = a.optString("icon", "");
        boolean installed = Hub.installedVc(this, pkg) >= 0;
        if (iconPath.length() == 0 && installed) {
            try {
                iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
                return;
            } catch (Exception ignored) {
            }
        }
        final String key = iconPath.length() > 0 ? iconPath : pkg;
        Bitmap cached = iconCache.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageBitmap(letterBitmap(a.optString("name"), dp(sizeDp)));
        if (iconPath.length() > 0) {
            final String url = Hub.abs(iconPath);
            new Thread(new Runnable() {
                public void run() {
                    final Bitmap bm = download(url);
                    if (bm == null) return;
                    iconCache.put(key, bm);
                    ui.post(new Runnable() {
                        public void run() {
                            iv.setImageBitmap(bm);
                        }
                    });
                }
            }).start();
        }
    }

    static Bitmap download(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            InputStream in = c.getInputStream();
            Bitmap bm = BitmapFactory.decodeStream(in);
            in.close();
            c.disconnect();
            return bm;
        } catch (Exception e) {
            return null;
        }
    }

    Bitmap letterBitmap(String name, int px) {
        Bitmap b = Bitmap.createBitmap(Math.max(px, 8), Math.max(px, 8), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(withAlpha(accent, 0x33));
        c.drawRoundRect(new RectF(0, 0, px, px), px * 0.28f, px * 0.28f, p);
        p.setColor(lighten(accent));
        p.setTextSize(px * 0.5f);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        String l = name == null || name.length() == 0 ? "?" : name.substring(0, 1).toUpperCase();
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(l, px / 2f, px / 2f - (fm.ascent + fm.descent) / 2f, p);
        return b;
    }

    // =====================================================================
    // helpers

    class HeroArt extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        HeroArt(android.content.Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() - dp(tv ? 186 : 72), cy = getHeight() / 2f;
            p.setColor(withAlpha(accent, 0x1A));
            c.drawCircle(cx, cy, dp(tv ? 200 : 120), p);
            p.setColor(withAlpha(accent, 0x1F));
            c.drawCircle(cx, cy, dp(tv ? 130 : 84), p);
        }
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.create("sans-serif", Typeface.NORMAL));
        return t;
    }

    Drawable panel(boolean focused) {
        GradientDrawable g = rounded(focused ? 0xFF1C1C25 : PANEL, 18);
        g.setStroke(dp(focused ? 2 : 1), focused ? TEXT : PANEL_LINE);
        return g;
    }

    GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(Math.min(radiusDp, 200)));
        return g;
    }

    void clip(View v, final int radiusDp) {
        if (Build.VERSION.SDK_INT < 21) return;
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(radiusDp));
            }
        });
    }

    static int withAlpha(int c, int a) {
        return (c & 0x00FFFFFF) | (a << 24);
    }

    static int lighten(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r = r + (255 - r) * 45 / 100;
        g = g + (255 - g) * 45 / 100;
        b = b + (255 - b) * 45 / 100;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static String plApps(int n) {
        int a = n % 10, b = n % 100;
        if (n == 1) return "aplikacja";
        if (a >= 2 && a <= 4 && !(b >= 12 && b <= 14)) return "aplikacje";
        return "aplikacji";
    }

    void entrance(View v) {
        v.setAlpha(0f);
        v.setTranslationY(dp(14));
        v.animate().alpha(1f).translationY(0).setStartDelay(Math.min(animSeq, 12) * 35L).setDuration(260)
                .setInterpolator(new DecelerateInterpolator()).start();
        animSeq++;
    }

    void focusLater(final View v) {
        if (v == null) return;
        ui.post(new Runnable() {
            public void run() {
                v.requestFocus();
            }
        });
    }

    FrameLayout.LayoutParams mp() {
        return new FrameLayout.LayoutParams(-1, -1);
    }

    int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
