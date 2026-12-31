package io.github.miclean.module;
import java.util.*;

public final class MarketHomeNavTest {
    static int n;
    static void check(boolean pass) { if (!pass) throw new AssertionError("nav "+n); n++; }
    public static void main(String[] args) {
        String home = "native_market_feature", cat = "Classification";
        check(MarketHomeNav.featureOnly(Collections.singletonList(home)));
        check(!MarketHomeNav.featureOnly(Arrays.asList(home,cat)));
        check(!MarketHomeNav.featureOnly(Collections.singletonList(cat)));
        check(!MarketHomeNav.featureOnly(Collections.emptyList()));
        check(!MarketHomeNav.featureOnly(null));
        check(!MarketHomeNav.featureOnly(home));
        check(MarketHomeNav.home("native_market_home") && MarketHomeNav.home("index"));
        check(!MarketHomeNav.home("native_market_mine") && !MarketHomeNav.home("native_market_game"));
        check(!BulkEnablePolicy.eligible(MarketHomeNav.ENABLED) && !BulkEnablePolicy.eligible(MarketHomeNav.AUTO));
        for (String extra : Arrays.asList("PadArea","dapingbibei","promo_Summer-1")) {
            List<String> original = Collections.unmodifiableList(Arrays.asList(home,cat,extra));
            check(!BulkEnablePolicy.eligible(MarketHomeNav.key(extra)));
            for (int mask=0;mask<16;mask++) {
                Map<String,Boolean> p = new HashMap<>();
                p.put(MarketHomeNav.ENABLED,(mask&1)>0);
                p.put(MarketHomeNav.AUTO,(mask&2)>0);
                p.put(MarketHomeNav.key(cat),(mask&4)>0);
                p.put(MarketHomeNav.key(extra),(mask&8)>0);
                p.put(MarketHomeNav.key(home),true);
                List<String> ids = Collections.unmodifiableList(Arrays.asList(extra,cat,home,"Next",null,"","minor"));
                List<String> out = MarketHomeNav.filter(ids,ids,p);
                check(out.contains(home) && out.contains(null) && out.contains("") && out.contains("minor"));
                check(out.contains("Next")==((mask&3)!=3));
                check(out.contains(cat)==((mask&5)!=5));
                check(out.contains(extra)==((mask&9)!=9));
                check(ids.size()==7 && ((mask&1)==1 || out==ids));
                check(MarketHomeNav.filter(original,ids,p)==original);
                check(MarketHomeNav.filter(ids.subList(0,2),ids.subList(0,2),p).size()==2);
            }
            Map<String,Boolean> prefs = new HashMap<>();
            prefs.put(MarketHomeNav.ENABLED,true);
            prefs.put(MarketHomeNav.AUTO,true);
            check(MarketHomeNav.filter(original,original,prefs).equals(Arrays.asList(home,cat)));
            prefs.put(MarketHomeNav.key(extra),false);
            check(MarketHomeNav.filter(original,original,prefs)==original);
            prefs.put(MarketHomeNav.key(cat),true);
            prefs.put(MarketHomeNav.key(extra),true);
            check(MarketHomeNav.filter(original,original,prefs).equals(Collections.singletonList(home)));
        }
        check(MarketHomeNav.autoCandidate(MarketHomeNav.key("NewOffer")));
        check(!MarketHomeNav.autoCandidate(MarketHomeNav.key("Classification")));
        check(!MarketHomeNav.autoCandidate(MarketHomeNav.key(home)));
        check(!MarketHomeNav.autoCandidate(MarketHomeNav.AUTO));
        check(!MarketHomeNav.autoCandidate(PromotionRules.MARKET_RECOMMEND));
        check(!MarketHomeNav.selectable(null) && !MarketHomeNav.selectable("a/b\n"));
        check("PadArea".equals(MarketHomeNav.title("PadArea",null)));
        check("平板必备".equals(MarketHomeNav.title("PadArea",Collections.singletonMap("cn","平板必备"))));
        System.out.println("PASS: "+n+" dynamic market home navigation checks");
    }
}
