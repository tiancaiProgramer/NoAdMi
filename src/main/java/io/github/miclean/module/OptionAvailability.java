package io.github.miclean.module;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

/** Read the installed apps' declarative configuration, never their current ad inventory. */
final class OptionAvailability {
    final Set<MarketTab> marketTabs;
    final boolean marketBanner;
    final boolean homeRegion;
    private final Set<String> absentOfficial;

    private OptionAvailability(Set<MarketTab> tabs, boolean banner, boolean region, Set<String> absent) {
        marketTabs = tabs;
        marketBanner = banner;
        homeRegion = region;
        absentOfficial = absent;
    }

    static OptionAvailability read(PackageManager pm, Map<String,PackageInfo> installed) {
        Set<String> absent = new HashSet<>();
        Map<String,Resources> resources = new HashMap<>();
        for (NativeAdRules.Entry entry : NativeAdRules.ENTRIES) {
            PackageInfo info = installed.get(entry.pkg);
            if (info == null || entry.kind == NativeAdRules.ACCOUNT) continue;
            try {
                Resources res = resources.get(entry.pkg);
                if (res == null) {
                    res = pm.getResourcesForApplication(info.applicationInfo);
                    resources.put(entry.pkg, res);
                }
                int id = res.getIdentifier(entry.xml, "xml", entry.pkg);
                // Weather also has a Flutter implementation verified by the privileged reader.
                if (id == 0 ? !"weather".equals(entry.group) : !containsKey(res, id, entry.uiKey))
                    absent.add(entry.id);
            } catch (Exception unavailable) { /* A transient read failure is not proof of absence. */ }
        }
        PackageInfo home = installed.get(Rules.HOME);
        boolean region = false;
        if (home != null) {
            String installer = null;
            try { installer = pm.getInstallerPackageName(Rules.HOME); }
            catch (RuntimeException ignored) {}
            region = !Rules.legacyPlayHome(home.versionName, home.versionCode) && playHome(home.versionCode, installer);
        }
        PackageInfo market = installed.get(Rules.MARKET);
        Set<MarketTab> tabs = EnumSet.noneOf(MarketTab.class);
        boolean banner = market != null;
        if (market != null) {
            try (ZipFile zip = new ZipFile(market.applicationInfo.sourceDir)) {
                ZipEntry dex = zip.getEntry("classes2.dex");
                banner = hasBanner(market.versionCode, dex == null ? -1 : dex.getCrc());
                ZipEntry config = zip.getEntry("assets/page_configuration");
                if (config != null && config.getSize() > 0 && config.getSize() <= 512 * 1024) {
                    try (InputStream in = zip.getInputStream(config)) {
                        tabs = readTabs(in);
                    }
                }
            } catch (Exception ignored) { /* Never invent tabs from an unreadable configuration. */ }
        }
        return new OptionAvailability(tabs, banner, region, absent);
    }

    static boolean playHome(int code, String installer) {
        if (code == 11100702 || code == 11070704) return true;
        if (code == 110817051) return false;
        if ("com.xiaomi.market".equals(installer)) return false;
        // Preserve the option for sideloads of unrecognised Play builds.
        return true;
    }

    static boolean hasBanner(int version, long dexCrc) {
        // Verified Fold 5.22.2: MineMiddleView only renders the app-management grid.
        // Another distribution can share the version while implementing the banner.
        return !(version == 5003422 && dexCrc == 0x888c856aL);
    }

    static Set<MarketTab> readTabs(InputStream in) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) != -1;) {
            if (bytes.size() + n > 512 * 1024) throw new java.io.IOException("page config too large");
            bytes.write(buf, 0, n);
        }
        JSONObject config = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        JSONArray array = config.optJSONArray("tabs");
        Set<MarketTab> tabs = EnumSet.noneOf(MarketTab.class);
        if (array == null) return tabs;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            List<String> titles = new ArrayList<>();
            for (String field : new String[]{"title","titles"}) {
                JSONObject map = item.optJSONObject(field);
                if (map == null) titles.add(item.optString(field,""));
                else for (Iterator<String> it = map.keys(); it.hasNext();) titles.add(map.optString(it.next(),""));
            }
            MarketTab tab = MarketTab.match(item.optString("tag",""), titles);
            if (tab != null) tabs.add(tab);
        }
        return tabs;
    }

    static boolean containsKey(Resources res, int id, String target) throws Exception {
        try (XmlResourceParser xml = res.getXml(id)) {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                for (int i = 0; i < xml.getAttributeCount(); i++) {
                    if (!"key".equals(xml.getAttributeName(i))) continue;
                    int ref = xml.getAttributeResourceValue(i, 0);
                    if (target.equals(ref == 0 ? xml.getAttributeValue(i) : res.getString(ref))) return true;
                }
            }
        }
        return false;
    }

    List<NativeAdRules.Entry> official(Set<String> packages) {
        List<NativeAdRules.Entry> rows = NativeAdRules.forInstalled(packages);
        rows.removeIf(row -> absentOfficial.contains(row.id));
        return rows;
    }

    static boolean networkAvailable(boolean telephony, boolean largeScreen) {
        return telephony || !largeScreen;
    }

    static boolean hasAds(Set<String> packages, boolean network) {
        for (String pkg : Arrays.asList(Rules.HOME, Rules.HEALTH, Rules.HEALTH_PLAY, Rules.BROWSER,
                Rules.MARKET, Rules.SECURITY_ADD, Rules.INSTALLER))
            if (packages.contains(pkg)) return true;
        return network && packages.contains(Rules.SECURITY_CENTER);
    }
}
