package io.github.miclean.module;

import android.content.SharedPreferences;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Only installed inside the market main process. Never persist a filtered server config. */
final class MarketNavigationHooks {
    private static final String ROOT = "com.xiaomi.market.";

    static void install(ClassLoader loader, SharedPreferences prefs) {
        Set<MarketTab> hidden = EnumSet.noneOf(MarketTab.class);
        for (MarketTab tab : MarketTab.values()) if (prefs.getBoolean(tab.key, false)) hidden.add(tab);
        if (!hidden.isEmpty()) {
            try { tabs(loader, hidden); }
            catch (Throwable error) { HookEntry.report("skip market.tabs " + error.getClass().getSimpleName()); }
        }
        if (prefs.getBoolean(PromotionRules.MARKET_MINE_BANNER, false)) {
            try { carousel(loader); }
            catch (Throwable error) { HookEntry.report("skip market.mine.carousel " + error.getClass().getSimpleName()); }
            try { carouselBinding(loader); }
            catch (Throwable error) { HookEntry.report("skip market.mine.binding " + error.getClass().getSimpleName()); }
            try { modernBanner(loader); }
            catch (Throwable error) { HookEntry.report("skip market.mine.banner " + error.getClass().getSimpleName()); }
        }
    }

    // The Mine page has its own nested pager. Never collapse a pager shared with other tabs.
    static boolean recommendationsOnly(Object tags) {
        if (!(tags instanceof List)) return false;
        List<?> items = (List<?>)tags;
        return items.size() == 1 && "native_market_myFavorite".equals(items.get(0));
    }

    static void mineRecommendations(ClassLoader loader) {
        try {
            Class<?> page = Reflect.findClassIfExists(ROOT + "h52native.pages.NativeMinePagerFragment", loader);
            if (page == null) return;
            Class<?> parent = Reflect.findClass(ROOT + "ui.PagerWebFragment", loader);
            if (!parent.isAssignableFrom(page)) return;
            Field info = field(parent, "pagerTabsInfo");
            Method tags = info.getType().getMethod("getTags");
            Field pager = field(parent, "pager");
            Field header = field(parent, "basePagerTabContainer");
            if (!List.class.isAssignableFrom(tags.getReturnType())
                    || !View.class.isAssignableFrom(pager.getType())
                    || !View.class.isAssignableFrom(header.getType())) return;
            MethodHook hide = new MethodHook() {
                private final Map<View,Integer> previous = new WeakHashMap<>();
                private final AtomicBoolean logged = new AtomicBoolean();
                private void update(View view, boolean hide) {
                    if (view == null) return;
                    if (hide) {
                        if (view.getVisibility() == View.GONE) return;
                        previous.putIfAbsent(view, view.getVisibility());
                        view.setVisibility(View.GONE);
                    } else {
                        Integer saved = previous.remove(view);
                        if (saved != null && view.getVisibility() == View.GONE) view.setVisibility(saved);
                    }
                }
                @Override protected void afterHookedMethod(Param p) throws Throwable {
                    if (p.hasThrowable()) return;
                    Object tabs = info.get(p.thisObject);
                    boolean only = tabs != null && recommendationsOnly(tags.invoke(tabs));
                    View list = (View)pager.get(p.thisObject);
                    update(list, only);
                    update((View)header.get(p.thisObject), only);
                    if (only && list != null && logged.compareAndSet(false, true))
                        HookEntry.report("hit market.mine.recommendations");
                }
            };
            HookRuntime.hookMethod(page.getDeclaredMethod("onActivityCreated", android.os.Bundle.class), hide);
            HookEntry.report("installed market.mine.recommendations");
            // Re-evaluate after returning from another tab or rotating the tablet.
            try { HookRuntime.hookMethod(page.getDeclaredMethod("onResumeAndSelectChange", boolean.class, boolean.class), hide); }
            catch (NoSuchMethodException ignored) {}
            try { HookRuntime.hookMethod(page.getDeclaredMethod("onConfigurationChanged", android.content.res.Configuration.class), hide); }
            catch (NoSuchMethodException ignored) {}
        } catch (Throwable error) {
            HookEntry.report("skip market.mine.recommendations " + error.getClass().getSimpleName());
        }
    }

