# MedicalClock

[English](README.en.md) · [Portafolio](https://pyramidbuilder-portfolio.pyramidbuilder1.workers.dev/)

**Tu central de tratamiento.** Un reloj-alarma médico 100 % local para Android: diagnósticos, medicamentos con información de referencia, indicaciones y consejos; **pautas de alarma avanzadas**; registro honesto de tomas; inventario, receta y pedido de farmacia; rotación de inyecciones; estadísticas con calendario de calor; **informe PDF nativo**; respaldo ZIP con fotos; widget, mosaico rápido y mucho más.

Gratis, sin suscripciones, sin cuentas, sin publicidad y sin rastreadores. Todo vive solo en tu teléfono.

<p>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.quicksigma.medicalclock%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fquick-sigma%2FMedicalClock%22%2C%22author%22%3A%22quick-sigma%22%2C%22name%22%3A%22MedicalClock%22%7D">
    <img src="docs/badges/badge_obtainium.png" alt="Get it on Obtainium" width="172">
  </a>
  &nbsp;
  <a href="https://github.com/quick-sigma/MedicalClock/releases/latest">
    <img src="https://img.shields.io/badge/GitHub%20Releases-APK%20v1.2.2-7EE3FF?style=for-the-badge&labelColor=050D22" alt="Descargar APK" height="32">
  </a>
  &nbsp;
  <img src="https://img.shields.io/badge/License-MIT-EDF3FF?style=for-the-badge&labelColor=050D22" alt="MIT">
</p>

> **Con Obtainium** recibes actualizaciones automáticas del APK desde las releases de GitHub. El enlace de la insignia abre Obtainium con la app precargada ([deep link oficial](https://wiki.obtainium.imranr.dev/deep_links)); también puedes añadir a mano `https://github.com/quick-sigma/MedicalClock`.

![Inicio de MedicalClock](docs/capturas/01-inicio.webp)

## Novedades de la versión 1.2.2

- **Cargar pastillero:** botón **CARGAR PASTILLERO** en Inventario para sumar de una vez el stock de **7, 14, 28 o 30 días** según las tomas activas (tomas/día × unidades por toma, redondeado hacia arriba). El diálogo muestra las unidades de cada opción, actualiza la cantidad y el resumen de agotamiento; se confirma con **Guardar inventario**.
- **Cálculo puro y probado:** `InventoryLogic.pillboxUnits` y `pillboxNewQuantity` (fracciones de comprimido, pautas cada 12 h, días inválidos y stock negativo).
- **Pruebas:** 34 unitarias JVM (2 nuevas).

### Versión 1.2.1

- **Motivos de salto en Estadísticas:** nueva tarjeta con barras por motivo (**No me lo tomé**, **No lo voy a tomar**, Olvido, Indicación médica, Efectos adversos, Ayuno, Enfermedad, Otro), selector **Total / 30 días / 7 días** y recuento de justificados frente a no justificados.
- **Resumen para el médico y PDF:** añade el reparto de motivos de salto del periodo.
- **Pruebas:** 32 unitarias JVM (nueva prueba de `skipReasonCounts` por motivo y ventana).

### Versión 1.2.0

- **“No me lo tomé” en la alarma**: nuevo botón **NO ME LO TOMÉ** en la pantalla de alarma. Abre un diálogo para elegir el motivo (**No me lo tomé**, **No lo voy a tomar**, indicación médica, efectos adversos, ayuno, enfermedad, olvido u otro) y una nota opcional; guarda la toma (o el grupo entero si hay varias a la misma hora) como **saltada** en `dose_log`, así que **cuenta en las estadísticas** de adherencia, no descuenta stock, cancela repeticiones y reprograma la próxima toma.
- **Notificación con tres acciones**: **Tomada / No tomé / Posponer**. “No tomé” registra el motivo `did_not_take` al instante.
- **Estados visibles**: “No me lo tomé” y “No lo voy a tomar” aparecen en Inicio (chip), Últimas tomas, detalle del día y estadísticas. Son motivos no justificados: bajan la adherencia como corresponde.
- **Pruebas**: 31 unitarias JVM (nuevas pruebas de los dos motivos y su conteo en estadísticas), más verificación en dispositivo del diálogo de alarma y de la acción de notificación.

### Versión 1.1.0

- **Motor de pautas v2**: cada N horas (con ventana diaria y opción flotante desde la última toma), **horas fijas** con etiqueta y dosis por horario, cada N días, **planes por pasos** (escalada/descenso/titulación, por días o número de dosis), días de la semana, **ciclo activo/pausa**, fecha de inicio y fin de curso.
- **Formas farmacéuticas** (comprimido, cápsula, jarabe, gotas, inyección/pluma, inhalador, aerosol, parche, crema, sobre) y **unidades por dosis** con fracciones (0,5; 0,25).
- **Tomas agrupadas**: “Tomar todas” cuando varias tomas coinciden a la misma hora.
- **Registro honesto**: tomada / **saltada con motivo** (los motivos justificados no cortan la racha), **corregir hora conservando la original**, quién administró, nota, **sitio de inyección sugerido**, **deshacer 5 s**, umbrales configurables de “tarde” y “omitida”.
- **Recordatorios que insisten**: repetición automática a los 5 y/o 10 min si no confirmas; teclas de volumen silencian la alarma; gesto atrás pospone; duración del tono configurable.
- **Inventario y receta**: stock con descuento automático, “Reponer”, proyección de agotamiento, avisos locales de stock bajo/caducidad (también **consumo tras apertura**), nº de receta y repeticiones, médico y farmacia con llamada en un toque, **foto de la caja** y **pedido de receta** para 15/30/60/90 días.
- **Informe PDF nativo** con rango de fechas (Todo / 7 / 30 / 90 días), además de compartir y copiar.
- **Respaldo ZIP con fotos**, importación con **reemplazar todo o agregar a lo actual**, **copias automáticas locales rotativas** restaurables.
- **Widget de inicio**, **mosaico de ajustes rápidos** (próxima toma), **notificación persistente opcional** (silenciosa).
- **Modo viaje** (al cambiar de zona horaria: hora local u momento original) y **Chequeo de confiabilidad** con alarma de prueba en 1 minuto.
- **Bienestar**: opción para ocultar rachas y sellos; umbral de gracia antes de marcar una toma como omitida.
- **Versión debug en paralelo** (`com.quicksigma.medicalclock.debug`): para probar sin tocar tus datos.

## Capturas

| Estadísticas | Calendario de adherencia | Alarma con esfera armilar |
|---|---|---|
| ![Estadísticas](docs/capturas/06-estadisticas.webp) | ![Calendario](docs/capturas/07-calendario-adherencia.webp) | ![Alarma](docs/capturas/09-alarma-esfera.webp) |
| **Medicamento y alarmas** | **Alarmas individuales** | **Datos: exportar e importar** |
| ![Medicamento](docs/capturas/04-medicamento-alarma.webp) | ![Alarmas](docs/capturas/05-alarmas.webp) | ![Datos](docs/capturas/08-datos.webp) |

Bienvenida (5 pasos): [1](docs/capturas/12-bienvenida-1.webp) · [2](docs/capturas/13-bienvenida-2.webp) · [3](docs/capturas/14-bienvenida-3.webp). Más: [diagnóstico y tratamientos](docs/capturas/02-diagnostico-tratamientos.webp), [medicamento](docs/capturas/03-medicamento.webp), [ajustes](docs/capturas/10-ajustes.webp), [resumen para tu médico](docs/capturas/11-resumen-medico.webp).

## Qué hace

### Pestaña 1 · Tratamientos e Inicio
- **Diagnósticos** con descripción opcional buscada en **Wikipedia en español** bajo pedido.
- **Tratamientos**: Indicación, Medicamento o Consejo. En Medicamento se guarda **forma farmacéutica**, principio activo, presentación y laboratorio; “Buscar medicamento” consulta **CIMA (AEMPS)** → **openFDA** → **Wikipedia** con enlace al prospecto oficial.
- **Inicio**: próxima toma con cuenta regresiva; **Hoy** agrupado por horario con “TOMAR TODAS” y acciones rápidas; toca una toma para abrir la **hoja de registro** (tomada, saltada con motivo, corregir hora, quién, nota, sitio de inyección, quitar). **DESHACER** durante 5 s en la barra inferior.
- **Detalle del tratamiento**: ficha de referencia, alarmas con su pauta y próxima toma, e **Inventario y receta** (stock, caducidad, consumo tras apertura, receta, médico/farmacia, foto local).

### Pestaña 2 · Alarmas
- **Alarmas individuales** (vitaminas, tomas puntuales) sin tratamiento, y alarmas de tus tratamientos.
- Editor de alarma en pantalla completa y sin ruido: dosis, forma, frecuencia (4 modos) y **Opciones avanzadas** plegables: días de la semana, ventana diaria, intervalo flotante, ciclo activo/pausa, unidades por dosis, inicio y término.
- **Planes por pasos**: la app solo registra la pauta que copias de tu profesional; nunca sugiere dosis.
- Aviso único la primera vez que creas una alarma individual.

### Pestaña 3 · Estadísticas
- Adherencia total, 7 y 30 días; por medicamento; racha y última toma (ocultables en Ajustes → Bienestar).
- **Calendario de adherencia mensual** editable por día; toca una toma para abrir la hoja de registro.
- **Sellos de constancia** (opcionales) y **Resumen para tu médico**: rango Todo/7/30/90 días, **PDF nativo**, compartir y copiar.
- Estados respetuosos: “Tomada tarde” según umbral, “Saltada (justificada)”, “No me lo tomé”, “No lo voy a tomar”, “Pendiente” dentro del margen de gracia.

### Pestaña 4 · Datos
- **Exportar respaldo ZIP con fotos**, exportar tomas CSV (con motivo, quién, nota y sitio), compartir respaldo como texto.
- **Importar respaldo ZIP o JSON** eligiendo **Reemplazar todo** o **Agregar a lo actual** (remapeo de IDs).
- **Restaurar copia automática** (la app guarda hasta 5 copias locales rotativas en su almacenamiento privado; se activa/desactiva en Ajustes).
- **Generar pedido de receta** (15/30/60/90 días) listo para compartir.

### Recordatorios, plataforma y ahorro de batería
- `AlarmManager.setAlarmClock` (o `setAndAllowWhileIdle` si falta permiso de alarmas exactas); reprogramación tras reinicio, cambio de hora, zona horaria (según **Modo viaje**) y actualización.
- Notificación de alta prioridad con acciones **Tomada / No tomé / Posponer** (en grupo: **Tomadas / No tomé / Posponer**; etiquetas cortas para que quepan en pantallas MIUI), versión pública genérica para pantalla bloqueada y **puente nativo a smartwatch**. Si no confirmas, **repite a los 5 y/o 10 min**.
- **Pantalla de alarma** a pantalla completa sobre bloqueo con **esfera armilar 3D en puntillismo**: giroscopio si existe; si no, acelerómetro + giro suave + arrastre. Botones **YA LA TOMÉ**, **NO ME LO TOMÉ** (abre un diálogo para elegir motivo —“No me lo tomé”, “No lo voy a tomar”, olvido, efectos adversos, indicación médica, ayuno, enfermedad u otro— y nota opcional; la guarda como saltada en tus estadísticas) y **POSPONER N MIN**. Teclas de volumen silencian; atrás pospone; tono en bucle o 30/60 s.
- **Widget de inicio** (próxima toma + “Ya la tomé” si está pendiente), **mosaico de ajustes rápidos** y **notificación persistente** discreta opcional.
- **Ajustes**: 3 sonidos con prueba, posponer 5/10/15 min, pulso, repetición de avisos, duración del tono, umbrales de tarde/omitida, zona horaria, bienestar, respaldo automático, **Chequeo de confiabilidad** (permisos, batería, autostart y alarma de prueba en 1 minuto).

## Privacidad y legal (resumen)
- 100 % local: SQLite en el sandbox de la app; sin cuentas, nube, analítica ni anuncios; `allowBackup=false`.
- Internet solo para búsquedas explícitas (Wikipedia, CIMA, openFDA) enviando únicamente el término buscado.
- **No es un dispositivo médico** (Chile: guía SaMD del ISP y Decreto 25/2026): no diagnostica, no prescribe, no sugiere dosis; es un registro personal y recordatorio. Detalle y fuentes en [`docs/LEGAL.md`](docs/LEGAL.md).
- El inventario y el pedido de receta son ayudas de registro; no son recetas ni reemplazan a tu profesional o farmacia.

## Instalar
1. **Obtainium (recomendado)**: pulsa la insignia de arriba o añade `https://github.com/quick-sigma/MedicalClock` como fuente.
2. **APK directo**: descarga `MedicalClock-v1.2.2.apk` desde [Releases](https://github.com/quick-sigma/MedicalClock/releases/latest).
3. ADB: `adb install -r MedicalClock-v1.2.2.apk`.

Requisitos: **Android 8.0+** (`minSdk 23`, `targetSdk 35`).

### Versión debug (para probar sin tocar tus datos)
La build debug se instala **en paralelo** como *MedicalClock Debug* (`com.quicksigma.medicalclock.debug`), con su propia base de datos. Sirve para las pruebas automatizadas y para probar cambios sin riesgo para la app personal:

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Permisos
| Permiso | Para qué |
|---|---|
| `POST_NOTIFICATIONS` (Android 13+) | Recordatorios y alarmas. |
| `SCHEDULE_EXACT_ALARM` | Alarmas exactas (Android 12+). |
| `RECEIVE_BOOT_COMPLETED` | Reprogramar tras reiniciar. |
| `VIBRATE`, `WAKE_LOCK` | Vibración y despertar pantalla en la alarma. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Botón opcional en Ajustes/Confiabilidad. |
| `INTERNET` | Solo búsquedas explícitas (Wikipedia, CIMA, openFDA). |

### Notas MIUI / fabricantes chinos
Activa **Notificaciones**, **Alarmas y recordatorios**, **Mostrar ventanas emergentes en segundo plano** y **Autostart**; quita la optimización de batería. El **Chequeo de confiabilidad** te lleva a cada ajuste y prueba una alarma real en 1 minuto.

## Compilar y probar
Requisitos: JDK 17, Android SDK 35 y build-tools 35.0.0. El wrapper incluido descarga Gradle 8.11.1.

```bash
git clone https://github.com/quick-sigma/MedicalClock.git
cd MedicalClock
./gradlew test                       # 34 pruebas unitarias JVM
./gradlew connectedDebugAndroidTest  # 7 pruebas instrumentadas (BD + UI Automator) sobre la app debug
python3 scripts/e2e_android.py --shots /tmp/e2e_shots   # E2E ADB + UI Automator (solo paquete .debug)
./gradlew assembleDebug              # APK debug paralelo
./gradlew assembleRelease            # requiere keystore en variables MC_KEYSTORE_*
```

- Detalle de la estrategia de pruebas y mapa feature → prueba: [`docs/TESTING.md`](docs/TESTING.md).
- La firma release usa un keystore **fuera del repositorio**; GitHub Actions construye y publica el APK firmado en cada tag `v*` (`.github/workflows/release.yml`).

## Estructura
```text
app/src/main/java/com/quicksigma/medicalclock/
  App.kt · data/ (Models, MedicalDb v4, Schedule, Adherence, InventoryLogic, Backup, PhotoStore, Prefs, DbIo, Gamification)
  net/Lookups.kt            # CIMA → openFDA → Wikipedia
  alarm/                    # AlarmScheduler, DoseActions, AlarmReceiver, DoseActionReceiver, Notifications, InventoryAlerts, BootReceiver, TestAlarmReceiver
  widget/                   # MedicalClockWidgetProvider, MedicalClockTileService, WidgetAndOngoing
  ui/                       # MainActivity, AlarmEditActivity, InventoryActivity, DoseDialogs, Kit, AnalyticsFragment,
                            # TreatmentDetail/Edit, DoctorSummaryActivity, PdfReport, SettingsActivity, ReliabilityActivity,
                            # RingingActivity, ArmillarySphereView, OnboardingActivity...
app/src/test/               # 34 pruebas unitarias JVM
app/src/androidTest/        # 7 pruebas instrumentadas (DB + UI Automator)
scripts/benchmark.sh        # medición reproducible por ADB
scripts/e2e_android.py      # automatización E2E (solo build debug)
docs/                       # ARQUITECTURA, FEATURES, LEGAL, BENCHMARK, TESTING, capturas, fuentes OFL
.github/workflows/release.yml
```

## Documentación
- [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md) — capas, esquema SQLite v4, motor de pautas, flujo de alarmas, inventario, respaldo y rendimiento.
- [`docs/FEATURES.md`](docs/FEATURES.md) — investigación 2026 de apps similares y hoja de ruta P1–P3 (P1 implementada en v1.1.0).
- [`docs/TESTING.md`](docs/TESTING.md) — batería de pruebas y automatización (unitarias, instrumentadas, E2E).
- [`docs/LEGAL.md`](docs/LEGAL.md) — encuadre legal en Chile, fuentes y licencias.
- [`docs/BENCHMARK.md`](docs/BENCHMARK.md) — mediciones reales en dispositivo y metodología.

## Créditos
- Diseño, producto y código: **Jaime Crispi (Pyramidbuilder / quick-sigma)**.
- Ilustraciones de bienvenida y del estado vacío: generadas para este proyecto con **Magnific** (estilo grabado puntillista).
- Fuentes: Cormorant Garamond, Instrument Sans y JetBrains Mono (SIL OFL 1.1).
- Datos de referencia: Wikipedia en español (CC BY-SA 4.0), CIMA · AEMPS (datos abiertos) y openFDA · FDA (dominio público). MedicalClock no está afiliado a ninguna de ellas.
- Licencia: **MIT** (ver [`LICENSE`](LICENSE)).