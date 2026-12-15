---
name: Adoro UI Test
description: Recorre y verifica la interfaz de la app en el emulador con adb/uiautomator (taps, búsquedas, capturas). Úsalo para probar flujos de UI sin hardware real.
---

# Adoro · Pruebas de UI en el emulador

```powershell
$adb = "E:\Android\Sdk\platform-tools\adb.exe"
$dev = "emulator-5554"
& $adb -s $dev shell uiautomator dump /sdcard/ui.xml | Out-Null
$xml = & $adb -s $dev shell cat /sdcard/ui.xml
& $adb -s $dev shell screencap -p /sdcard/a.png
& $adb -s $dev pull /sdcard/a.png "C:\Users\Jona\AppData\Local\Temp\opencode\<nombre>.png"
```

## Tap por texto

```powershell
function TapPat($pat, $occ = 0) {
  $xml = & $adb -s $dev shell cat /sdcard/ui.xml
  $idx = -1; for ($i=0; $i -le $occ; $i++) { $idx = $xml.IndexOf($pat, $idx + 1); if ($idx -lt 0) { break } }
  if ($idx -lt 0) { Write-Output "NO ENCONTRADO: $pat"; return $false }
  $m = [regex]::Match($xml.Substring($idx), 'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
  $x = [int](([int]$m.Groups[1].Value + [int]$m.Groups[3].Value)/2)
  $y = [int](([int]$m.Groups[2].Value + [int]$m.Groups[4].Value)/2)
  & $adb -s $dev shell input tap $x $y
  Start-Sleep -Seconds 3
  & $adb -s $dev shell uiautomator dump /sdcard/ui.xml | Out-Null
}
```

## Trampas conocidas

- **Acentos**: el dump llega en UTF-8 pero la consola puede mostrarlo mal. Busca por texto
  sin tilde (`Elegir canci`, `probar conexi`) y comprueba con captura.
- **`-Substring` con índice -1** rompe: comprueba siempre `$idx -ge 0` antes.
- **Retroceder en la raíz** cierra la actividad: relanza con
  `& $adb -s $dev shell am start -n com.frc.multimedia/.MainActivity`.
- **Permisos**: al arrancar en limpio salta «Allow»; hay que aceptarlo.
- **Arranque lento tras `pm clear`**: Android puede matar la app por ANR de arranque. Antes
  de la prueba manual: `& $adb -s $dev shell cmd package compile -m speed -f com.frc.multimedia`.
- **Servicios de prueba** (p. ej. la auto-prueba de protocolo) pueden tardar decenas de
  segundos: espera antes de hacer el volcado de UI.
- Para simular un proyector: `& $adb -s $dev shell settings put global overlay_display_devices 1920x1080/308`
  (y `settings delete global overlay_display_devices` para quitarlo).

Capturas y logs: `C:\Users\Jona\AppData\Local\Temp\opencode\`.
