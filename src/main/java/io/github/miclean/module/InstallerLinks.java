package io.github.miclean.module;

/** Navigation only. These destinations are neither ad preferences nor bulk actions. */
final class InstallerLinks {
    static String guardRoute(int state) {
        if (state != 0 && state != 1) throw new IllegalArgumentException("未知的安全守护状态");
        return "miui_packageinstaller://" + Rules.INSTALLER + (state == 1 ? "/safe_mode_settings" : "/safe_mode");
    }

    static String[] verifyPage(boolean current) {
        return new String[]{"am", "start", "--user", "0", "-W", "-n",
                Rules.INSTALLER + "/com.miui.packageInstaller.ui.secure.SecurityModeVerifyActivity",
                "--ez", "secure_mode_verification", Boolean.toString(current)};
    }

    private InstallerLinks() {}
}
