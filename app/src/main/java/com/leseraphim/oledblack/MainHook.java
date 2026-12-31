package com.leseraphim.oledblack;

import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.SweepGradient;

import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.HashSet;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 화면에 단색 도형을 그리는 순간 색을 확인해, 검정에 가까우면 #000000으로 바꿔 그린다.
 *
 * 화면용 캔버스(BaseRecordingCanvas)만 후킹하므로 비트맵에 그려지는 아이콘은 대상이 아니고,
 * 글자(drawText)와 이미지(drawBitmap)는 후킹하지 않는다.
 */
public class MainHook implements IXposedHookLoadPackage {
    private static final String TAG = "OledBlack: ";

    /** 프로세스마다 처음 불러온 앱(프로세스의 주인)을 기준으로 한 번만 판단한다. */
    private static boolean decided;

    /** 앱의 Paint를 직접 고치지 않고, 복사본의 색만 바꿔 넘긴다. */
    private static final ThreadLocal<Paint> SCRATCH = ThreadLocal.withInitial(Paint::new);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (decided) return;
        decided = true;
        if (Config.isExcluded(lpparam.packageName) || Config.isExcluded(lpparam.processName)
                || Config.PACKAGE.equals(lpparam.packageName)
                || !isSelected(lpparam.packageName)) return;

