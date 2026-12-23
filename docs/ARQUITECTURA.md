# Arquitectura de MedicalClock

## Resumen

MedicalClock es una app Android **nativa, local-first y sin servidores propios**. Una sola app (`com.quicksigma.medicalclock`) con:

- **UI**: Kotlin + Views/XML + AppCompat + Fragment (una `MainActivity` con 4 pestañas y un `AnalyticsFragment`). Sin Jetpack Compose, sin Room/KSP, sin Google Play Services, sin librerías 3D. Dependencias: `androidx.core:core-ktx`, `androidx.appcompat:appcompat`, `androidx.activity:activity-ktx`, `androidx.lifecycle:lifecycle-runtime-ktx`.
- **Datos**: SQLite nativo (`SQLiteOpenHelper`, versión 3) + un único hilo de E/S (`DbIo`) + `SharedPreferences` para ajustes.
- **Alarmas**: `AlarmManager.setAlarmClock` + `BroadcastReceiver`s + notificaciones con acciones + pantalla completa sobre bloqueo.
- **Red**: solo HTTPS puntual bajo pedido (Wikipedia ES, CIMA–AEMPS, openFDA) con `HttpURLConnection` y `org.json`; sin SDKs de red.
- **Backup**: JSON (respaldo completo) y CSV (tomas) vía Storage Access Framework; importación con confirmación.

## Diagrama de componentes

```mermaid
flowchart LR
    subgraph UI["UI (Activities + Fragment)"]
        MA["MainActivity<br/>pestañas: Tratamientos · Alarmas · Estadísticas · Datos"]
        AF["AnalyticsFragment<br/>adherencia + calendario + sellos"]
        TD["TreatmentDetailActivity<br/>info + alarmas"]
        TE["TreatmentEditActivity"]
        DD["DiagnosisDetailActivity"]
        DE["DiagnosisEditActivity"]
        DX["DiagnosesActivity"]
        OB["OnboardingActivity<br/>5 pasos"]
        ST["SettingsActivity"]
        DS["DoctorSummaryActivity"]
        RA["RingingActivity<br/>esfera + sensores"]
        SV["ArmillarySphereView<br/>Canvas 3D"]
    end

    subgraph DOM["Dominio"]
        AD["Adherence<br/>ocurrencias, estados, stats, racha, calendario"]
        GM["Gamification<br/>sellos"]
        LK["Lookups<br/>CIMA → openFDA → Wikipedia"]
        BK["Backup<br/>JSON / CSV"]
    end

    subgraph DATA["Persistencia local"]
        DB[("SQLite medicalclock.db<br/>diagnoses · treatments · alarms · dose_log")]
        SP[("SharedPreferences<br/>sonido, posponer, pulso, onboarding, avisos")]
    end

    subgraph ALARM["Alarmas y notificaciones"]
        AS["AlarmScheduler"]
        AR["AlarmReceiver"]
        DR["DoseActionReceiver"]
        BR["BootReceiver"]
        NT["Notifications<br/>canales por sonido"]
    end

    subgraph ANDROID["Sistema"]
        AM["AlarmManager"]
        NM["NotificationManager<br/>(+ puente a smartwatch)"]
        SEN["Giroscopio / Acelerómetro"]
    end

    MA --> DB
    AF --> AD
    AF --> DB
    AF --> GM
    TD --> DB
    TE --> LK
    DE --> LK
    MA --> LK
    MA --> BK
    RA --> SV
    SEN --> RA
    RA --> DB
    AR --> AM
    AS --> AM
    AM --> AR
    AR --> NT
    NT --> NM
    DR --> DB
    DR --> AS
    BR --> AS
    MA --> AS
    TD --> AS
    DS --> AD
    DB --> AD
    SP --> NT
```

## Capas y archivos

| Capa | Archivos | Responsabilidad |
|---|---|---|
| Arranque | `App.kt` | Tema oscuro, `Prefs.init`, `Db.init`, creación de canales de notificación. |
| Datos | `data/Models.kt`, `data/MedicalDb.kt` | Modelos y acceso SQLite síncrono (siempre llamado desde `DbIo`). |
| E/S | `data/DbIo.kt` | Un solo hilo (`mc-db`) + `Handler` principal. Evita bloquear UI y carreras de escritura. |
| Dominio | `data/Adherence.kt` | Cálculo de ocurrencias esperadas, estados (`taken`/`skipped`/`missed`/`upcoming`), estadísticas por periodo, racha, mejor racha, celdas del mes. |
| Gamificación | `data/Gamification.kt` | 7 sellos calculados a partir de tomas y rachas. |
| Respaldo | `data/Backup.kt` | Serializa/restaura todo el contenido en JSON. |
| Red | `net/Lookups.kt` | Búsquedas explícitas; cadena de respaldo para medicamentos y filtro de efectos secundarios en Wikipedia. |
| Alarmas | `alarm/AlarmScheduler.kt`, `AlarmReceiver.kt`, `DoseActionReceiver.kt`, `BootReceiver.kt` | Programación exacta, reprogramación, acciones de notificación. |
| Notificaciones | `alarm/Notifications.kt`, `alarm/AlarmSounds.kt` | Un canal de sonido por tono, versión pública/privada, acciones. |
| Pantalla de alarma | `ui/RingingActivity.kt`, `ui/ArmillarySphereView.kt` | UI a pantalla completa, sensores, esfera 3D en Canvas, sonido en bucle diferido, acciones. |
| UI principal | `ui/MainActivity.kt`, `ui/AnalyticsFragment.kt`, `ui/TreatmentDetailActivity.kt`, etc. | Flujos de tratamiento, alarmas, estadísticas, datos. |

