package com.leseraphim.oledblack;

/** 어떤 색을 완전 검정으로 바꿀지 정하는 규칙. 안드로이드 API에 의존하지 않는다. */
final class BlackRule {
    /** R, G, B가 모두 이 값 이하일 때만 바꾼다. (클로드 뒤 배경 0x0B는 포함, 글 부분 0x19는 제외) */
    static final int MAX_LEVEL = 0x12;
    /** R, G, B 차이가 이 값보다 크면 색이 있는 것으로 보고 건드리지 않는다. */
    static final int MAX_SPREAD = 6;

    private BlackRule() {}

    static boolean matches(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        if (max == 0 || max > MAX_LEVEL || (argb >>> 24) == 0) return false;
        return max - Math.min(r, Math.min(g, b)) <= MAX_SPREAD;
    }

    /** 투명도는 유지하고 RGB만 0으로 만든다. */
    static int blacken(int argb) {
        return argb & 0xFF000000;
    }

    /** 틴트(SRC_IN) 결과의 투명도: 두 투명도의 곱. */
    static int blackWithAlpha(int alphaA, int alphaB) {
        return ((alphaA * alphaB + 127) / 255) << 24;
    }
}