    private static void tabs(ClassLoader loader, Set<MarketTab> hidden) throws Exception {
        Class<?> config = Reflect.findClass(ROOT + "model.PageConfig", loader);
        Class<?> tab = Reflect.findClass(ROOT + "model.TabInfo", loader);
        Field current = field(config, "tabs");
        Field index = field(config, "defaultSelectedBottomTabIndex");
        if (index.getType() != int.class || !Modifier.isStatic(index.getModifiers())
                || Modifier.isFinal(index.getModifiers()) || !listField(current)) return;
        Field optional;
        try { optional = field(config, "backupTabs"); }
        catch (NoSuchFieldException absent) { optional = null; }
        final Field backup = optional != null && listField(optional) ? optional : null;
        MethodHook filter = new MethodHook() {
            final AtomicBoolean logged = new AtomicBoolean();
            @Override protected void afterHookedMethod(Param p) throws Throwable {
                if (p.hasThrowable()) return;
                Object owner = config.isInstance(p.getResult()) ? p.getResult() : p.thisObject;
                if (!config.isInstance(owner)) return;
                List<?> before = (List<?>)current.get(owner);
                List<?> after = retained(before, tab, hidden);
                List<?> saved = backup == null ? null : (List<?>)backup.get(owner);
                List<?> nextSaved = retained(saved, tab, hidden);
                if (after != before) {
                    int next = remap(before, after, index.getInt(null));
                    current.set(owner, after);
                    index.setInt(null, next);
                    if (logged.compareAndSet(false, true))
                        HookEntry.report("hit market.tabs " + before.size() + " -> " + after.size());
                }
                if (saved != nextSaved) backup.set(owner, nextSaved);
            }
        };
        // 5.22.2 resolves tabs in initTabs. Newer builds switch layouts in updateTabs.
        if (!attach(config, "updateTabs", void.class, filter, boolean.class))
            attach(config, "initTabs", void.class, filter, org.json.JSONObject.class, boolean.class);
        attach(config, "getDefaultPageConfig", config, filter, String.class);
        // Cached configurations can reach the tab activity without a fresh initTabs call.
        for (String name : new String[]{"ui.MarketTabActivity", "business_ui.main.MarketTabActivity"}) {
            Class<?> activity = Reflect.findClassIfExists(ROOT + name, loader);
            if (activity != null) attach(activity, "getPageConfig", config, filter);
        }
        Class<?> reader = Reflect.findClassIfExists(ROOT + "data.WebResourceManager$Config", loader);
        if (reader != null) attach(reader, "readPageConfig", config, filter);
    }

    private static boolean attach(Class<?> owner, String name, Class<?> result, MethodHook hook, Class<?>... args) {
        try {
            Method method = owner.getDeclaredMethod(name, args);
            if (method.getReturnType() != result || Modifier.isStatic(method.getModifiers()) != (result == owner))
                return false;
            HookRuntime.hookMethod(method, hook);
            HookEntry.report("installed market.tabs " + name);
            return true;
        } catch (NoSuchMethodException absent) { return false; }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static boolean listField(Field field) {
        return !Modifier.isStatic(field.getModifiers()) && List.class.isAssignableFrom(field.getType())
                && field.getType().isAssignableFrom(ArrayList.class);
    }

    static List<?> retained(List<?> original, Class<?> type, Set<MarketTab> hidden) {
        if (original == null || original.size() < 2) return original;
        List<Object> result = new ArrayList<>();
        for (Object item : original) {
            if (!type.isInstance(item)) return original;
            Object tag = Reflect.getObjectField(item, "tag");
            Object titles;
            try { titles = Reflect.getObjectField(item, "titles"); }
            catch (IllegalArgumentException absent) { titles = null; }
            MarketTab id = MarketTab.match(tag instanceof String ? (String)tag : null,
                    titles instanceof Map ? ((Map<?,?>)titles).values() : null);
            if (id == null || !hidden.contains(id)) result.add(item);
        }
        return result.isEmpty() || result.size() == original.size() ? original : result;
    }

    static int remap(List<?> before, List<?> after, int selected) {
        if (selected >= 0 && selected < before.size())
            for (int i = 0; i < after.size(); i++) if (after.get(i) == before.get(selected)) return i;
        return 0;
    }

    static Map<?,?> withoutBanner(Map<?,?> original, Class<?> type) {
        Map<Object,Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?,?> entry : original.entrySet())
            if (!type.isInstance(entry.getValue())) copy.put(entry.getKey(), entry.getValue());
        return copy.size() == original.size() ? original : copy;
    }

