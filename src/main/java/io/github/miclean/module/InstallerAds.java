package io.github.miclean.module;

import android.content.SharedPreferences;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Installer 54502: promotion slots only. The real ad preference belongs to NativeAdWorker. */
final class InstallerAds {
    private static final String PROGRESS="com.miui.packageInstaller.ui.normalmode.InstallProgressActivity";
    enum Action { HIDE, LABEL, TIP }

    static void install(ClassLoader loader, SharedPreferences prefs) {
        int ads=0;
        if (bind(loader,prefs,"A0.c","o",boolean.class,Action.HIDE)) ads++;
        if (bind(loader,prefs,"A0.c","p",boolean.class,Action.HIDE)) ads++;
        if (bind(loader,prefs,"i2.n","w",boolean.class,Action.HIDE)) ads++;
        if (bind(loader,prefs,"w2.c","d",boolean.class,Action.HIDE,
                "com.miui.packageInstaller.model.CloudParams")) ads++;
        if (bind(loader,prefs,PROGRESS,"u2",boolean.class,Action.HIDE)) ads++;
        if (bind(loader,prefs,"com.miui.packageInstaller.view.InstallerActionButton",
                "setButtonText",void.class,Action.LABEL,"java.lang.CharSequence")) ads++;
        // Leave the menu intact. 54502's 0x7f0a01a9 is Report, not a market promotion.
        // p2 builds the optional promotion card alone, not the normal completion list.
        boolean tip=bind(loader,prefs,PROGRESS,"p2",List.class,Action.TIP);
        HookEntry.report("installed installer ads="+ads+"/6 tip="+(tip?1:0)+"/1 enabled="
                +prefs.getBoolean(Rules.INSTALLER_ADS,false)+"/"+prefs.getBoolean(Rules.INSTALLER_TIP,false));
    }

    private static boolean bind(ClassLoader loader, SharedPreferences prefs, String owner, String name,
            Class<?> result, Action action, String... parameters) {
        try {
            Class<?>[] types=new Class<?>[parameters.length];
            for(int i=0;i<types.length;i++)types[i]=Reflect.findClass(parameters[i],loader);
            Method method=Reflect.findClass(owner,loader).getDeclaredMethod(name,types);
            if(method.getReturnType()!=result)throw new NoSuchMethodException("return type");
            HookRuntime.hookMethod(method,callback(prefs,action,owner+"."+name));
            return true;
        } catch (Exception | LinkageError error) {
            HookEntry.report("skip installer "+owner+"."+name+": "+error.getClass().getSimpleName());
            return false;
        }
    }

    static MethodHook callback(SharedPreferences prefs, Action action, String id) {
        String key=action==Action.TIP?Rules.INSTALLER_TIP:Rules.INSTALLER_ADS;
        return new MethodHook() {
            final AtomicBoolean logged=new AtomicBoolean();
            void hit(){
                if (logged.compareAndSet(false,true) && id!=null) HookEntry.report("hit installer "+id);
            }
            @Override protected void beforeHookedMethod(Param p) {
                if(!prefs.getBoolean(key,false))return;
                if(action==Action.LABEL) {
                    if(!(p.args[0] instanceof CharSequence))return;
                    String text=p.args[0].toString().trim();
                    if(!"查找类似应用".equals(text)&&!"查找相似应用".equals(text))return;
                    p.args[0]="";
                } else if(action==Action.TIP) p.setResult(new ArrayList<>());
                else p.setResult(false);
                hit();
            }
        };
    }
    private InstallerAds() {}
}
