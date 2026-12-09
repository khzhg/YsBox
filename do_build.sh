#!/usr/bin/env bash
# 打包入口：先删除旧产物，再构建。
rm -f /tmp/build_done.marker

DEST="/storage/emulated/0/Download/Operit"
APK_NAME="arm64_v8a-release.apk"
echo "==> 删除旧产物"
rm -f "$DEST/$APK_NAME" "$DEST/MD5SUMS.txt" "$DEST/.pending_install"
rm -f "/tmp/zhxy/dist/v8/$APK_NAME" "/tmp/zhxy/dist/v8/MD5SUMS.txt"
rm -f "/tmp/zhxy/app/build/outputs/apk/arm64_v8a/release/mobile-arm64_v8a.apk"
rm -f "/tmp/zhxy/app/build/outputs/apk/arm64_v8a/release/mobile-arm64_v8a-unsigned.apk"

cd /tmp/zhxy
bash /opt/zhxy_build_fast.sh > /tmp/zhxy_build_latest.log 2>&1
echo $? > /tmp/build_done.marker
