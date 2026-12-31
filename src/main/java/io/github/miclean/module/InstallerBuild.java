package io.github.miclean.module;

import android.content.pm.PackageInfo;
import java.io.FileInputStream;
import java.security.MessageDigest;

/** Obfuscated methods and resource ids are only valid for this installer build. */
final class InstallerBuild {
    private static final String SHA256 = "9df4851c315ddc87a9e14889bc7f38a36a6bedce7b4f8a6451374cada7d8df5c";

    static boolean matches(PackageInfo info) {
        return info != null && Rules.INSTALLER.equals(info.packageName) && info.applicationInfo != null
                && matches(info.versionCode, info.applicationInfo.sourceDir);
    }

    static boolean matches(int version, String path) {
        if (version != 54502 || path == null) return false;
        try (FileInputStream in = new FileInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) != -1;) digest.update(buf, 0, n);
            byte[] actual = digest.digest();
            for (int i = 0; i < actual.length; i++)
                if ((actual[i] & 255) != Integer.parseInt(SHA256.substring(i*2, i*2+2), 16)) return false;
            return true;
        } catch (Exception unavailable) { return false; }
    }
    private InstallerBuild() {}
}
