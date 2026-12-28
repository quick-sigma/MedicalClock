# Pruebas y automatización — MedicalClock

MedicalClock tiene tres capas de pruebas. Todas las pruebas que tocan datos **usan la variante debug** (`applicationId com.quicksigma.medicalclock.debug`), que se instala **en paralelo** a la app personal (`com.quicksigma.medicalclock`). Ninguna prueba borra ni modifica los datos de la app release.

## 1. Pruebas unitarias JVM (`./gradlew test`)

Rápidas, sin dispositivo. **34 pruebas** en `app/src/test/java/com/quicksigma/medicalclock/`:

| Archivo | Pruebas | Qué cubre |
|---|---|---|
| `AdherenceTest` | 9 | Ocurrencias desde la creación de la alarma, próxima toma cada N horas, estados tomada/saltada/omitida, racha, pospuesta, fin de alarma, claves de día, motivos “No me lo tomé” / “No lo voy a tomar” y reparto `skipReasonCounts` por motivo y ventana (total / 30 / 7 días, justificados vs no justificados). |
| `AdherenceV2Test` | 6 | Margen de gracia (`due` vs `missed`), racha con gracia, saltos justificados que no cortan racha, toma tardía, intervalo flotante desde la hora real de la toma, metadatos de tomas esperadas. |
| `ScheduleV2Test` | 10 | Horas fijas con días de semana y dosis por horario, cada N días y fecha de término, ventana diaria con ajuste sin duplicados, intervalo flotante con registro real, planes por días y por dosis, ciclo activo/pausa, fecha futura, descripción, estimación de dosis/día y códecs con caracteres especiales. |
| `InventoryUnitTest` | 6 | Caducidad efectiva (fábrica vs consumo tras apertura), formato y stock bajo, formas farmacéuticas/unidades, sitios de inyección, motivos de salto justificados (8 motivos; “No me lo tomé” y “No lo voy a tomar” no son justificados) y **cálculo de pastillero** (unidades enteras para N días, redondeo de fracciones como 0,5 comprimidos, pautas cada 12 h, días inválidos y stock negativo). |
| `BackupParseTest` | 3 | Compatibilidad con respaldos formato 1 (campos nuevos por defecto), lectura de formato 2 (pautas, inventario, metadatos de tomas) y rechazo de archivos ajenos. |

## 2. Pruebas instrumentadas en dispositivo (`./gradlew connectedDebugAndroidTest`)

**7 pruebas** en `app/src/androidTest/java/com/quicksigma/medicalclock/` (AndroidX Test + UI Automator). Se ejecutan sobre el APK debug y su base SQLite real.

### `DbInstrumentedTest` (6 pruebas de base de datos y lógica con SQLite real)
- `alarmV4FieldsRoundTripAndCascadeDelete`: columnas v4 de alarmas/tratamientos, actualización y borrado en cascada.
- `stockDeductRestoreThresholdAndRefillReset`: descuento de stock al confirmar, no descuenta al saltar, restauración al deshacer/cambiar estado, tope en cero, rearme del aviso al reponer.
- `logAuditPreservesOriginalTimeAndMetadata`: hora original conservada al corregir, edición de nota sin pisar la auditoría, metadatos de salto.
- `backupJsonZipAndAutoBackupRoundTrip`: exportar JSON/ZIP con foto, restaurar reemplazando todo, y copia automática local restaurable.
- `mergeAllCreatesNewIdsAndKeepsRelations`: importación aditiva con remapeo de IDs de diagnósticos, tratamientos, alarmas, tomas e inventario.
- `inventoryLogicSuggestsRotationAndBuildsRefillOrder`: rotación sugerida de sitios de inyección, pedido de receta calculado por días y alerta de stock bajo.

### `UiAutomatorE2ETest` (1 prueba de interfaz con UI Automator, framework oficial de automatización de Android)
- `onboardingFreshAndCreateStandaloneAlarm`: arranque limpio → bienvenida (5 pasos, SALTAR/EMPEZAR) → Inicio → aviso único de alarma individual → editor de alarma → guardar → aparece en la pestaña Alarmas y en la base de datos. Comprueba también que el paquete es `.debug`.

## 3. Automatización E2E estilo Appium (`scripts/e2e_android.py`)

