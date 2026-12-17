package io.github.miclean.module;

public final class GameHomePageTest {
    public static void main(String[] args) {
        String host = "https://gamespace.sec.miui.com";
        for (String suffix : new String[]{"", "/", "/#/gamespace", "/gamespace?from=shortcut"}) {
            if (!GameHomePage.matches(host + suffix)) throw new AssertionError(suffix);
        }
        for (String other : new String[]{null, "bad uri", "https:", "http://gamespace.sec.miui.com/",
                host + "/Bonus", host + "/gamecenter/how-to-play", host + ".example.org/",
                host + "@example.org/", host + "/%2F"}) {
            if (GameHomePage.matches(other)) throw new AssertionError(other);
        }
        System.out.println("PASS: Game assistant home URL boundaries");
    }
}
