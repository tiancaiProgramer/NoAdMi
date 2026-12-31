package io.github.miclean.module;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;

public final class InstallerAdsTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args) throws Throwable {
        check(Rules.targetProcess(Rules.INSTALLER,Rules.INSTALLER));
        check(!Rules.targetProcess(Rules.INSTALLER,Rules.INSTALLER+":remote"));
        check(!InstallerBuild.matches(54502,"missing.apk")&&!InstallerBuild.matches(54502,"build.py"));
        if(args.length>0)check(InstallerBuild.matches(54502,args[0])&&!InstallerBuild.matches(54503,args[0]));
        check(BulkEnablePolicy.eligible(Rules.INSTALLER_ADS)&&BulkEnablePolicy.eligible(Rules.INSTALLER_TIP));
        check(!BulkEnablePolicy.eligible("installer_content"));
        ClassLoader loader=InstallerAdsTest.class.getClassLoader();
        Set<String> on=new HashSet<>();
        SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(loader,new Class[]{SharedPreferences.class},
                (o,m,a)->{if(!"getBoolean".equals(m.getName()))throw new AssertionError();return on.contains(a[0]);});
        MethodHook hide=InstallerAds.callback(prefs,InstallerAds.Action.HIDE,null);
        MethodHook tip=InstallerAds.callback(prefs,InstallerAds.Action.TIP,null);
        MethodHook label=InstallerAds.callback(prefs,InstallerAds.Action.LABEL,null);
        for(int mask=0;mask<4;mask++){
            boolean ads=(mask&1)!=0,card=(mask&2)!=0;
            on.clear();
            if(ads)on.add(Rules.INSTALLER_ADS);
            if(card)on.add(Rules.INSTALLER_TIP);
            MethodHook.Param p=new MethodHook.Param(null,new Object[0]);
            hide.beforeHookedMethod(p);
            check(p.stopped==ads&&(!ads||Boolean.FALSE.equals(p.getResult())));
            p=new MethodHook.Param(null,new Object[0]);
            tip.beforeHookedMethod(p);
            check(p.stopped==card&&(!card||Collections.emptyList().equals(p.getResult())));
            for(String text:new String[]{"查找类似应用","查找相似应用","继续安装","取消安装","完成","安全提醒","查看类似应用详情","已通过安全检测的应用","举报","单次安装授权"}){
                p=new MethodHook.Param(null,new Object[]{text});
                label.beforeHookedMethod(p);
                check(!p.stopped&&(ads&&text.startsWith("查找")?"":text).equals(p.args[0]));
            }
        }
        System.out.println("PASS: installer build, simultaneous/independent flags, label boundaries");
    }
}
