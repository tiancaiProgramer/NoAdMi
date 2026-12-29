package io.github.miclean.module;

import java.util.Locale;
import java.util.Collection;

/** Exact top-level identities only. Unrecognised pages and the home tab stay visible. */
enum MarketTab {
    GAME("游戏", "game", "native_market_game", "native_market_quick_game"),
    RANK("榜单", "rank", "native_market_rank"),
    SHORT("短剧", "shortplay", "native_market_shortplay", "native_market_short_play", "native_market_video"),
    AGENT("智能体", "agent", "native_market_agent"),
    WELFARE("福利", "welfare", "incentive_membership", "native_market_home_incentive", "coins"),
    DISCOVER("发现", "discover", "planet", "native_app_assemble"),
    CATEGORY("分类", "category", "native_market_category"),
    MINE("我的", "mine", "native_market_mine");

    final String title, key;
    private final String[] tags;

    MarketTab(String title, String... tags) {
        this.title = title;
        this.key = "market_hide_tab_" + tags[0];
        this.tags = tags;
    }

    static MarketTab match(String tag, Collection<?> titles) {
        String id = tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
        if (id.equals("index") || id.equals("native_market_home") || id.equals("home")) return null;
        for (MarketTab tab : values())
            for (String known : tab.tags) if (known.equals(id)) return tab;
        if (titles == null) return null;
        for (Object name : titles) {
            if ("排行".equals(name) || "排行榜".equals(name)) return RANK;
            if ("应用号".equals(name)) return DISCOVER;
            if ("AI".equals(name)) return AGENT;
            if ("会员".equals(name)) return WELFARE;
            for (MarketTab tab : values()) if (tab.title.equals(name)) return tab;
        }
        return null;
    }
}
