# Arquitectura de MedicalClock (v1.1)

## Resumen

App Android **nativa, local-first y sin servidores propios** (`com.quicksigma.medicalclock`). La versión debug se instala en paralelo con `applicationIdSuffix ".debug"`.

- **UI**: Kotlin + Views/XML + ViewBinding + AppCompat (sin Compose, Room ni librerías 3D). Dependencias: `androidx.core`, `androidx.appcompat`, `androidx.activity`, `androidx.lifecycle`. Vistas dinámicas propias (`Kit`, `DoseDialogs`) para mantener la interfaz limpia y ligera.
- **Datos**: SQLite nativo (`SQLiteOpenHelper`, **versión 4**) + un único hilo de E/S (`DbIo`) + `SharedPreferences` para ajustes.
- **Alarmas**: `AlarmManager.setAlarmClock`, `BroadcastReceiver`s (alarma, acciones, arranque, prueba), notificaciones agrupadas con acciones y pantalla completa.
- **Red**: solo HTTPS puntual bajo pedido (Wikipedia ES, CIMA–AEMPS, openFDA) con `HttpURLConnection` y `org.json`.
- **Respaldo**: JSON v2, **ZIP con fotos**, importación con reemplazo o fusión (remapeo de IDs), copias automáticas locales rotativas.

## Capas y archivos

| Capa | Archivos | Responsabilidad |
|---|---|---|
| Arranque | `App.kt` | Tema, `Prefs`, `Db`, canales de notificación. |
| Modelo | `data/Models.kt` | `Alarm` (pautas v4), `DoseLog` (auditoría), `Inventory`, `MedForm`, `InjectionSites`, `SkipReasons`, planes y horarios. |
| Persistencia | `data/MedicalDb.kt` | Esquema v4, CRUD, transacciones de stock, `replaceAll`, `mergeAll`. |
| E/S | `data/DbIo.kt` | Hilo único `mc-db` + callback en hilo principal. |
| Motor de pautas | `data/Schedule.kt` | Ocurrencias, próxima toma, etiqueta de dosis por paso/horario, descripción, estimación de dosis/día. |
| Adherencia | `data/Adherence.kt` | `LogIndex`, estados (`taken/skipped/snoozed/missed/due/upcoming`), umbrales, saltos justificados, rachas, estadísticas, calendario. |
| Inventario | `data/InventoryLogic.kt`, `data/PhotoStore.kt` | Stock diario, agotamiento, alertas, pedido de receta, sitio sugerido; fotos locales. |
| Respaldo | `data/Backup.kt` | JSON v1/v2, ZIP con fotos, aplicar reemplazo/mezcla, copias automáticas. |
| Red | `net/Lookups.kt` | CIMA → openFDA → Wikipedia. |
| Alarmas | `alarm/AlarmScheduler.kt`, `DoseActions.kt`, `AlarmReceiver.kt`, `DoseActionReceiver.kt`, `Notifications.kt`, `InventoryAlerts.kt`, `BootReceiver.kt`, `TestAlarmReceiver.kt` | Programación, grupos, posponer, **saltar sin tomarla con motivo** (`skipped`: “No me lo tomé” / “No lo voy a tomar”), repeticiones, avisos de inventario, prueba de confiabilidad. |
| Widgets | `widget/WidgetAndOngoing.kt`, `MedicalClockWidgetProvider.kt`, `MedicalClockTileService.kt` | Próxima toma en widget, mosaico rápido y notificación persistente. |
| UI | `ui/MainActivity.kt`, `AlarmEditActivity.kt`, `InventoryActivity.kt`, `DoseDialogs.kt`, `Kit.kt`, `AnalyticsFragment.kt`, `DoctorSummaryActivity.kt`, `PdfReport.kt`, `SettingsActivity.kt`, `ReliabilityActivity.kt`, `RingingActivity.kt`, `ArmillarySphereView.kt`... | 4 pestañas, editores, hoja de registro, informe PDF, ajustes, alarma a pantalla completa. |

## Esquema SQLite v4

```mermaid
erDiagram
    DIAGNOSES ||--o{ TREATMENTS : contiene
    TREATMENTS ||--o{ ALARMS : "puede tener (individual: treatment_id NULL)"
    ALARMS ||--o{ DOSE_LOG : "registra"
    INVENTORY }o--|| TREATMENTS : "owner_type=treatment"
    INVENTORY }o--|| ALARMS : "owner_type=alarm"
```

