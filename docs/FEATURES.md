# MedicalClock — investigación de apps similares y funciones a integrar

Revisión de diciembre de 2026 basada en fichas de Google Play/App Store, centros de ayuda oficiales y reseñas públicas de las apps de recordatorio de medicamentos más conocidas. Objetivo: detectar **funciones que otras apps cobran como premium** para integrarlas **gratis y sin suscripciones**, respetando el diseño local-first.

## 1. Qué hacen las apps líderes (y qué cobran)

| App | Funciones destacadas | Qué suele ser premium / pago |
|---|---|---|
| **Medisafe** | Recordatorios de pastillas, historial de dosis e informes, **recordatorio de recarga (refill)** con pastillas restantes, **Medfriend** (cuidador ve si se saltó una dosis), chequeador de interacciones medicamentosas (EE. UU., inglés), medidores de salud (peso, presión, glucosa), Wear OS, tonos personalizados, modo fin de semana y zona horaria automática | Precio ~US$4,99/mes o US$39,99/año: medicamentos ilimitados, Medfriends ilimitados, dependientes ilimitados, todos los medidores de salud, todos los tonos (Medtones), personalización de color |
| **MyTherapy** | Recordatorios de medicación, mediciones, citas médicas y chequeos de síntomas; **informe PDF** descargable; vista en vivo temporal con **código de 45 minutos** para médico/cuidador; pantalla de progreso semanal (✓ tomada, ✗ saltada, ? sin datos) | Gratis con funciones de informe/vista compartida; no es un modelo de suscripción agresivo |
| **ChronoPill** | **Perfiles familiares** (mismos datos separados por persona): 1 familiar gratis, hasta 4 con Premium; historial por perfil; **informe médico PDF** con Premium; panel de cuidador (Pro) con enlace cifrado temporal | Premium por perfiles + PDF; Pro por panel de cuidador |
| **RememRx** | Recordatorios; app de **Apple Watch** completa (confirmar dosis, registrar varias, recuperar dosis); historial completo; sincronización iCloud | Compra única: app de reloj completa, **historial completo** (no solo última semana), iCloud backup/sync |
| **Caremint** | Recordatorios atractivos; **conteo de pastillas** que baja con cada dosis y avisa recarga; control de vencimiento; escanear caja con IA para nombre, dosis y caducidad; aviso a la familia si se salta una dosis | Escaneo IA limitado; funciones de anillos familiares |
| **RemMedy** | **Inventario y recarga gratis**: cantidad actual, tamaño del envase, umbral de stock bajo; tres modos de cálculo (simple, manual, automático por concentración) | Gratis |
| **Round Health / EveryDose / Mediteo / Pill Reminder** | Recordatorios fiables, historial, adherencia, refill, widgets, Wear OS, exportar historial, agendas flexibles | Varía: refill, informes PDF, widgets premium, nubes, múltiples perfiles |

Fuentes cualitativas: centros de ayuda y tiendas oficiales de cada app (Medisafe Help Center y Google Play; MyTherapy; ChronoPill; RememRx App Store; Caremint; RemMedy manual), consultadas en diciembre de 2026.

## 2. Lo que MedicalClock ya ofrece gratis (en vez de premium)

| Función que otras cobran | Estado en MedicalClock |
|---|---|
| Medicamentos, diagnósticos y tratamientos ilimitados | ✅ |
| Alarmas ilimitadas por medicamento + **alarmas individuales** sin tratamiento | ✅ |
| Tonos personalizados (“Medtones”) | ✅ 3 tonos propios + vibración + botón Probar |
| Calendario de adherencia tipo heatmap y estadísticas 7/30/total | ✅ |
| Rachas, logros y sellos de constancia | ✅ |
| Informe para el médico (compartir/copiar) | ✅ texto listo para consulta |
| Exportar e importar datos | ✅ JSON completo + CSV de tomas + compartir texto |
| Recordatorio de refill / inventario | ⏳ roadmap P1 |
| Wear OS / smartwatch | ✅ notificaciones nativas replicadas con acciones; ⏳ tile propio P2 |
| Informe PDF | ⏳ roadmap P1 |
| Perfiles familiares | ⏳ roadmap P2 (local) |
| Privacidad sin nube, sin cuentas, sin anuncios | ✅ (no es premium: es el diseño) |

## 3. Funciones que vale la pena integrar (gratis, sin suscripciones)

Prioridad = impacto para el usuario / esfuerzo / riesgo legal o de privacidad.

### P1 — Alto impacto, bajo riesgo (siguiente iteración)
1. **Inventario y recordatorio de recarga** (inspirado en Medisafe/RemMedy/Caremint)
   - Campos por medicamento: unidades por dosis (p. ej. 1 comprimido), stock actual, umbral mínimo.
   - Al confirmar “Ya la tomé” se descuenta stock; con stock ≤ umbral se genera una **alarma/aviso de recarga** (puede usar el mismo motor de alarmas).
   - Cálculo de “días restantes” según `every_hours` y dosis. Todo local.
