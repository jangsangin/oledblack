#!/system/bin/sh
case "$(sh "${0%/*}/oledblack.sh" toggle)" in
    on*) echo "켰습니다" ;;
    *) echo "껐습니다" ;;
esac
