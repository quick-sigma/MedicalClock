# Benchmark de MedicalClock

Mediciones reales tomadas el **23 de diciembre de 2026** sobre el APK **release firmado** de MedicalClock 1.0.0 (`com.quicksigma.medicalclock`, versionCode 1, R8 `isMinifyEnabled` + `isShrinkResources`), instalado limpio en un teléfono de gama baja. No son estimaciones ni números de emulador.

> **Nota:** las mediciones de esta página corresponden al APK release **1.0.0**. La versión **1.1.0** amplía la app (pautas v2, inventario, PDF, widgets); el mismo script `scripts/benchmark.sh` permite remedir tamaño, arranque, memoria y render en el mismo teléfono para comparar.

## Dispositivo de prueba

| Dato | Valor |
|---|---|
| Modelo | Xiaomi Redmi A1+ (`220733SL`, *ice*) |
| SoC / CPU | MediaTek MT6761, 4 núcleos |
| RAM | 1,8 GB (1.875.668 kB totales) |
| Pantalla | 720 × 1600, 320 dpi, 60 Hz |
| Sistema | Android 12 (API 31), MIUI 13 |
| Sensores | Acelerómetro, rotación vectorial, luz/proximidad. **Sin giroscopio físico** |
| Almacenamiento | eMMC (el mismo equipo donde se probaron las alarmas reales) |

## Resultados

| Métrica | Resultado |
|---|---|
| Tamaño del APK release | **2.875.484 bytes (2,74 MiB)** — 439 archivos, `classes.dex` 928.868 bytes, 377 recursos |
| Arranque en frío (`am start -W`, `TotalTime`) | **870 ms · 860 ms · 861 ms** (3 corridas tras `force-stop`; mediana 861 ms) |
| Reanudar desde segundo plano (`WaitTime`) | **5–6 ms** |
| Memoria tras abrir (`dumpsys meminfo`) | **PSS total 53.104 kB (≈ 51,9 MiB)**; Java Heap 6.688 kB; Native Heap 11.176 kB; RSS 125.198 kB |
| Render tras interacción (reset `gfxinfo` + scroll en Tratamientos y Estadísticas) | **320 frames, 3 janky (0,94 %)**; percentiles: 50 % = 12 ms, 90 % = 13 ms, 95 % = 14 ms, 99 % = 16 ms (objetivo 60 Hz = 16,6 ms) |
| Datos locales (base SQLite con dataset de demo) | **48 KB** (`medicalclock.db` = 49.152 bytes: 1 diagnóstico, 3 tratamientos, 2 alarmas, 18 registros de toma); `SharedPreferences` < 1 KB |
| Consumo de la esfera armilar | Canvas 2D con proyección propia, sin OpenGL ni asignaciones por frame; activa solo mientras `RingingActivity` está visible |

El dataset de prueba (importado con **Datos → Importar respaldo (JSON)** en el APK release) tenía adherencia de 85 % (11/13), 71 % en 7 días, racha de 3 días y 2/7 sellos; los cálculos se hacen al vuelo en el teléfono.

## Metodología reproducible

El script [`scripts/benchmark.sh`](../scripts/benchmark.sh) ejecuta las mismas mediciones por ADB (sin root) en cualquier dispositivo con la app instalada:

```bash
# APK release instalado en el teléfono
APK=app/build/outputs/apk/release/app-release.apk bash scripts/benchmark.sh
```

Pasos exactos usados para esta tabla:

1. **APK**: `ls -l` sobre el APK release firmado; comprobación con `apksigner verify` (RSA 2048, SHA-256 `d4faa18ad6f44b8a160417c63c09bf08637f1f31e083898dedca076929e81be7`) y `aapt2 dump badging`.
2. **Arranque en frío**:
   ```bash
   adb shell am force-stop com.quicksigma.medicalclock
   sleep 1.2
   adb shell am start -W -n com.quicksigma.medicalclock/.ui.MainActivity
   ```
   Se repitió 3 veces y se reporta `TotalTime` (hasta el primer frame dibujado). En el Redmi A1+ con MIUI 13 el arranque incluye la animación de icono del sistema.
3. **Reanudación**: `am start -W` con la activity ya creada (sin `force-stop`), reportando `WaitTime`.
4. **Memoria**: `adb shell dumpsys meminfo com.quicksigma.medicalclock` tras abrir la app y quedar estable; se toma la fila `TOTAL` de PSS.
5. **Render**: `adb shell dumpsys gfxinfo com.quicksigma.medicalclock reset`; luego 4 gestos de scroll en Tratamientos, cambio a la pestaña Estadísticas, 4 scrolls y vuelta; se lee el resumen de `gfxinfo`. (La primera lectura tras el arranque en frío suele mostrar pocos frames y percentiles inflados por la animación de inicio; por eso se mide tras interacción real.)
6. **Datos locales**: tamaño de `databases/medicalclock.db` (48 KB) en la build de depuración equivalente con el mismo dataset; `SharedPreferences` contiene 3–4 booleanos/strings. En release no se usa `run-as` (la app no es depurable); el script lo omite en ese caso.

## Notas e interpretación

- **Arranque ~0,86 s** en un MT6761 con 1,8 GB de RAM es un resultado sólido para una app con 4 pestañas, 3 tipografías variables embebidas y base SQLite: refleja la decisión de usar **Views/XML** (sin Compose ni Room/KSP), un solo `classes.dex` y carga de datos en un hilo dedicado.
- **Render sin jank apreciable** (0,94 % de frames fuera de 16 ms en scroll): el calendario y las barras se dibujan con `View` nativas (`BarView`, celdas de texto/ fondo), sin `RecyclerView` ni animaciones costosas.
- **PSS ~52 MiB**: ~18 MiB corresponden a superficies OpenGL/EGL del compositor del sistema (`EGL mtrack` + `GL mtrack`), no al heap propio de la app. El heap Java es de ~6,7 MiB.
- **Esfera armilar**: en este teléfono (sin giroscopio) se usa el acelerómetro + giro lento + arrastre táctil; el código de giroscopio (`TYPE_GYROSCOPE`) queda activo para equipos que sí lo tengan. El costo es de Canvas 2D puro con shaders y paths en caché.
- Los tiempos absolutos varían con la versión de Android, el launcher y el estado térmico del equipo; la metodología del script permite comparar antes/después en el mismo teléfono.