#!/usr/bin/env bash
rm -f /tmp/build_done.marker
cd /tmp/zhxy
bash /opt/zhxy_build_fast.sh > /tmp/zhxy_build_latest.log 2>&1
echo $? > /tmp/build_done.marker
