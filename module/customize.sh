ui_print "****************************************"
ui_print "  V4A + Lunaris Dolby (Sweet)           "
ui_print "****************************************"
# Este módulo NO trae Dolby: usa libswdap_cos.so de la ROM
DAP=""
for f in /vendor/lib64/soundfx/libswdap_cos.so /vendor/lib/soundfx/libswdap_cos.so; do
  [ -f "$f" ] && DAP="$f"
done
[ -n "$DAP" ] || abort "! Tu ROM no tiene libswdap_cos.so (Dolby nativo). Módulo incompatible."
ui_print "- Dolby detectado: $DAP"

ui_print "- Configurando carpetas y permisos..."
mkdir -p "$MODPATH/empty_aec"
set_perm_recursive "$MODPATH" 0 0 0755 0644
# Contextos de vendor: sin esto el HAL de audio puede no leer audio_effects.xml
V="$MODPATH/system/vendor"
set_perm_recursive "$V" 0 0 0755 0644 u:object_r:vendor_file:s0
set_perm_recursive "$V/etc" 0 0 0755 0644 u:object_r:vendor_configs_file:s0
set_perm "$MODPATH/post-fs-data.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
ui_print "- AudioEffectCenter nativo se ocultará al reiniciar."
ui_print "- Al desinstalar o desactivar el módulo vuelve solo."
