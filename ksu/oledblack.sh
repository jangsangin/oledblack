#!/system/bin/sh
# 사용법: oledblack.sh on | off | toggle | apply | set <0~40> | status
# 단계 N: 밝기가 N/255 이하인 색을 0으로 내리고, 흰색은 그대로 둔다.
DIR=${OLEDBLACK_DIR:-/data/adb/oledblack_screen}
DEFAULT=12
MAX=40
mkdir -p "$DIR"

level() {
    l=$(cat "$DIR/level" 2>/dev/null)
    case "$l" in ''|*[!0-9]*) l=$DEFAULT ;; esac
    [ "$l" -gt "$MAX" ] && l=$MAX
    echo "$l"
}
enabled() { [ "$(cat "$DIR/enabled" 2>/dev/null)" != 0 ]; }
send() { service call SurfaceFlinger 1015 "$@" >/dev/null; }

apply() {
    l=$(level)
    if ! enabled || [ "$l" -eq 0 ]; then
        send i32 0
        return
    fi
    # 출력 = 입력 * s - o,  s = 255/(255-N),  o = N/(255-N)
    s=$(awk "BEGIN{printf \"%.6f\", 255/(255-$l)}")
    o=$(awk "BEGIN{printf \"%.6f\", -$l/(255-$l)}")
    send i32 1 f $s f 0 f 0 f 0 f 0 f $s f 0 f 0 f 0 f 0 f $s f 0 f $o f $o f $o f 1
}
status() { if enabled; then echo "on $(level)"; else echo "off $(level)"; fi; }

case "$1" in
    on) echo 1 > "$DIR/enabled"; apply ;;
    off) echo 0 > "$DIR/enabled"; apply ;;
    toggle) if enabled; then echo 0 > "$DIR/enabled"; else echo 1 > "$DIR/enabled"; fi; apply ;;
    set)
        case "$2" in ''|*[!0-9]*) echo "0~$MAX 사이 숫자를 넣어 주세요"; exit 1 ;; esac
        [ "$2" -gt "$MAX" ] && { echo "최대 $MAX"; exit 1; }
        echo "$2" > "$DIR/level"; apply ;;
    apply) apply ;;
    status) ;;
    *) echo "사용법: $0 on|off|toggle|apply|set <0~$MAX>|status"; exit 1 ;;
esac
status
