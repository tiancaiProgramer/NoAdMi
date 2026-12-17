package io.github.miclean.module;

import java.net.URI;

final class GameHomePage {
    private GameHomePage() {}

    static boolean matches(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || !"gamespace.sec.miui.com".equals(uri.getRawAuthority()))
                return false;
            String path = uri.getRawPath();
            return path.isEmpty() || "/".equals(path) || "/gamespace".equals(path);
        } catch (IllegalArgumentException invalidUrl) {
            return false;
        }
    }
}
