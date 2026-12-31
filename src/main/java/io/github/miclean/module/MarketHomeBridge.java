package io.github.miclean.module;

import android.content.*;
import android.os.Build;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;

/** The market only answers a signature-protected query. No URLs or user data leave it. */
final class MarketHomeBridge {
    static final String ACTION = Rules.MODULE + ".READ_MARKET_HOME";
    private static final String PERMISSION = Rules.MODULE + ".permission.READ_MARKET_HOME";
    private static final int LIMIT = 32;
    private static final int MAX_CHARS = 8192;
    private static final String CACHE = "market_nav_list";
    private static final String STAMP = "market_nav_stamp";
    private volatile String snapshot;

    static Map<String,String> decode(String data) {
        Map<String,String> out = new LinkedHashMap<>();
        if (data == null || data.length() > MAX_CHARS) return out;
        try {
            JSONArray pairs = new JSONArray(data);
            if (pairs.length() > LIMIT) return out;
            for (int i = 0; i < pairs.length(); i++) {
                JSONArray pair = pairs.getJSONArray(i);
                String id = pair.getString(0);
                if (MarketHomeNav.selectable(id))
                    out.put(id, MarketHomeNav.title(id, Collections.singletonMap("cn",pair.getString(1))));
            }
        } catch (Exception invalid) { out.clear(); }
        return out;
    }

    static String cached(SharedPreferences ui, long stamp) {
        return ui.getLong(STAMP, -1) == stamp ? ui.getString(CACHE, null) : null;
    }