## Esquema SQLite (v3)

```mermaid
erDiagram
    DIAGNOSES ||--o{ TREATMENTS : contiene
    TREATMENTS ||--o{ ALARMS : "puede tener (alarma individual: treatment_id NULL)"
    ALARMS ||--o{ DOSE_LOG : "registra (lógica, sin FK)"
```

- **`diagnoses`**: `id`, `name` (opcional), `declared_on` (ISO opcional), `description`, `description_source`, `description_url`, `created_at`, `updated_at`.
- **`treatments`**: `id`, `diagnosis_id` (FK, `ON DELETE CASCADE`), `type` (`indicacion` | `medicamento` | `consejo`), `title`, `notes`, campos de referencia (`med_active`, `med_presentation`, `med_lab`, `med_summary`, `med_source`, `med_source_url`, `med_leaflet_url`), timestamps.
- **`alarms`**: `id`, `treatment_id` (FK nullable; `NULL` = alarma individual), `title` (nombre de la alarma individual), `dose_label`, `every_hours` (1–72), `start_minute` (0–1439, primera toma), `enabled`, `created_at`, `ended_at` (borrado lógico para conservar historial).
- **`dose_log`**: clave primaria compuesta (`alarm_id`, `scheduled_at`) → una fila por toma esperada; `treatment_id` (0 para individuales), `med_name`, `dose_label`, `action` (`taken` | `skipped` | `snoozed`), `acted_at`.

Migraciones: v1 → v2 reconstruye `alarms` para permitir `treatment_id NULL` + `title`; v2 → v3 añade `treatments.med_summary`.

### Reglas de cálculo de adherencia (`Adherence`)
- **Ancla**: `startOfDay(alarm.createdAt)` + `startMinute`. Ocurrencias: `ancla + k · every_hours`, nunca antes de `createdAt` y hasta `endedAt` si existe.
- **Estados**: `taken`, `skipped`; `snoozed` cuenta como `missed` si la hora ya pasó; sin registro y hora pasada = `missed`; futura = `upcoming`.
- **Porcentaje**: `tomadas / (tomadas + saltadas + sin registro)`; los próximos no cuentan.
- **Racha**: días consecutivos hacia atrás con todas las tomas esperadas cumplidas (se saltan días sin tomas; se corta en el primer día con algo incumplido).
- **Calendario**: `monthCells(año, mes, alarms, logs, now)` → verde (todas), ámbar (parcial), rosa (saltada/sin registro), azul (solo futuras), gris (sin dosis). Hoy con borde cian.

## Flujo de una alarma

```mermaid
sequenceDiagram
    participant S as AlarmScheduler
    participant AM as AlarmManager
    participant AR as AlarmReceiver
    participant N as Notifications
    participant R as RingingActivity
    participant DR as DoseActionReceiver
    participant DB as SQLite
    S->>AM: setAlarmClock(triggerAt, PendingIntent→AR)
    AM-->>AR: broadcast ACTION_ALARM (puede despertar pantalla)
    AR->>DB: lee alarma y tratamiento
    AR->>S: programa la siguiente ocurrencia (si no es pospuesta)
    AR->>N: showAlarm(...) — notificación prioridad alta + full-screen intent
    N-->>R: full-screen intent si pantalla bloqueada/apagada (o al tocar)
    Note over R: esfera 3D + sensores + sonido en bucle tras 5,5 s
    R->>DB: "Ya la tomé" → logDose(taken) | "Posponer" → logDose(snoozed) + scheduleSnooze(+N min)
    N-->>DR: acción desde notificación/reloj → logDose + cancelar + broadcast DOSE_DONE
    DR-->>R: ACTION_DOSE_DONE → cierra la pantalla
```

