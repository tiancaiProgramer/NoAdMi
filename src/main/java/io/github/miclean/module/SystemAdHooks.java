package io.github.miclean.module;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Rules are opt-in and restricted to these two system apps' main UI processes. */
final class SystemAdHooks {
    private static final String GAME_ACTIVITY = "com.miui.gamebooster.GameBoosterRichWebActivity";
    private static final String NETWORK_ACTIVITY = "com.miui.networkassistant.ui.NetworkAssistantActivity";
    private static final String MAIN_TOOLBAR = "com.miui.networkassistant.ui.view.MainToolbarItemView";

    static void network(ClassLoader loader, SharedPreferences prefs) {
        boolean[] selected = new boolean[Rules.NETWORK_KEYS.length];
        boolean hideProductPromotions = prefs.getBoolean(Rules.NETWORK_PRODUCT_PROMOTION, false);
        boolean any = hideProductPromotions;
        for (int i = 0; i < selected.length; i++) {
            selected[i] = prefs.getBoolean(Rules.NETWORK_KEYS[i], false);
            any |= selected[i];
        }
        if (!any) return;
        if (hideProductPromotions) {
            try {
                NetworkProductPromotions.install(loader, Reflect.findClass(NETWORK_ACTIVITY, loader));
            } catch (Throwable e) {
                HookEntry.report("skip system.network.product-feed: " + e.getClass().getSimpleName());
            }
        }
        try {
            Reflect.findAndHookMethod(NETWORK_ACTIVITY, loader,
                "onCreate", Bundle.class, new MethodHook() {
                    @Override protected void afterHookedMethod(Param p) {
                        if (p.hasThrowable() || !(p.thisObject instanceof Activity)) return;
                        View root = ((Activity) p.thisObject).getWindow().getDecorView();
                        NetworkWatcher watcher = new NetworkWatcher(root, selected, hideProductPromotions);
                        root.addOnAttachStateChangeListener(watcher);
                        watcher.observe();
                        watcher.apply();
                    }
                });
            HookEntry.report("installed system.network.items");
        } catch (Throwable e) { HookEntry.report("skip system.network.items: " + e.getClass().getSimpleName()); }
    }

    static void game(ClassLoader loader, SharedPreferences prefs) {
        if (prefs.getBoolean(Rules.GAME_RECOMMEND_SWITCH, false)) {
            // SecurityAdd can ship either page or both on the same ROM.
            Class<?> nativePage = Reflect.findClassIfExists(
                    "com.miui.gamebooster.homepage.game.GamePageFragment", loader);
            if (nativePage != null) gameNativeRecommendation(nativePage);
            if (Reflect.findClassIfExists(GAME_ACTIVITY, loader) != null) gameWebPromotions(loader);
        }
        if (prefs.getBoolean(Rules.GAME_POPUP_SWITCH, false)) {
            try {
                Class<?> cls = Reflect.findClass("com.miui.gamebooster.xunyou.XunYouGuideDialogUtils", loader);
                Method method = cls.getDeclaredMethod("isShowNewUserDialog");
                if (method.getReturnType() != boolean.class
                        || !java.lang.reflect.Modifier.isStatic(method.getModifiers()))
                    throw new NoSuchMethodException("new user condition contract");
                HookRuntime.hookMethod(method, new MethodHook() {
                        final AtomicBoolean logged = new AtomicBoolean();
                        @Override protected void beforeHookedMethod(Param p) {
                            p.setResult(false);
                            if (logged.compareAndSet(false, true)) HookEntry.report("hit system.game.xunyou-new-user");
                        }
                    });
                HookEntry.report("installed system.game.xunyou-new-user");
            } catch (Throwable e) { HookEntry.report("skip system.game.xunyou-new-user: " + e.getClass().getSimpleName()); }
        }
    }

    private static void gameNativeRecommendation(Class<?> page) {
        try {
            Method method = page.getDeclaredMethod("shouldShowRecommendCard");
            if (method.getReturnType() != boolean.class || Modifier.isStatic(method.getModifiers()))
                throw new NoSuchMethodException("native recommendation visibility");
            HookRuntime.hookMethod(method, new MethodHook() {
                private final AtomicBoolean checked = new AtomicBoolean();
                private final AtomicBoolean hidden = new AtomicBoolean();

                @Override protected void afterHookedMethod(Param p) {
                    if (p.hasThrowable()) return;
                    if (checked.compareAndSet(false, true))
                        HookEntry.report("checked system.game.native-recommendation");
                    if (!Boolean.TRUE.equals(p.getResult())) return;
                    p.setResult(Boolean.FALSE);
                    if (hidden.compareAndSet(false, true))
                        HookEntry.report("hit system.game.native-recommendation");
                }
            });
            HookEntry.report("installed system.game.native-recommendation");
        } catch (Throwable e) {
            HookEntry.report("skip system.game.native-recommendation: " + e.getClass().getSimpleName());
        }
    }

