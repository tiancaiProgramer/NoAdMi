package io.github.miclean.module;

import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;

/** Hide native tab views while preserving all original pager and fragment indices. */
public final class HomeTabHooks {
    private HomeTabHooks() {}

    public static void install(ClassLoader loader, final Set<String> hidden, boolean play1110, boolean play108) {
        try {
            Class<?> indicatorClass = Reflect.findClass(
                "com.xiaomi.smarthome.newui.buttomtab.TabPageIndicatorNew", loader);
            Method refresh;
            String descriptorField;
            if (play108) {
                // 10.8.825 stores the descriptor in the pager's navigator, not every child view.
                Class<?> descriptor = Reflect.findClass("_m_j.nx3", loader);
                Class<?> navigator = Reflect.findClass("com.xiaomi.smarthome.tab.TabNavigator", loader);
                Class<?> tabId = Reflect.findClass("com.xiaomi.smarthome.tab.TabId", loader);
                if (!tabId.isEnum() || descriptor.getDeclaredField("OooO00o").getType() != tabId
                        || navigator.getDeclaredMethod("OooO00o", int.class).getReturnType() != descriptor
                        || Reflect.findClass("_m_j.if5", loader).getDeclaredField("OooO0o0").getType() != navigator)
                    throw new NoSuchMethodException("Play navigator shape");
                refresh = indicatorClass.getDeclaredMethod("OooO00o");
                descriptorField = null;
            } else try {
                refresh = indicatorClass.getDeclaredMethod("notifyDataSetChanged");
                descriptorField = "tab";
            } catch (NoSuchMethodException ignored) {
                // Both Play builds obfuscate the TabView and its descriptor differently.
                descriptorField = play1110 ? "Ooooooo" : "o00O0O";
                Class<?> tab = Reflect.findClass(play1110 ? "_m_j.w8f" : "_m_j.s1e", loader);
                Class<?> descriptor = Reflect.findClass(play1110 ? "_m_j.v57" : "_m_j.hh6", loader);
                Class<?> tabId = Reflect.findClass("com.xiaomi.smarthome.tab.TabId", loader);
                if (!tabId.isEnum() || tab.getDeclaredField(descriptorField).getType() != descriptor
                        || descriptor.getDeclaredField("OooO00o").getType() != tabId
                        || tab.getDeclaredMethod("setTabInfo", descriptor).getReturnType() != void.class)
                    throw new NoSuchMethodException("Play tab shape");
                refresh = indicatorClass.getDeclaredMethod("OooO00o");
            }
            if (refresh.getReturnType() != void.class || Modifier.isStatic(refresh.getModifiers()))
                throw new NoSuchMethodException("tab refresh shape");
            final String field = descriptorField;
            HookRuntime.hookMethod(refresh, new MethodHook() {
                    private final AtomicBoolean logged = new AtomicBoolean();
                    @Override protected void afterHookedMethod(Param p) {
                        if (p.hasThrowable() || !(p.thisObject instanceof ViewGroup)) return;
                        try {
                            ViewGroup indicator = (ViewGroup) p.thisObject;
                            if (indicator.getChildCount() == 0) return;
                            Object navigator = null;
                            if (play108) {
                                Object pager = Reflect.getObjectField(indicator, "OooOooO");
                                Object adapter = Reflect.callMethod(pager, "getAdapter");
                                navigator = Reflect.getObjectField(adapter, "OooO0o0");
                            }
                            List<String> original = new ArrayList<>();
                            for (int i = 0; i < indicator.getChildCount(); i++) {
                                Object descriptor = play108 ? Reflect.callMethod(navigator, "OooO00o", i)
                                        : Reflect.getObjectField(indicator.getChildAt(i), field);
                                original.add(id(descriptor));
                            }
                            if (original.isEmpty()) return;
                            List<String> retained = Rules.retainedTabs(original, hidden);
                            // Includes the all-hidden fallback. Never create a missing native tab.
                            for (int i = 0; i < original.size(); i++) {
                                View tab = indicator.getChildAt(i);
                                int visibility = retained.contains(original.get(i)) ? View.VISIBLE : View.GONE;
                                if (tab.getVisibility() != visibility) tab.setVisibility(visibility);
                            }
                            int selected = (Integer) Reflect.callMethod(indicator, "getSelectedTabIndex");
                            int target = Rules.visibleTabIndex(original, hidden, selected);
                            if (target != selected) Reflect.callMethod(indicator, "setCurrentItem", target);
                            if (logged.compareAndSet(false, true)) {
                                HookEntry.report("hit home.tabs.custom visible=" + retained + " nativeCount=" + original.size());
                            }
                        } catch (Throwable e) {
                            HookEntry.report("skip home.tabs.custom: " + e.getClass().getSimpleName());
                        }
                    }
                });
            HookEntry.report("installed home.tabs.custom native-indices refresh=" + refresh.getName());
        } catch (Throwable e) {
            HookEntry.report("skip home.tabs.custom: " + e.getClass().getSimpleName());
        }
    }

    private static String id(Object descriptor) {
        Object value = Reflect.getObjectField(descriptor, "OooO00o");
        if (!(value instanceof Enum<?>)) throw new IllegalStateException("Unknown tab descriptor");
        return ((Enum<?>) value).name();
    }
}
