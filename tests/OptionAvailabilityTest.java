package io.github.miclean.module;
import java.util.*;
public final class OptionAvailabilityTest {
    static int checked;
    static void check(boolean value){ if(!value) throw new AssertionError("availability "+checked);checked++; }
    public static void main(String[] args) {
        check(!OptionAvailability.hasAds(Collections.emptySet()));
        check(!OptionAvailability.hasAds(Collections.singleton(Rules.ACCOUNT)));
        for (String app:Arrays.asList(Rules.HOME,Rules.HEALTH,Rules.HEALTH_PLAY,Rules.MARKET,Rules.BROWSER,
                Rules.SECURITY_ADD,Rules.SECURITY_CENTER)) check(OptionAvailability.hasAds(Collections.singleton(app)));
        check(!OptionAvailability.hasBanner(5003422,0x888c856aL));
        check(OptionAvailability.hasBanner(5003422,1L));
        check(OptionAvailability.hasBanner(5003423,0x888c856aL));
        check(OptionAvailability.playHome(11100702,null));
        check(!OptionAvailability.playHome(110817051,null));
        check(!OptionAvailability.playHome(123456789,"com.xiaomi.market"));
        check(OptionAvailability.playHome(12345678,"com.android.vending"));
        System.out.println("PASS: "+checked+" installed app, empty category, distribution and banner checks");
    }
}