    private static void gameWebPromotions(ClassLoader loader) {
        // Match the WebView client by its callback, not the Android or HyperOS version.
        for (int suffix : new int[]{10, 11}) {
            Class<?> client = Reflect.findClassIfExists(GAME_ACTIVITY + "$" + suffix, loader);
            if (client == null || !WebViewClient.class.isAssignableFrom(client)) continue;
            try {
                Method method = client.getDeclaredMethod("onPageFinished", WebView.class, String.class);
                if (method.getReturnType() != void.class || Modifier.isStatic(method.getModifiers())) continue;
                HookRuntime.hookMethod(method, new MethodHook() {
                    @Override protected void afterHookedMethod(Param p) {
                        if (p.hasThrowable() || !(p.args[0] instanceof WebView)) return;
                        WebView web = (WebView) p.args[0];
                        if (!GameHomePage.matches((String) p.args[1]) || !GameHomePage.matches(web.getUrl())) return;
                        web.evaluateJavascript(GameHomeScript.source(), null);
                    }
                });
                HookEntry.report("installed system.game.web-promotions " + client.getName());
            } catch (NoSuchMethodException ignored) {
                // Some builds use this anonymous class for a different callback.
            } catch (Throwable e) {
                HookEntry.report("skip system.game.web-promotions: " + e.getClass().getSimpleName());
            }
        }
    }

    private static final class NetworkWatcher implements ViewTreeObserver.OnGlobalLayoutListener,
            View.OnAttachStateChangeListener {
        final View root;
        final boolean[] selected;
        final int productListId;
        boolean productPromotionLogged;
        final boolean[] logged = new boolean[Rules.NETWORK_KEYS.length];
        final Map<View, Integer> hidden = new HashMap<>();
        ViewTreeObserver observer;
        boolean applying;
        NetworkWatcher(View root, boolean[] selected, boolean hideProductPromotions) {
            this.root = root;
            this.selected = selected.clone();
            this.productListId = hideProductPromotions
                    ? root.getResources().getIdentifier("product_list", "id", Rules.SECURITY_CENTER) : 0;
        }
        void observe() {
            if (!root.isAttachedToWindow()) return;
            if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
            observer = root.getViewTreeObserver();
            observer.addOnGlobalLayoutListener(this);
        }
        @Override public void onViewAttachedToWindow(View v) { observe(); apply(); }
        @Override public void onViewDetachedFromWindow(View v) {
            if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
            observer = null;
        }
        @Override public void onGlobalLayout() { apply(); }
        void apply() {
            if (applying) return;
            applying = true;
            try { visit(root); }
            catch (RuntimeException ignored) { /* Never interrupt traffic-management UI. */ }
            finally { applying = false; }
        }
        void visit(View view) {
            String name = view.getClass().getName();
            if (name.equals(MAIN_TOOLBAR)
                    || name.equals("com.miui.networkassistant.ui.view.EnhancedToolbarItemView")
                    || name.equals("com.miui.networkassistant.ui.view.EnhancedBannerItemView")) {
                String titleId = name.endsWith("EnhancedToolbarItemView") ? "tv_tab_title"
                    : name.endsWith("EnhancedBannerItemView") ? "tv_title" : "name";
                int id = view.getResources().getIdentifier(titleId, "id", Rules.SECURITY_CENTER);
                View title = id == 0 ? null : view.findViewById(id);
                String text = title instanceof TextView ? ((TextView) title).getText().toString() : null;
                int item = Rules.networkItem(text);
                boolean productPromotion = productListId != 0 && name.equals(MAIN_TOOLBAR)
                        && view.getParent() instanceof View && ((View) view.getParent()).getId() == productListId
                        && NetworkProductPromotions.matches(text);
                if ((item >= 0 && selected[item]) || productPromotion) {
                    if (!hidden.containsKey(view)) hidden.put(view, view.getVisibility());
                    if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
                    if (productPromotion && !productPromotionLogged) {
                        productPromotionLogged = true;
                        HookEntry.report("hit system.network.product-feed-view-fallback");
                    }
                    if (item >= 0 && selected[item] && !logged[item]) {
                        logged[item] = true;
                        HookEntry.report("hit " + Rules.NETWORK_KEYS[item]);
                    }
                } else if (hidden.containsKey(view)) {
                    view.setVisibility(hidden.remove(view));
                }
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) visit(group.getChildAt(i));
            }
        }
    }
    private SystemAdHooks() {}
}
