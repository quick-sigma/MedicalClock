# MedicalClock

**Tu central de tratamiento.** Un reloj-alarma médico 100 % local para Android: diagnósticos, medicamentos con su información de referencia, indicaciones, consejos, alarmas, adherencia con calendario de calor, estadísticas para tu médico y respaldo/restauración de tus datos.

Gratis, sin suscripciones, sin cuentas, sin publicidad y sin rastreadores. Todo vive solo en tu teléfono.

<p>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.quicksigma.medicalclock%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fquick-sigma%2FMedicalClock%22%2C%22author%22%3A%22quick-sigma%22%2C%22name%22%3A%22MedicalClock%22%7D">
    <img src="docs/badges/badge_obtainium.png" alt="Get it on Obtainium" width="172">
  </a>
  &nbsp;
  <a href="https://github.com/quick-sigma/MedicalClock/releases/latest">
    <img src="https://img.shields.io/badge/GitHub%20Releases-APK%20v1.0.0-7EE3FF?style=for-the-badge&labelColor=050D22" alt="Descargar APK" height="32">
  </a>
  &nbsp;
  <img src="https://img.shields.io/badge/License-MIT-EDF3FF?style=for-the-badge&labelColor=050D22" alt="MIT">
</p>

> **Con Obtainium** recibes actualizaciones automáticas del APK desde las releases de GitHub. El enlace de la insignia abre Obtainium con la app precargada ([deep link oficial](https://wiki.obtainium.imranr.dev/deep_links)); también puedes añadir a mano la URL del repositorio: `https://github.com/quick-sigma/MedicalClock`.

![Inicio de MedicalClock](docs/capturas/01-inicio.webp)

## Capturas

| Estadísticas | Calendario de adherencia | Alarma con esfera armilar |
|---|---|---|
| ![Estadísticas](docs/capturas/06-estadisticas.webp) | ![Calendario](docs/capturas/07-calendario-adherencia.webp) | ![Alarma](docs/capturas/09-alarma-esfera.webp) |
| **Medicamento y alarmas** | **Alarmas individuales** | **Datos: exportar e importar** |
| ![Medicamento](docs/capturas/04-medicamento-alarma.webp) | ![Alarmas](docs/capturas/05-alarmas.webp) | ![Datos](docs/capturas/08-datos.webp) |

Bienvenida (5 pasos): [1](docs/capturas/12-bienvenida-1.webp) · [2](docs/capturas/13-bienvenida-2.webp) · [3](docs/capturas/14-bienvenida-3.webp). Más: [diagnóstico y tratamientos](docs/capturas/02-diagnostico-tratamientos.webp), [medicamento](docs/capturas/03-medicamento.webp), [ajustes](docs/capturas/10-ajustes.webp), [resumen para tu médico](docs/capturas/11-resumen-medico.webp).

## Qué hace

### Pestaña 1 · Tratamientos — “Tu central de tratamiento”
- **Diagnósticos**: nombre y fecha de declaración opcionales; descripción general buscada en **Wikipedia en español** cuando tú lo pides (o escrita a mano), con fuente y enlace.
- **Tratamientos** dentro de cada diagnóstico, de tres tipos: **Indicación**, **Medicamento** o **Consejo**.
- **Medicamento**: nombre, principio activo, presentación/dosis y laboratorio. “Buscar medicamento” consulta **CIMA (AEMPS, España)** → si no está disponible, **openFDA (EE. UU.)** → si no, un resumen de **Wikipedia** con las frases de efectos secundarios/contraindicaciones filtradas. La información es de referencia, editable, con enlace a la fuente y al **prospecto oficial**.
- **Hoy**: todas las tomas programadas (de tratamientos y alarmas individuales) con estado y confirmación **“Marcar tomada”** / **“Deshacer registro”**.
- **Últimas tomas** y salvaguarda de alarmas: al abrir la app se reprograman las alarmas activas.

### Pestaña 2 · Alarmas — “Tus alarmas”
- **Alarmas individuales** para vitaminas, tomas puntuales o cualquier recordatorio, sin crear un diagnóstico ni tratamiento: nombre, dosis, cada N horas (1–72) y primera toma.
- **Alarmas de tus tratamientos** listadas aparte, con pausa/activación, edición y acceso al tratamiento.
- La primera vez que creas una alarma individual aparece **un aviso único** (“También puedes llevar tu tratamiento completo en la pestaña Tratamientos”).

### Pestaña 3 · Estadísticas
- **Adherencia total, últimos 7 días y últimos 30 días** con barra de color (verde ≥ 90 %, ámbar ≥ 70 %, rosa por debajo).
- **Por medicamento**: porcentaje, barra, tomadas/saltadas/sin registro, 7 y 30 días, racha y última toma.
- **Calendario de adherencia (heatmap mensual)**: verde = todas tomadas; ámbar = parcial; rosa = saltada o sin registro; borde cian = hoy; azul = programadas. Toca un día para ver cada toma y **marcar tomada, saltar o quitar registro**.
- **Sellos de constancia** (gamificación ligera): Primer sello, Tres noches, Semana entera, Quincena, Pulso firme, Un mes de piedra, Cien tomas.
- **Resumen para tu médico**: texto de adherencia autoreportada, listo para **compartir** (hoja de compartir de Android) o copiar; incluye diagnósticos, tratamientos, medicación, alarmas y estadísticas.

### Pestaña 4 · Datos
- **Exportar respaldo JSON** (diagnósticos, tratamientos, alarmas y registro de tomas), **exportar tomas CSV** (para Excel o tu médico), **compartir respaldo como texto** e **importar respaldo** con confirmación previa.
- Aviso de privacidad y aviso legal.

### Alarmas y notificaciones
- Recordatorios exactos con `AlarmManager.setAlarmClock` (y respaldo `setAndAllowWhileIdle` si no hay permiso de alarmas exactas).
- Programación **“cada N horas desde la primera toma”**, con próxima toma visible y reprogramación automática tras reinicio, cambio de hora/zona o actualización de la app.
- **Notificación de alta prioridad** con acciones **“Ya la tomé”** y **“Posponer N min”** (5/10/15 min configurable), versión pública genérica para pantalla bloqueada y **replicado nativo a smartwatch** (Wear OS y relojes que reflejan notificaciones de Android; las acciones viajan con la notificación).
- **Pantalla de alarma** a pantalla completa sobre el bloqueo: hora, medicamento, dosis, **esfera armilar 3D en puntillismo** como artefacto antiguo.
  - En teléfonos con **giroscopio** físico la esfera sigue el giro real del teléfono.
  - Sin giroscopio (como el Redmi A1+ de pruebas): se inclina con el **acelerómetro**, gira sola lentamente y se puede **arrastrar con el dedo**.
- **Sonidos configurables** y agradables: *Amanecer* (kalimba cálida), *Pulso* (campana suave a dos tonos) y *Cristal* (campanillas), con botón **Probar**, más vibración. La pantalla repite el tono en bucle tras el primer aviso.
- **Pulso** de anillos alrededor de la esfera activable/desactivable; la esfera sigue activa aunque el pulso esté apagado.

### Bienvenida (sin tutoriales)
- **Stepper de 5 pasos** con ilustraciones originales (grabado puntillista): central de tratamiento → alarmas individuales → adherencia → **exporta e importa** → reporte para tu médico, privacidad y aviso legal.
- Los avisos contextuales (permisos, aviso único de alarmas, estados vacíos con acción) enseñan el resto sobre la marcha.

## Privacidad y legal (resumen)
- 100 % local: SQLite en el sandbox de la app; sin cuentas, nube, analítica ni anuncios; respaldo del sistema desactivado (`allowBackup=false`).
- Internet solo para búsquedas explícitas (Wikipedia, CIMA, openFDA) enviando únicamente el término buscado.
- **No es un dispositivo médico** (Chile: guía SaMD del ISP y Decreto 25/2026): no diagnostica, no prescribe ni sugiere tratamientos; es un registro personal y recordatorio. Detalle completo y fuentes en [`docs/LEGAL.md`](docs/LEGAL.md).
- Sobre “sin efectos secundarios”: se muestran solo datos de referencia (principio activo, presentación, laboratorio, registro) y siempre se enlaza al **prospecto/ficha oficial** donde están los efectos adversos y precauciones. No se oculta información de seguridad: se evita el sesgo en la ficha y se deriva a la fuente oficial.

## Instalar
1. **Obtainium (recomendado para actualizaciones)**: pulsa la insignia de arriba o añade `https://github.com/quick-sigma/MedicalClock` como fuente. Requiere instalar [Obtainium](https://github.com/ImranR98/Obtainium/releases).
2. **APK directo**: descarga `MedicalClock-v1.0.0.apk` desde [Releases](https://github.com/quick-sigma/MedicalClock/releases/latest) y ábrelo (permite “Instalar apps desconocidas” para el navegador/gestor).
3. Alternativa por ADB: `adb install -r MedicalClock-v1.0.0.apk`.

Requisitos: **Android 8.0+** (probado en Android 12; `minSdk 23`, `targetSdk 35`). APK release: **2,74 MiB**.

### Permisos
| Permiso | Para qué |
|---|---|
| `POST_NOTIFICATIONS` (Android 13+) | Mostrar recordatorios y alarmas. |
| `SCHEDULE_EXACT_ALARM` | Alarmas exactas (Android 12+; en Android 14+ se concede en Ajustes). Sin él se usa mejor esfuerzo. |
| `RECEIVE_BOOT_COMPLETED` | Reprogramar alarmas tras reiniciar. |
| `VIBRATE`, `WAKE_LOCK` | Vibración y despertar pantalla en la alarma. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Botón opcional en Ajustes para quitar optimización de batería (MIUI y otros). |
| `INTERNET` | Solo búsquedas explícitas (Wikipedia, CIMA, openFDA). |

### Notas MIUI / fabricantes chinos
En MIUI (Xiaomi/Redmi) habilita en Ajustes de la app: **Notificaciones**, **Alarmas y recordatorios**, **Mostrar ventanas emergentes mientras se ejecuta en segundo plano** (para que la pantalla de alarma se abra sola con el teléfono bloqueado) y **Autostart**; quita la optimización de batería desde la pestaña Ajustes de MedicalClock (botón “Quitar optimización de batería” / “Autostart MIUI”). La notificación con sonido, vibración y acciones funciona aunque no actives las ventanas emergentes.

## Rendimiento medido
En un Redmi A1+ (MT6761, 4 núcleos, 1,8 GB RAM, Android 12/60 Hz) con el APK release firmado: **APK 2,74 MiB**, **arranque en frío ≈ 861 ms** (mediana de 3 corridas), **PSS ≈ 52 MiB**, **0,94 % de frames janky** en scroll (320 frames, p99 16 ms) y **base SQLite de 48 KB** con datos de demo. Metodología y detalles en [`docs/BENCHMARK.md`](docs/BENCHMARK.md).

## Compilar
Requisitos: JDK 17, Android SDK con plataforma 35 y build-tools 35.0.0. El wrapper de Gradle incluido descarga Gradle 8.11.1.

```bash
git clone https://github.com/quick-sigma/MedicalClock.git
cd MedicalClock

# Debug
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Release firmado
export MC_KEYSTORE_FILE=/ruta/release.jks
export MC_KEYSTORE_PASSWORD=...
export MC_KEY_ALIAS=medicalclock
export MC_KEY_PASSWORD=...
./gradlew assembleRelease
```

El keystore de firma **no** está en el repositorio. Las releases oficiales se firman con un keystore guardado fuera del repo y GitHub Actions (secretos `MC_KEYSTORE_BASE64`, `MC_KEYSTORE_PASSWORD`, `MC_KEY_ALIAS`, `MC_KEY_PASSWORD`; flujo en `.github/workflows/release.yml`). Si compilas tu propia copia, usa tu keystore: las actualizaciones sobre la app oficial requerirán desinstalar antes si la firma cambia.

### Pruebas
```bash
./gradlew test          # pruebas unitarias JVM de la lógica de adherencia (ocurrencias, estados, %, rachas, calendario)
```
Ver [`docs/BENCHMARK.md`](docs/BENCHMARK.md) y [`scripts/benchmark.sh`](scripts/benchmark.sh) para las mediciones en dispositivo.

## Estructura
```text
app/src/main/java/com/quicksigma/medicalclock/
  App.kt · data/ (MedicalDb, Models, Adherence, Gamification, Backup, Prefs, DbIo)
  net/Lookups.kt            # CIMA → openFDA → Wikipedia (con filtro de efectos secundarios)
  alarm/                    # AlarmScheduler, AlarmReceiver, DoseActionReceiver, BootReceiver, Notifications, AlarmSounds
  ui/                       # MainActivity (4 pestañas), AnalyticsFragment, TreatmentDetailActivity, RingingActivity,
                            # ArmillarySphereView (esfera 3D), BarView, OnboardingActivity, SettingsActivity, ...
app/src/main/res/           # layouts XML, drawables, fuentes OFL, sonidos OGG, ilustraciones WebP
docs/                       # ARQUITECTURA, LEGAL, FEATURES, BENCHMARK, capturas, insignia Obtainium
scripts/benchmark.sh        # medición reproducible por ADB
.github/workflows/release.yml
```

## Documentación
- [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md) — capas, esquema SQLite, flujo de alarmas, búsquedas, decisiones y rendimiento.
- [`docs/FEATURES.md`](docs/FEATURES.md) — investigación 2026 de apps similares (Medisafe, MyTherapy, ChronoPill, MedTimer, Dosezy, Nexpill, apps de inyecciones/GLP-1…), funciones premium y hoja de ruta P1–P3 para integrarlas gratis.
- [`docs/LEGAL.md`](docs/LEGAL.md) — encuadre legal en Chile, fuentes de datos y sus licencias, privacidad y límites.
- [`docs/BENCHMARK.md`](docs/BENCHMARK.md) — números reales medidos en el dispositivo de desarrollo y metodología.

## Créditos
- Diseño, producto y código: **Jaime Crispi (Pyramidbuilder / quick-sigma)**.
- Ilustraciones de bienvenida y del estado vacío: generadas para este proyecto con **Magnific** (estilo grabado puntillista).
- Fuentes: Cormorant Garamond, Instrument Sans y JetBrains Mono (SIL OFL 1.1; licencias en `app/src/main/res/font/` y `docs/`).
- Datos de referencia en tiempo de ejecución: Wikipedia en español (CC BY-SA 4.0), CIMA · AEMPS (datos abiertos) y openFDA · FDA (dominio público). MedicalClock no está afiliado a ninguna de ellas.
- Licencia: **MIT** (ver [`LICENSE`](LICENSE)).