- **Exactitud**: en Android 12+ `setAlarmClock` requiere `SCHEDULE_EXACT_ALARM`; si falta (`canScheduleExactAlarms()` falso), `AlarmScheduler` usa `setAndAllowWhileIdle` (puede atrasarse) y la app muestra un banner/ajuste para concederlo.
- **Posponer**: se agenda una alarma independiente con `requestCode + 100000` y el `scheduled_at` original como origen; al confirmar la toma desde la pospuesta, se registra contra la ocurrencia original.
- **Reinicio/cambio de hora/actualización**: `BootReceiver` (BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED) reprograma todas las activas. Además, `MainActivity` reprograma al abrir (salvaguarda ante limpiezas de MIUI/restauraciones).
- **Borrado lógico**: quitar una alarma fija `ended_at` y `enabled=0`; las tomas pasadas siguen contando en estadísticas.
- **Notificaciones y smartwatch**: `NotificationCompat` con `CATEGORY_ALARM`, `VISIBILITY_PRIVATE` + `publicVersion` genérica con las mismas acciones, `setOngoing(true)`. Al no ser `localOnly`, Wear OS y relojes compatibles replican la notificación con sus acciones; las acciones son `PendingIntent` a `DoseActionReceiver`.
- **Sonidos**: un canal de notificación por sonido (`mc_alarm_amanecer_v1`, `mc_alarm_pulso_v1`, `mc_alarm_cristal_v1`), con `AudioAttributes.USAGE_ALARM` y vibración. En Android < 8 se usa `setSound(uri, STREAM_ALARM)` + `setVibrate`. La pantalla repite el tono en bucle a los 5,5 s con `MediaPlayer` (USAGE_ALARM) hasta confirmar/posponer; se detiene en `onStop`.
- **Limitación real**: algunos OEM (MIUI) bloquean `full-screen intent` sin el permiso “Mostrar ventanas emergentes en segundo plano”; la notificación con sonido y acciones sigue funcionando. Documentado en README.

## Esfera armilar 3D (`ArmillarySphereView`)
- Proyección 3D propia en Canvas 2D: 6 anillos (ecuador, 2 meridianos, eclíptica, trópico) con 56 puntos cada uno + anillo horizonte graduado (48 marcas) + eje + cuentas + estrella central y triángulo orbital.
- **Puntillismo**: cada anillo se dibuja como puntos con alfa y radio según profundidad `z`; cuentas cian/menta/ámbar.
- **Sensores**: si hay `TYPE_GYROSCOPE`, se integra velocidad angular (`addGyro`) con inercia; si no, `TYPE_ACCELEROMETER` fija inclinación objetivo (`setTilt`). Siempre hay giro lento propio (`idle * 0.38 rad/s`) y **arrastre táctil**. En el Redmi A1+ de pruebas no hay giroscopio físico: se usa acelerómetro + arrastre.
- **Rendimiento**: sin OpenGL, shader y estrellas en caché, arrays reutilizados, sin asignaciones por frame; `Choreographer` solo mientras la pantalla está visible y `Prefs.pulseAnim` ya no lo apaga (solo apaga los anillos pulsantes).

## Búsquedas de referencia (`Lookups`)
1. **CIMA (AEMPS)**: `GET /cima/rest/medicamentos?nombre=` con reintentos de consulta simplificada (“Losartan 50 mg” → “losartan”); eligibilidd por puntaje (nombre, dosis, forma, preferir monofármaco); detalle `GET /cima/rest/medicamento?nregistro=`. Extrae `pactivos`, `labtitular`, `dosis`, forma, vía, `docs[].urlHtml` (prospecto tipo 2).
2. **openFDA (EE. UU.)**: `api.fda.gov/drug/label.json` por `generic_name` o `brand_name`; extrae principio activo, fortalezas y laboratorio; enlace a DailyMed.
3. **Wikipedia ES**: búsqueda + resumen REST; para medicamentos filtra oraciones con “efectos secundarios”, “contraindicaciones”, “interacciones”, etc., y guarda el resumen en `med_summary`.
- Timeouts 6–11 s, User-Agent propio, HTTPS únicamente (`usesCleartextTraffic=false`), solo se envía el término escrito. Diagnósticos usan directamente Wikipedia.

## Importar / exportar
- **JSON**: `Backup.exportJson()` serializa diagnósticos, tratamientos, alarmas y registro de tomas; `Backup.importJson()` valida `app == "MedicalClock"` y reemplaza todo en una transacción (luego `AlarmScheduler.scheduleNext` para cada activa). Se usa con SAF (`CreateDocument` / `OpenDocument`), sin permisos de almacenamiento.
- **CSV**: `fecha_hora_programada;accion;fecha_hora_registro;medicamento;dosis`.
- **Compartir**: el JSON completo como texto por el share sheet de Android.
- Copia de seguridad del sistema desactivada (`allowBackup=false` + reglas de extracción de datos que excluyen todo).

## Rendimiento y decisiones
- **Views/XML en vez de Compose** y sin Room/KSP: arranque liviano, APK ~2,8 MB, poca memoria y menos trabajo de calentamiento en teléfonos modestos (objetivo declarado: que ande bien en equipos posteriores a 2015).
- **Fuentes**: Cormorant Garamond (display), Instrument Sans (texto), JetBrains Mono (etiquetas); instancias estáticas subseteadas (Latin + signos) embebidas (~1 MB total).
- **Ilustraciones**: 4 WebP + iconos vectoriales; sonidos OGG sintetizados (~80 KB).
- **Listas**: se inflan en `LinearLayout` (volúmenes pequeños esperados), sin RecyclerView.
- **Hilos**: una sola cola de base de datos y red bajo demanda; UI nunca toca SQLite directamente.
- **Pruebas**: pruebas unitarias JVM de la lógica de adherencia (`app/src/test`). Ver `docs/BENCHMARK.md` para números medidos.