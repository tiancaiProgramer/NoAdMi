package io.github.miclean.module;
import java.util.*;

public final class MarketNavigationTest {
    static final class Item {
        final String tag;
        final Map<String,String> titles;
        Item(String tag, String title) { this.tag=tag; titles=Collections.singletonMap("cn",title); }
    }
    static final class Banner {}
    static int checks;
    static void check(boolean ok){if(!ok) throw new AssertionError("case "+checks);checks++;}
    public static void main(String[] args){
        Item home=new Item("native_market_home","榜单"),other=new Item("new_feature","游戏助手");
        List<Item> raw=Arrays.asList(home,new Item("game",""),new Item("rank",""),new Item("native_market_mine",""),other);
        for(int mask=0;mask<256;mask++){
            Set<MarketTab> hidden=EnumSet.noneOf(MarketTab.class);
            for(MarketTab t:MarketTab.values())if((mask&(1<<t.ordinal()))!=0)hidden.add(t);
            List<?> result=MarketNavigationHooks.retained(Collections.unmodifiableList(raw),Item.class,hidden);
            check(result.get(0)==home && result.get(result.size()-1)==other && raw.size()==5);
            check(result.contains(raw.get(1))!=hidden.contains(MarketTab.GAME));
            check(result.contains(raw.get(2))!=hidden.contains(MarketTab.RANK));
            check(result.contains(raw.get(3))!=hidden.contains(MarketTab.MINE));
            for(int i=0;i<5;i++)check(MarketNavigationHooks.remap(raw,result,i)==Math.max(0,result.indexOf(raw.get(i))));
        }
        for(MarketTab t:MarketTab.values()){
            check(!BulkEnablePolicy.eligible(t.key));
            check(MarketTab.match("unknown",Collections.singleton(t.title))==t);
        }
        check(BulkEnablePolicy.eligible(PromotionRules.MARKET_MINE_BANNER));
        check(PromotionRules.belongs(PromotionRules.MARKET_MINE_BANNER,Rules.MARKET));
        List<?> allHidden=raw.subList(1,4);
        check(MarketNavigationHooks.retained(allHidden,Item.class,EnumSet.allOf(MarketTab.class))==allHidden);
        String feed="native_market_myFavorite";
        check(MarketNavigationHooks.recommendationsOnly(Collections.singletonList(feed)));
        check(!MarketNavigationHooks.recommendationsOnly(null));
        check(!MarketNavigationHooks.recommendationsOnly(feed));
        check(!MarketNavigationHooks.recommendationsOnly(Collections.emptyList()));
        check(!MarketNavigationHooks.recommendationsOnly(Arrays.asList(feed,"tools")));
        check(!MarketNavigationHooks.recommendationsOnly(Arrays.asList("install_history",feed)));
        check(!MarketNavigationHooks.recommendationsOnly(Collections.singletonList("native_market_mine")));
        check(!MarketNavigationHooks.recommendationsOnly(Collections.singletonList("native_market_myFavorite2")));
        check(!MarketNavigationHooks.recommendationsOnly(Collections.singletonList("找你所爱")));
        Map<String,Object> data=new LinkedHashMap<>();
        data.put("manager",home);data.put("banner",new Banner());data.put("tools",other);
        Map<?,?> filtered=MarketNavigationHooks.withoutBanner(Collections.unmodifiableMap(data),Banner.class);
        check(data.size()==3 && new ArrayList<>(filtered.keySet()).equals(Arrays.asList("manager","tools")));
        check(MarketNavigationHooks.withoutBanner(filtered,Banner.class)==filtered);
        System.out.println("PASS: "+checks+" market tabs, selected index, ad switch isolation and banner checks");
    }
}