    static void query(Context context, SharedPreferences ui, long stamp, Runnable changed) {
        Intent query = new Intent(ACTION).setPackage(Rules.MARKET).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY);
        context.sendOrderedBroadcast(query, null, new BroadcastReceiver() {
            @Override public void onReceive(Context ignored, Intent intent) {
                String data = getResultData();
                if (data == null || data.equals(cached(ui,stamp)) ||
                        (!"[]".equals(data) && decode(data).isEmpty())) return;
                ui.edit().putLong(STAMP,stamp).putString(CACHE,data).apply();
                changed.run();
            }
        }, null, 0, null, null);
    }

    static void install(Context ctx, ClassLoader loader, SharedPreferences prefs) {
        try {
            Class<?> tab = Reflect.findClass("com.xiaomi.market.model.TabInfo",loader);
            Field tag = field(tab,"tag");
            if (tag.getType() != String.class) return;
            Map<String,?> settings = new HashMap<>(prefs.getAll());
            if (Boolean.TRUE.equals(settings.get(MarketHomeNav.ENABLED))) {
                Method get = tab.getDeclaredMethod("getSubTabs");
                if (get.getReturnType() != List.class) return;
                AtomicBoolean reducedToFeature = new AtomicBoolean();
                keepPhoneHeader(loader, reducedToFeature);
                HookRuntime.hookMethod(get, new MethodHook() {
                    final AtomicBoolean logged = new AtomicBoolean();
                    @Override protected void afterHookedMethod(Param p) throws Throwable {
                        if (p.hasThrowable() || !(p.getResult() instanceof List)
                                || !MarketHomeNav.home(tag.get(p.thisObject))) return;
                        List<?> raw = (List<?>)p.getResult();
                        if (raw.size() > LIMIT || raw.size() < 2) return;
                        List<String> ids = new ArrayList<>(raw.size());
                        for (Object child : raw) {
                            if (!tab.isInstance(child)) return;
                            ids.add((String)tag.get(child));
                        }
                        List<?> filtered = MarketHomeNav.filter(raw,ids,settings);
                        if (filtered != raw) {
                            if (filtered.size() == 1) reducedToFeature.set(true);
                            p.setResult(filtered);
                            if (logged.compareAndSet(false,true))
                                HookEntry.report("hit market.home.nav " + raw.size() + " -> " + filtered.size());
                        }
                    }
                });
            }
            new MarketHomeBridge().observe(ctx, loader, tab, tag);
        } catch (Throwable e) { HookEntry.report("skip market.home.nav " + e.getClass().getSimpleName()); }
    }

    // On the phone layout the tab row also anchors the search bar below the status bar.
    // Removing that row leaves the full-height header with its search field at y=0.
    private static void keepPhoneHeader(ClassLoader loader, AtomicBoolean reduced) {
        try {
            Class<?> page = Reflect.findClass("com.xiaomi.market.h52native.pages.NativeHomePagePagerFragment",loader);
            Class<?> parent = Reflect.findClass("com.xiaomi.market.ui.PagerWebFragment",loader);
            if (!parent.isAssignableFrom(page)) return;
            // The Pad uses a different, single search view beside the tabs.
            Field full = field(page,"headerSearchBarViewFull"), half = field(page,"headerSearchBarViewHalf");
            Field row = field(page,"tabContainer"), base = field(parent,"basePagerTabContainer");
            Field info = field(parent,"pagerTabsInfo");
            Method tags = info.getType().getMethod("getTags");
            Method ready = page.getDeclaredMethod("onViewCreated",View.class,android.os.Bundle.class);
            if (ready.getReturnType() != void.class || !List.class.isAssignableFrom(tags.getReturnType())
                    || !View.class.isAssignableFrom(row.getType())) return;
            HookRuntime.hookMethod(ready,new MethodHook() {
                @Override protected void afterHookedMethod(Param p) throws Throwable {
                    if (p.hasThrowable() || !reduced.get()) return;
                    Object owner = p.thisObject, tabs = info.get(owner);
                    View header = (View)row.get(owner);
                    if (header == null || header != base.get(owner) || header.getVisibility() != View.GONE
                            || !(full.get(owner) instanceof View) || !(half.get(owner) instanceof View)
                            || tabs == null || !MarketHomeNav.featureOnly(tags.invoke(tabs))) return;
                    header.setVisibility(View.VISIBLE);
                    HookEntry.report("hit market.home.nav.phoneHeader");
                }
            });
        } catch (ReflectiveOperationException | IllegalArgumentException unsupported) {
            // Tablet or another header implementation. Keep its native layout.
        } catch (Throwable failure) { HookEntry.report("skip market.home.nav.phoneHeader " + failure.getClass().getSimpleName()); }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private void observe(Context ctx, ClassLoader loader, Class<?> tab, Field tag) throws Exception {
        Field sub = field(tab,"subTabs"), titles = field(tab,"titles");
        Class<?> pager = Reflect.findClass("com.xiaomi.market.ui.PagerTabsInfo",loader);
        Method create = pager.getDeclaredMethod("fromTabInfo",tab);
        if (create.getReturnType() != pager || !List.class.isAssignableFrom(sub.getType())) return;
        // Read the original model even when the getter returns a filtered copy.
        HookRuntime.hookMethod(create,new MethodHook() {
            @Override protected void afterHookedMethod(Param p) throws Throwable {
                if (p.hasThrowable() || p.args[0] == null || !MarketHomeNav.home(tag.get(p.args[0]))) return;
                List<?> raw = (List<?>)sub.get(p.args[0]);
                if (raw == null || raw.isEmpty() || raw.size() > LIMIT) return;
                JSONArray pairs = new JSONArray();
                boolean feature = false;
                for (Object item : raw) {
                    if (!tab.isInstance(item)) return;
                    String id = (String)tag.get(item);
                    if ("native_market_feature".equals(id)) feature = true;
                    if (MarketHomeNav.selectable(id))
                        pairs.put(new JSONArray().put(id).put(MarketHomeNav.title(id,titles.get(item))));
                }
                if (feature) snapshot = pairs.toString();
            }
        });
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent request) {
                if (isOrderedBroadcast() && ACTION.equals(request.getAction())
                        && Rules.MARKET.equals(request.getPackage()) && snapshot != null)
                    setResultData(snapshot);
            }
        };
        IntentFilter intentFilter = new IntentFilter(ACTION);
        if (Build.VERSION.SDK_INT >= 33)
            ctx.registerReceiver(receiver,intentFilter,PERMISSION,null,Context.RECEIVER_EXPORTED);
        else ctx.registerReceiver(receiver,intentFilter,PERMISSION,null);
        HookEntry.report("installed market.home.nav");
    }
}