    private static void carousel(ClassLoader loader) throws Exception {
        Class<?> page = Reflect.findClassIfExists(ROOT + "h52native.pages.NativeMinePagerFragment", loader);
        if (page == null) return;
        Class<?> banner = Reflect.findClass(ROOT + "h52native.componentbeans.MineMiddleBannerData", loader);
        Method parse = page.getDeclaredMethod("parseMenuData", org.json.JSONArray.class);
        if (parse.getReturnType() != Map.class) return;
        HookRuntime.hookMethod(parse, new MethodHook() {
            final AtomicBoolean logged = new AtomicBoolean();
            @Override protected void afterHookedMethod(Param p) {
                if (p.hasThrowable() || !(p.getResult() instanceof Map)) return;
                Map<?,?> original = (Map<?,?>)p.getResult();
                Map<?,?> filtered = withoutBanner(original, banner);
                if (filtered != original) {
                    p.setResult(filtered);
                    if (logged.compareAndSet(false, true)) HookEntry.report("hit market.mine.carousel");
                }
            }
        });
        HookEntry.report("installed market.mine.carousel");
    }

    // Pad 8.23.0 can bind cached menu data. Leave the host map and non-banner rows intact.
    private static void carouselBinding(ClassLoader loader) throws Exception {
        Class<?> view = Reflect.findClassIfExists(ROOT + "h52native.view.MineMiddleView", loader);
        if (view == null) return;
        try { view.getDeclaredMethod("addBanner", Map.Entry.class,
                Reflect.findClass(ROOT + "h52native.INativeFragmentContext", loader)); }
        catch (NoSuchMethodException noCarousel) { return; }
        Class<?> banner = Reflect.findClass(ROOT + "h52native.componentbeans.MineMiddleBannerData", loader);
        Class<?> context = Reflect.findClass(ROOT + "h52native.INativeFragmentContext", loader);
        Method bind = view.getDeclaredMethod("bindData", context, Map.class);
        if (bind.getReturnType() != void.class || Modifier.isStatic(bind.getModifiers())) return;
        HookRuntime.hookMethod(bind, new MethodHook() {
            final AtomicBoolean logged = new AtomicBoolean();
            @Override protected void beforeHookedMethod(Param p) {
                if (!(p.args[1] instanceof Map)) return;
                Map<?,?> original = (Map<?,?>)p.args[1];
                Map<?,?> filtered = withoutBanner(original, banner);
                if (filtered != original) {
                    p.args[1] = filtered;
                    if (logged.compareAndSet(false, true)) HookEntry.report("hit market.mine.binding");
                }
            }
        });
        HookEntry.report("installed market.mine.binding");
    }

    private static void modernBanner(ClassLoader loader) {
        Class<?> banner = Reflect.findClassIfExists(ROOT + "common.component.mine_feedback.MineFeedbackBannerView", loader);
        if (banner != null && View.class.isAssignableFrom(banner)) {
            MethodHook collapse = new MethodHook() {
                @Override protected void beforeHookedMethod(Param p) {
                    ((View)p.thisObject).setVisibility(View.GONE);
                    p.setResult(null);
                }
            };
            for (Method m : banner.getDeclaredMethods())
                if (!Modifier.isStatic(m.getModifiers()) && m.getReturnType() == void.class
                        && Arrays.asList("bindData","onBindData","showView","initViewByCache").contains(m.getName()))
                    HookRuntime.hookMethod(m, collapse);
        }
        Class<?> page = Reflect.findClassIfExists(ROOT + "business_ui.main.mine.NativeMinePagerFragment", loader);
        if (page == null) return;
        try {
            Method bind = page.getDeclaredMethod("bindAdFragmentView", int.class);
            Method hidden = page.getDeclaredMethod("onAdModuleHidden");
            if (bind.getReturnType() == void.class && hidden.getReturnType() == void.class) {
                hidden.setAccessible(true);
                HookRuntime.hookMethod(bind, new MethodHook() {
                    @Override protected void beforeHookedMethod(Param p) throws Throwable {
                        hidden.invoke(p.thisObject);
                        p.setResult(null);
                    }
                });
            }
        } catch (NoSuchMethodException absent) { /* Some layouts only have the feedback banner. */ }
        for (String name : new String[]{"initView", "onResume"}) {
            try {
                Method m = page.getDeclaredMethod(name);
                if (m.getReturnType() != void.class || Modifier.isStatic(m.getModifiers())) continue;
                Field container = field(page, "mineFeedbackBannerLayout");
                HookRuntime.hookMethod(m, new MethodHook() {
                    @Override protected void afterHookedMethod(Param p) throws Throwable {
                        if (p.hasThrowable()) return;
                        Object view = container.get(p.thisObject);
                        if (view instanceof View) ((View)view).setVisibility(View.GONE);
                    }
                });
            } catch (ReflectiveOperationException absent) { /* No matching container. */ }
        }
    }
}