- **`diagnoses`**: igual que v3.
- **`treatments`**: + `form` (forma farmacéutica por defecto).
- **`alarms`** (v4): columnas base (`dose_label`, `every_hours`, `start_minute`, `enabled`, `created_at`, `ended_at`) + `schedule_type` (`interval` | `times` | `every_days` | `plan`), `times_json` (códec escapado `minuto,etiqueta,dosis;…`), `weekdays` (máscara L..D, 127=todos), `cycle_on`/`cycle_off`/`cycle_start`, `window_start`/`window_end` (ventana diaria en minutos), `floating`, `every_days`, `plan_json` (`dosis,días,dosis;…`), `start_date`, `end_date`, `dose_units` (fracciones para stock) y `form`.
- **`dose_log`**: + `reason` (motos de salto), `by_whom`, `note`, `site` (sitio de inyección), `original_acted_at` (auditoría al corregir hora).
- **`inventory`** (nueva): PK (`owner_type`, `owner_id`) con `unit`, `quantity`, `refill_amount`, `low_threshold`, `expiry_at`, `opened_at`, `post_open_days`, `alert_mode` (`once`/`every`/`daily`), `last_alert_at`, `rx_number`, `refills_left`, médico, farmacia y `photo_path`.

Migraciones: v1→v2 reconstruye `alarms` para alarmas individuales; v2→v3 añade `treatments.med_summary`; **v3→v4** agrega columnas por `ALTER TABLE` y crea `inventory`.

## Motor de pautas (`Schedule`)

- **`interval`**: cada N horas desde el ancla (`createdAt`/`startDate` + `startMinute`). Opciones: ventana diaria (ajusta cada ocurrencia al inicio de la ventana y deduplica), `floating` (cadena desde la hora real de la última toma confirmada), días/ciclo/fin de curso.
- **`times`**: horas fijas del día; cada horario puede tener etiqueta y dosis propia (`doseLabelAt`). Respeta días de la semana, ciclo y fechas.
- **`every_days`**: cada N días a una hora (7 = semanal, 14 = cada 2 semanas).
- **`plan`**: pasos secuenciales con dosis por **días** (acumulados desde el inicio) o por **número de dosis**; al terminar la pauta no hay más ocurrencias.
- Reglas comunes: nunca antes de `createdAt`; terminan en `endedAt`, `endDate` o fin de plan; `allowed()` aplica máscara semanal y ciclo activo/pausa.
- `nextOccurrence(alarm, idx, now)` devuelve la próxima o `null` (pausada/finalizada); `occurrences(alarm, idx, from, to)` alimenta estadísticas, calendario, registro y agrupación.

## Adherencia y registro honesto

- `LogIndex` indexa registros por alarma y hora programada (acción, `actedAt`, `DoseLog`).
- `statusOf(...)`: `taken`, `skipped`, `snoozed`, `missed` (pasado el umbral `missedAfterMin`, por defecto 180 min), `due` (dentro del margen de gracia) y `upcoming`.
- **Tarde**: `isLate(log, lateAfterMin)` según umbral configurable (60 min por defecto).
- **Salto justificado**: indicación médica, efectos adversos, ayuno o enfermedad → no corta la racha; olvido/otro sí. Se muestra “Saltada (justificada)”.
- **Racha**: días hacia atrás con todas las dosis confirmadas tomadas o justificadas; las dosis dentro del margen de gracia no rompen la racha.
- **Corrección de hora**: `logDose` conserva `original_acted_at` con la primera hora registrada; editar la nota no la pisa.
- **Stock**: `logDose`/`deleteLog` ajustan `inventory.quantity` en la misma transacción (taken resta `dose_units`, skipped/undo devuelve; nunca baja de 0).

## Flujo de una alarma (grupos, repetición, acciones)

```mermaid
sequenceDiagram
    participant S as AlarmScheduler
    participant AM as AlarmManager
    participant AR as AlarmReceiver
    participant N as Notifications
    participant R as RingingActivity
    participant D as DoseActions
    participant DB as SQLite
    S->>AM: setAlarmClock(triggerAt, PendingIntent→AR)
    AM-->>AR: ACTION_ALARM
    AR->>DB: alarma + LogIndex
    AR->>AR: grupo = DoseActions.groupAt(alarma, logicalAt) (ocurrencias ±2,5 s)
    AR->>S: scheduleNext + scheduleRepeat(5/10 min según Prefs)
    AR->>N: showAlarm(grupo) — una notificación con checklist y “Tomar todas”
    N-->>R: full-screen intent (o al tocar)
    R->>D: take / snooze del grupo
    D->>DB: logDose(taken|snoozed) por cada miembro, stock, auditoría
    D->>S: cancelFollowups + scheduleNext (flotantes se recalculan)
    D->>N: cancelar notificación individual y de grupo
    D-->>R: ACTION_DOSE_DONE → cierra
```