        try {
            Class<?> canvas = XposedHelpers.findClass("android.graphics.BaseRecordingCanvas", null);
            int count = 0;
            for (String name : new String[]{
                    "drawRect", "drawRoundRect", "drawDoubleRoundRect", "drawPath", "drawPaint",
                    "drawCircle", "drawOval", "drawArc"}) {
                count += XposedBridge.hookAllMethods(canvas, name, PAINT_HOOK).size();
            }
            count += XposedBridge.hookAllMethods(canvas, "drawColor", COLOR_HOOK).size();
            for (Class<?> gradient : new Class<?>[]{
                    LinearGradient.class, RadialGradient.class, SweepGradient.class}) {
                count += XposedBridge.hookAllConstructors(gradient, GRADIENT_HOOK).size();
            }
            deoptimizeCallers();
            XposedBridge.log(TAG + lpparam.packageName + " 적용, 후킹 " + count + "개");
        } catch (Throwable t) {
            XposedBridge.log(TAG + lpparam.packageName + " 적용 실패");
            XposedBridge.log(t);
        }
    }

    /** 설정을 읽지 못하면 기본값(모든 앱 적용)을 쓴다. */
    private static boolean isSelected(String packageName) {
        try {
            XSharedPreferences prefs = new XSharedPreferences(Config.PACKAGE, Config.PREFS);
            return prefs.getBoolean(Config.KEY_ENABLED, true) && Config.isOn(
                    prefs.getBoolean(Config.KEY_DEFAULT_ON, true),
                    prefs.getStringSet(Config.KEY_EXCEPTIONS, new HashSet<>()),
                    packageName);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "설정을 읽지 못해 기본값으로 적용: " + t);
            return true;
        }
    }

    private static final XC_MethodHook PAINT_HOOK = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            int last = param.args.length - 1;
            if (last < 0 || !(param.args[last] instanceof Paint)) return;
            Paint black = toBlack((Paint) param.args[last]);
            if (black != null) param.args[last] = black;
        }
    };

    private static final XC_MethodHook COLOR_HOOK = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            Object[] a = param.args;
            if (a.length == 0 || (a.length > 1 && !isPlainMode(a[1]))) return;
            if (a[0] instanceof Integer) {
                int color = (Integer) a[0];
                if (BlackRule.matches(color)) a[0] = BlackRule.blacken(color);
            } else if (a[0] instanceof Long) {
                int color = Color.toArgb((Long) a[0]);
                if (BlackRule.matches(color)) a[0] = Color.pack(BlackRule.blacken(color));
            }
        }
    };

    /** 배경색에서 투명으로 사라지는 효과도 완전 검정 배경과 이어지도록 색 지점을 맞춘다. */
    private static final XC_MethodHook GRADIENT_HOOK = new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            for (int i = 0; i < param.args.length; i++) {
                Object arg = param.args[i];
                if (arg instanceof int[]) {
                    int[] colors = ((int[]) arg).clone();
                    for (int j = 0; j < colors.length; j++) {
                        if (BlackRule.matches(colors[j])) colors[j] = BlackRule.blacken(colors[j]);
                    }
                    param.args[i] = colors;
                } else if (arg instanceof Integer) {
                    int color = (Integer) arg;
                    if (BlackRule.matches(color)) param.args[i] = BlackRule.blacken(color);
                }
            }
        }
    };

    /** 바꿔야 하면 검정 Paint를, 아니면 null을 돌려준다. */
    private static Paint toBlack(Paint paint) {
        if (paint == null) return null;

        ColorFilter filter = paint.getColorFilter();
        int result;
        if (filter == null) {
            int color = paint.getColor();
            if (!BlackRule.matches(color)) return null;
            result = BlackRule.blacken(color);
        } else {
            // 배경 틴트(backgroundTint 등): 실제 보이는 색은 Paint 색이 아니라 필터 색이다.
            int tint = tintColor(filter);
            if (!BlackRule.matches(tint)) return null;
            result = BlackRule.blackWithAlpha(tint >>> 24, paint.getAlpha());
        }
        // 이미지·그라데이션 채우기와, 아래 색과 섞여 계산되는 합성은 건드리지 않는다.
        if (paint.getShader() != null || !isPlainMode(paint.getBlendMode())) return null;

        Paint copy = SCRATCH.get();
        copy.set(paint);
        copy.setColorFilter(null);
        copy.setColor(result);
        return copy;
    }

    /** SRC_IN 틴트의 색. 그 밖의 필터는 0(투명)을 돌려줘 대상에서 빠지게 한다. */
    private static int tintColor(ColorFilter filter) {
        try {
            if (filter instanceof BlendModeColorFilter) {
                BlendModeColorFilter f = (BlendModeColorFilter) filter;
                return f.getMode() == BlendMode.SRC_IN ? f.getColor() : 0;
            }
            if (filter instanceof PorterDuffColorFilter) {
                return XposedHelpers.getObjectField(filter, "mMode") == PorterDuff.Mode.SRC_IN
                        ? XposedHelpers.getIntField(filter, "mColor") : 0;
            }
        } catch (Throwable ignored) {
            // 내부 필드가 다른 롬이면 틴트는 건너뛴다.
        }
        return 0;
    }

    /** 칠하는 색이 그대로 결과에 나오는 합성 방식인지 확인한다. */
    private static boolean isPlainMode(Object mode) {
        if (mode == null) return true;
        if (mode instanceof BlendMode) {
            switch ((BlendMode) mode) {
                case SRC: case SRC_OVER: case SRC_ATOP: case SRC_IN: case SRC_OUT:
                case DST_OVER: case DST_ATOP:
                    return true;
                default:
                    return false;
            }
        }
        return mode == PorterDuff.Mode.SRC_OVER || mode == PorterDuff.Mode.SRC;
    }

    /** 미리 컴파일된 호출부에 그리기 함수가 합쳐져 후킹을 비켜가는 경우를 막는다. (LSPosed 전용 기능) */
    private static void deoptimizeCallers() {
        try {
            Method deopt = XposedBridge.class.getDeclaredMethod("deoptimizeMethod", Member.class);
            deopt.setAccessible(true);
            for (String name : new String[]{
                    "android.graphics.drawable.ColorDrawable",
                    "android.graphics.drawable.GradientDrawable"}) {
                for (Method m : XposedHelpers.findClass(name, null).getDeclaredMethods()) {
                    if (m.getName().equals("draw")) deopt.invoke(null, m);
                }
            }
        } catch (Throwable ignored) {
            // 지원하지 않는 프레임워크에서는 건너뛴다.
        }
    }
}
