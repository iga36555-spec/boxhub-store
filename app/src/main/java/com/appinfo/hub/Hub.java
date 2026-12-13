package com.appinfo.hub;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Your own catalog: one JSON file in the boxhub-store GitHub repository.
 * Edit catalog/catalog.json on GitHub and every box picks the change up on the next refresh.
 */
public class Hub {
    public static final String CATALOG_URL =
            "https://raw.githubusercontent.com/iga36555-spec/boxhub-store/main/catalog/catalog.json";

    /** Relative paths in the catalog are resolved against the catalog folder. */
    public static final String BASE =
            "https://raw.githubusercontent.com/iga36555-spec/boxhub-store/main/catalog/";

    public static String abs(String path) {
        if (path == null || path.length() == 0) return "";
        if (path.startsWith("http")) return path;
        if (path.startsWith("/")) path = path.substring(1);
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

    public static JSONObject fetchCatalog() throws Exception {
        // cache-buster so a freshly edited catalog shows up right away
        return fetch(CATALOG_URL + "?t=" + (System.currentTimeMillis() / 60000));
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