- **Repetición**: si la dosis sigue sin confirmarse, suena de nuevo a los 5 y/o 10 min (`Prefs.repeatMode`). Al confirmar, posponer o saltar se cancelan las repeticiones pendientes.
- **Posponer**: guarda `snoozed` en el registro lógico y programa una alarma de posposición independiente para cada miembro; al volver a sonar se recalcula el grupo de lo aún no confirmado.
- **Pantalla de alarma** (`RingingActivity` + `ArmillarySphereView`): esfera Canvas 2D con proyección 3D (giroscopio, o acelerómetro + giro lento + arrastre), anillos de pulso opcionales. Teclas de volumen silencian/reactivan el sonido; atrás pospone; el bucle de tono dura `toneDurationSec` (0 = hasta confirmar). Botones **YA LA TOMÉ** (en grupo “Ya las tomé (N)”), **NO ME LO TOMÉ** (diálogo `DoseDialogs.showNotTaken`: motivo + nota opcional → `DoseActions.skip` guarda el grupo como `skipped` en `dose_log` y cuenta en estadísticas; cancela repeticiones/avisos y reprograma la próxima toma) y **POSPONER N MIN**. La notificación ofrece la acción “No tomé” (registra `did_not_take` directamente; etiqueta corta porque MIUI trunca con 3 acciones). El motivo nunca es justificado salvo indicación médica/efectos adversos/ayuno/enfermedad, así que baja la adherencia como corresponde.
- **Inventario**: `InventoryAlerts.checkAndNotify` corre al abrir la app y al registrar tomas; avisa stock bajo/sin stock y caducidad/consumo tras apertura según `alertMode` y `last_alert_at`.
- **Reprogramación**: `BootReceiver` tras reinicio, cambio de hora, actualización y cambio de zona (según Modo viaje). `MainActivity` reprograma al abrir en modo “hora local”.
- **Widget / mosaico / notificación persistente**: `WidgetAndOngoing.compute()` calcula la toma pendiente o la próxima; actualiza `RemoteViews`, la notificación opcional (`mc_ongoing_v1`) y el `TileService`.

## Respaldo y datos

- **Exportar ZIP**: `backup.json` (formato 2 con todos los campos v4) + `photos/*`. Exportar JSON de texto compartible sigue disponible.
- **Importar**: detecta ZIP (`PK`) o JSON; pide **Reemplazar todo** o **Agregar a lo actual**. La fusión (`Db.mergeAll`) desplaza todos los IDs por `maxId+1` y remapea diagnósticos→tratamientos→alarmas→tomas→inventario.
- **Copias automáticas**: `Backup.autoBackup()` guarda `files/backups/auto-AAAAMMDD-HHMMSS.json` (máx. 5, throttle 20 min) en almacenamiento privado; “Datos → Restaurar copia automática” las recupera.
- **Foto de caja**: `PhotoStore` comprime a JPEG (~1200 px) en `files/med_photos/`; nunca sale del teléfono salvo en el ZIP que el usuario exporta.

## Informe PDF y resumen médico

- `DoctorSummaryActivity` genera el texto autoreportado con rango **Todo / 7 / 30 / 90 días** y estadísticas por tratamiento (pautas descritas con `Schedule.describe`, tardías, justificadas, inventario).
- `PdfReport` usa `android.graphics.pdf.PdfDocument` (A4, saltos de página, encabezado/pie, títulos en negrita) y comparte el archivo vía `FileProvider` (`cache/reports/`).
- `Ui.shareText` y copiar siguen disponibles.

## Confiabilidad, accesibilidad y bienestar

- `ReliabilityActivity` revisa notificaciones, alarmas exactas, optimización de batería, autostart del fabricante y ofrece **probar alarma en 1 minuto** (`TestAlarmReceiver` + `Notifications.showTest`).
- Ajustes: repetición de avisos, duración del tono, umbrales tarde/omitida, zona horaria, notificación persistente, ocultar rachas/sellos, respaldo automático.
- Pestañas con `contentDescription` para TalkBack y automatización; colores/chips con contraste alto; textos de estado explícitos.

## Pruebas y rendimiento

- **31 pruebas unitarias JVM** + **7 instrumentadas** (SQLite real + UI Automator) + **E2E** con ADB/UI Automator sobre la build debug. Ver [`TESTING.md`](TESTING.md).
- Se mantienen las decisiones de rendimiento: Views/XML, sin librerías pesadas, una cola de E/S, Canvas nativo, APK pequeño y pocos recursos. Ver [`BENCHMARK.md`](BENCHMARK.md) (medido sobre 1.0.0 en Redmi A1+).