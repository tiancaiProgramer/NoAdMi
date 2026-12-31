package io.github.miclean.module;

import java.util.Arrays;

public final class InstallerLinksTest {
    public static void main(String[] args) {
        String prefix = "miui_packageinstaller://com.miui.packageinstaller/";
        if (!(prefix + "safe_mode").equals(InstallerLinks.guardRoute(0))
                || !(prefix + "safe_mode_settings").equals(InstallerLinks.guardRoute(1)))
            throw new AssertionError("wrong guard page");
        try { InstallerLinks.guardRoute(-1); throw new AssertionError("invalid state accepted"); }
        catch (IllegalArgumentException expected) { }
        for (boolean current : new boolean[]{false, true}) {
            String[] expected = {"am", "start", "--user", "0", "-W", "-n",
                    "com.miui.packageinstaller/com.miui.packageInstaller.ui.secure.SecurityModeVerifyActivity",
                    "--ez", "secure_mode_verification", String.valueOf(current)};
            if (!Arrays.equals(expected, InstallerLinks.verifyPage(current))) throw new AssertionError("not navigation only");
        }
        System.out.println("PASS: installer links, state routing and fixed navigation arguments");
    }
}
