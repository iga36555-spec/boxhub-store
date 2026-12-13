package com.appinfo.hub;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Catalog from the appinfopanel.eu panel – same request as the original BoxHub. */
public class Hub {
    public static final String BASE = "https://appinfopanel.eu";
    public static final String CATALOG_URL = "https://appinfopanel.eu/hub/catalog";
    public static final String OWNER_ID = "177";

    public static String deviceId(Context c) {
        try {
            String id = Settings.Secure.getString(c.getContentResolver(), "android_id");
            return id == null ? "" : id;
        } catch (Exception e) {
            return "";
        }
    }

    public static String abs(String path) {
        if (path == null || path.length() == 0) return "";
        if (path.startsWith("http")) return path;
        if (!path.startsWith("/")) path = "/" + path;
        return BASE + path;
    }

    static JSONObject fetch(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setUseCaches(false);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        c.disconnect();
        return new JSONObject(out.toString("UTF-8"));
    }

    public static JSONObject fetchCatalog(String mac, String pkg) throws Exception {
        StringBuilder sb = new StringBuilder(CATALOG_URL);
        String sep = "?";
        if (OWNER_ID.length() > 0) {
            sb.append(sep).append("owner=").append(URLEncoder.encode(OWNER_ID, "UTF-8"));
            sep = "&";
        }
        if (mac != null && mac.length() > 0) {
            sb.append(sep).append("mac=").append(URLEncoder.encode(mac, "UTF-8"));
            sep = "&";
        }
        if (pkg != null && pkg.length() > 0) {
            sb.append(sep).append("pkg=").append(URLEncoder.encode(pkg, "UTF-8"));
        }
        return fetch(sb.toString());
    }

    /** Installed versionCode of a package, or -1 when not installed. */
    @SuppressWarnings("deprecation")
    public static long installedVc(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return -1;
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            if (Build.VERSION.SDK_INT >= 28) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Exception e) {
            return -1;
        }
    }
}
