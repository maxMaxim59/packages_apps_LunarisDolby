#!/system/bin/sh
MODDIR=${0%/*}

mkdir -p "$MODDIR/empty_aec"
if [ -d "/product/app/AudioEffectCenter" ]; then
    mount --bind "$MODDIR/empty_aec" "/product/app/AudioEffectCenter"
fi

if [ ! -f "$MODDIR/.aec_cache_cleared" ]; then
    rm -rf /data/system/package_cache/*
    touch "$MODDIR/.aec_cache_cleared"
fi