2. **Informe PDF para el médico** (MyTherapy/ChronoPill lo dan como premium)
   - `PdfDocument` nativo de Android, sin librerías: resumen de adherencia, medicamentos, alarmas, notas y rango de fechas; botón Compartir/Guardar.
   - Riesgo legal: mismo encuadre que el resumen actual (autoreportado, no oficial).
3. **Citas médicas y recordatorios puntuales** (MyTherapy)
   - Reutilizar las **alarmas individuales** añadiendo un tipo “cita” o “toma única” (fecha y hora específicas, sin repetición) para no duplicar motor.
4. **Tomas únicas / fin de tratamiento** (antibióticos de 7 días)
   - Opción “solo por N días” o fecha de término en alarmas; al terminar, `ended_at` automático (el historial ya está preparado).
5. **Widget de pantalla de inicio** (próxima toma + botón “Tomé”) — `AppWidgetProvider` + `RemoteViews`; bajo consumo, alto valor.
6. **Ajustes rápidos en la notificación**: tercera acción “Saltar” (opcional para no saturar) y acciones directas desde el reloj.
7. **Importar CSV de tomas** (complemento de exportar) y **combinar respaldos** en vez de reemplazar.

### P2 — Valor medio, esfuerzo medio
8. **Perfiles locales** (ChronoPill): varias personas/familiares en el mismo teléfono con conmutador; sin cuentas. Implica añadir `profile_id` a diagnósticos/tratamientos y filtros.
9. **Historial y registro de síntomas/mediciones ligero** (MyTherapy): notas por día (ánimo, presión, peso) solo si el usuario lo pide; nunca interpretar ni diagnosticar. Exportable al informe.
10. **Foto de la caja/receta y PDFs adjuntos** (almacenamiento local): imagen en el resumen del medicamento; PDFs de recetas con visor local.
11. **App de reloj / Tile Wear OS** con Data Layer (requiere Google Play Services en el reloj): próxima toma y confirmación desde el reloj. La notificación replicada ya cubre lo esencial; un tile es el siguiente paso.
12. **Bloqueo de la app con PIN/biometría** y **respaldo cifrado con contraseña** (AES con Android Keystore o derivación PBKDF2): protege el JSON exportado y la base si el teléfono se comparte.
13. **Dosis flexible**: “con comidas”, ventanas de tolerancia para marcar como tarde, y reprogramación inteligente tras una toma tarde (con reglas claras y conservadoras).
14. **Sonidos propios**: permitir elegir un tono del sistema o archivo OGG local (los canales de notificación obligan a crear un canal por tono; se puede gestionar con límite).
15. **Idioma**: cadenas en recurso para añadir inglés (`values-en`).
16. **Atajos / App Shortcuts** (Nueva alarma, Nueva toma) y **Quick Settings Tile** (“Próxima toma”).

### P3 — Ideas de otras apps con más riesgo o que NO encajan con la promesa
17. **Chequeador de interacciones medicamentosas** (Medisafe, solo EE. UU./inglés): acercaría la app a territorio de dispositivo médico y requiere datos clínicos validados. **No hacer** sin registro sanitario; como máximo un enlace informativo a fuentes oficiales sin recomendación automática.
18. **Sincronización en la nube / multidispositivo** (iCloud/Medfriend): contradice “sin nube” y añade datos sensibles en servidores. Alternativa local-first: exportar/importar y compartir un resumen temporal (código de un solo uso) sin cuentas.
19. **Escaneo con IA de cajas** (Caremint): añade tamaño, red y dependencia de red/modelo; además puede confundir dosis. Alternativa: ingresar manual o buscar por nombre en CIMA/openFDA.
20. **Cuidador remoto** (Medisafe Medfriend, ChronoPill Pro): requiere backend y consentimiento; dejar para una versión futura con cifrado extremo a extremo o compartir informe manual.
21. **Suscripciones, anuncios o rastreadores**: **nunca** (promesa del proyecto: gratis, sin suscripciones, sin nube).

## 4. Criterios de diseño para todo lo nuevo
- **No diagnosticar ni recomendar**: solo registrar, recordar y mostrar estadísticas autoreportadas.
- **Local-first por defecto**: cualquier función nueva debe funcionar sin conexión; Internet solo si el usuario pide una búsqueda.
- **Rendimiento en teléfonos modestos**: sin Compose pesado ni librerías 3D; Canvas nativo; una sola cola de E/S; APK < 4 MB si es posible.
- **Sin tutoriales largos**: avisos contextuales de una sola vez + estados vacíos con acción (patrón ya usado en onboarding, alarmas individuales y pantallas vacías).
- **Legalidad**: ver `docs/LEGAL.md`; mantener el encuadre de registro personal y recordatorio; enlazar prospectos oficiales; atribuir fuentes.