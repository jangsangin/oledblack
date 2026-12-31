#!/system/bin/sh
MODDIR=${0%/*}
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
# 부팅 직후 시스템이 화면 색 설정을 다시 넣을 수 있어 두 번 적용한다.
sleep 5
sh "$MODDIR/oledblack.sh" apply
sleep 30
sh "$MODDIR/oledblack.sh" apply