Script de host (Python + ADB + UI Automator) que conduce la app debug como lo haría una persona y verifica la base SQLite con `run-as` (solo posible en debug). **Nunca usa root ni toca el paquete release**; aborta si el paquete no termina en `.debug`.

```bash
# Con la app debug instalada y el teléfono desbloqueado:
adb install -r app/build/outputs/apk/debug/app-debug.apk
python3 scripts/e2e_android.py --shots /tmp/e2e_shots
```

Recorre y comprueba:
1. Bienvenida de 5 pasos y llegada a Inicio.
2. Crear diagnóstico y medicamento (forma farmacéutica) desde la interfaz.
3. Crear alarma avanzada de **horas fijas con 2 horarios** y verificar `schedule_type=times` en SQLite.
4. Guardar **inventario y receta** (30 comprimidos, umbral 10, receta RX-123) y verlo en SQLite.
5. Inicio: “próxima toma”, **Marcar tomada (tarde)** → registro, **descuento de stock 30→29** y **DESHACER** (restaura registro y stock).
6. Hoja de registro: **Saltada** con motivo justificado “Indicación médica” (no descuenta stock) y **Quitar registro**.
7. Ajustes → **Chequeo de confiabilidad** → programar y cancelar la alarma de prueba.
8. Resumen para el médico: rango “7 días” y **PDF nativo** verificando cabecera `%PDF` en `cache/reports`.
9. Datos: botones de respaldo ZIP/CSV/importar/pedido de receta, **copia automática local** en `files/backups` y botón de restauración.

El script termina con código 0 solo si **todos** los pasos pasan; si algo falla imprime el paso y guarda una captura.

## Mapa feature → pruebas (P1 v1.1 + v1.2)

| Feature | Unitarias | Instrumentadas / E2E |
|---|---|---|
| Motor de pautas v2 (horas fijas, días, ventanas, flotantes, planes, ciclos) | `ScheduleV2Test`, `AdherenceV2Test` | `alarmV4FieldsRoundTrip…`, E2E paso 3 |
| Tomas agrupadas y repetición de avisos | `AdherenceV2Test` | E2E pasos 5–6 (lógica de grupo en `DoseActions`) |
| Registro honesto (tarde/antes, corregir hora, saltar con motivo, deshacer, umbrales, quién) | `AdherenceV2Test` | `logAuditPreserves…`, `stockDeduct…`, E2E pasos 5–6 |
| “No me lo tomé” / “No lo voy a tomar” desde la pantalla de alarma y la notificación | `AdherenceTest`, `InventoryUnitTest` | Verificación manual en dispositivo (diálogo de la alarma → `skipped` con motivo en `dose_log`; acción de notificación → `did_not_take`) |
| Inventario, receta y pedido | `InventoryUnitTest` | `stockDeduct…`, `inventoryLogic…`, `backupJsonZip…`, E2E pasos 4 y 9 |
| Formas farmacéuticas y rotador de inyecciones | `InventoryUnitTest` | `alarmV4Fields…`, `inventoryLogic…` |
| Informe PDF nativo, ZIP con fotos, restauración selectiva y respaldo automático | `BackupParseTest` | `backupJsonZipAndAutoBackup…`, `mergeAll…`, E2E pasos 8–9 |
| Widget, mosaico rápido y notificación persistente | — | Lógica compartida `WidgetAndOngoing` (usada por widget, mosaico y notificación); verificación manual en el launcher (requiere añadir el widget) |
| Modo viaje y chequeo de confiabilidad | — | Chequeo de confiabilidad: E2E paso 7 (probar y cancelar alarma de prueba). Modo viaje: interruptor en Ajustes; el comportamiento de zona horaria se revisa en `BootReceiver` (no se reprograma en modo «Original») |
| Bienestar (ocultar rachas/sellos) | — | Interruptor en Ajustes (`Prefs.hideGamification`) y render condicional en Inicio/Estadísticas; visible en E2E paso 7 |

## Notas de seguridad de datos
- `connectedDebugAndroidTest` instala/desinstala solo el paquete `.debug` y su APK de pruebas.
- `scripts/e2e_android.py` ejecuta `pm clear com.quicksigma.medicalclock.debug`; el paquete release no se toca.
- Para probar a mano: la app debug se llama **MedicalClock Debug** y puede convivir con la app personal en el mismo teléfono.