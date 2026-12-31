package io.github.miclean.module;

import java.util.*;
import java.util.regex.Pattern;

/** The server can reorder, rename and replace items. Never use the display position as identity. */
final class MarketHomeNav {
    static final String ENABLED = "market_home_nav";
    static final String AUTO = "market_home_nav_auto";
    private static final String PREFIX = "market_home_nav_hide_";
    private static final String FEATURE = "native_market_feature";
    private static final Pattern ID = Pattern.compile("[a-zA-Z0-9_.:-]{1,96}");

    static boolean featureOnly(Object tags) {
        return tags instanceof List && ((List<?>)tags).size() == 1 && FEATURE.equals(((List<?>)tags).get(0));
    }
    static boolean home(Object tag) {
        return "native_market_home".equals(tag) || "index".equals(tag);
    }
    static boolean valid(String id) {
        return id != null && ID.matcher(id).matches();
    }
    static boolean selectable(String id) {
        return valid(id) && !FEATURE.equals(id) && !"minor".equalsIgnoreCase(id);
    }
    static String key(String id) { return PREFIX + id; }
    static boolean autoCandidate(String key) {
        return key.startsWith(PREFIX) && automatic(key.substring(PREFIX.length()),true);
    }
    static boolean automatic(String id, boolean auto) {
        return auto && selectable(id) && !"classification".equalsIgnoreCase(id)
                && !"category".equalsIgnoreCase(id) && !"native_market_category".equals(id);
    }
    static String title(String id, Object titles) {
        Object cn = titles instanceof Map ? ((Map<?,?>)titles).get("cn") : null;
        String value = cn instanceof String ? ((String)cn).trim() : "";
        if (value.isEmpty() || value.length() > 32 || value.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))
            return id;
        return value;
    }

    static <T> List<T> filter(List<T> input, List<String> ids, Map<String,?> settings) {
        if (!Boolean.TRUE.equals(settings.get(ENABLED)) || input.size() <= 1 ||
                input.size() != ids.size() || !ids.contains(FEATURE)) return input;
        boolean auto = Boolean.TRUE.equals(settings.get(AUTO));
        List<T> kept = new ArrayList<>(input.size());
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            Object override = settings.get(key(id));
            if (!selectable(id) || !(override instanceof Boolean ? (Boolean)override : automatic(id,auto)))
                kept.add(input.get(i));
        }
        return kept.size() == input.size() ? input : kept;
    }
    private MarketHomeNav() {}
}
