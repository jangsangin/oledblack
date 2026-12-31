package com.leseraphim.oledblack;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** 설정 화면과 후킹 코드가 함께 쓰는 값. Xposed API에 의존하지 않는다. */
final class Config {
    static final String PACKAGE = "com.leseraphim.oledblack";
    static final String PREFS = "settings";
    /** 전체 켜기/끄기 */
    static final String KEY_ENABLED = "enabled";
    /** 따로 고르지 않은 앱(새로 설치한 앱 포함)의 기본값. 모두 선택 = true, 모두 해제 = false */
    static final String KEY_DEFAULT_ON = "default_on";
    /** 기본값과 반대로 고른 앱 */
    static final String KEY_EXCEPTIONS = "exceptions";

    /** 문제가 생기면 영향이 큰 프로세스는 선택 여부와 관계없이 건너뛴다. */
    private static final Set<String> EXCLUDED = new HashSet<>(Arrays.asList(
            "android", "system", "system_server",
            "com.android.systemui",
            "com.android.launcher", "com.oppo.launcher", "net.oneplus.launcher"));

    private Config() {}

    static boolean isExcluded(String name) {
        if (name == null) return false;
        int colon = name.indexOf(':');
        return EXCLUDED.contains(colon < 0 ? name : name.substring(0, colon));
    }

    static boolean isOn(boolean defaultOn, Set<String> exceptions, String packageName) {
        return defaultOn != exceptions.contains(packageName);
    }

    /** 앱 하나의 선택을 바꾼다. */
    static void set(boolean defaultOn, Set<String> exceptions, String packageName, boolean on) {
        if (on == defaultOn) exceptions.remove(packageName);
        else exceptions.add(packageName);
    }
}
