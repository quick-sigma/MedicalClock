# MedicalClock — investigación de apps similares y nuevos features (revisión 2, dic-2026)

Segunda pasada de investigación (23-dic-2026). Además de las apps generales de la revisión 1, se revisaron apps **open source** (MedTimer, Dosezy, Nexpill, PillMate, Flare Enough, Medic Log), especializadas en **inyecciones / GLP-1**, **PRN (según necesidad)**, **cuidadores y adultos mayores**, y las fichas/precios vigentes en Google Play, App Store, F-Droid, centros de ayuda y sitios oficiales. Objetivo: detectar funciones que otras apps cobran como premium para integrarlas **gratis, local-first, sin cuentas ni nube**, y mantener a MedicalClock liviana para teléfonos modestos.

> **Estado de implementación (v1.1.0, dic-2026):** la **P1 completa** de la hoja de ruta de §4 ya está implementada y probada en la app: motor de pautas v2, tomas agrupadas, registro honesto, inventario/receta/pedido, formas farmacéuticas y rotación de inyecciones, informe PDF + respaldo ZIP/automático, widget/mosaico/notificación persistente, modo viaje + chequeo de confiabilidad y opciones de bienestar. Detalle técnico en [`ARQUITECTURA.md`](ARQUITECTURA.md) y pruebas en [`TESTING.md`](TESTING.md).

## 1. Panorama 2026: qué hacen las apps líderes y cómo cobran

### 1.1 Generales y de pago

| App | Funciones diferenciales | Modelo de precio / notas |
|---|---|---|
| **Medisafe** | Recordatorios, historial e informes; **Medfriend** (avisa a un contacto ~1 h después de una dosis omitida); **refill** con pastillas restantes; medidores de salud; **modo fin de semana**; **detección automática de zona horaria**; Wear OS; Medtones; chequeador de interacciones (solo EE. UU. e inglés) | Desde 2026 es **totalmente pagada fuera de EE. UU.**: 14 días de prueba y luego **US$4,99/mes o US$39,99/año** ([ayuda Medisafe](https://help-center.medisafe.com/en/articles/13052285-medisafe-is-now-a-fully-paid-app-for-users-outside-the-u-s)) |
| **MyTherapy** | Recordatorios, **diario de síntomas y >20 mediciones**, **citas médicas**, **registro de sitios de inyección**, seguimiento de titulación en inyecciones para perder peso, **informe PDF**, **vista en vivo temporal con código de 45 min**, registro semanal (✓/✗/?) | Gratis **con anuncios**; Plus pago (≈US$9,99/año o US$49,99 pago único según listado de EE. UU. citado por [ChronoPill](https://chronopill.com/), oct-2026) |
| **ChronoPill** (iOS/Watch) | **Prospectos oficiales sin conexión** (7 países, incluido CIMA España), **modo viaje** (mantener hora local u hora original), **tarjeta de principio activo (INN) para farmacia**, **modo ayuno** (7 tradiciones, sin mover recordatorios solo), lectura de cajas/códigos QR/Data Matrix **en el dispositivo**, escaneo de receta, perfiles familiares, panel de cuidador con enlace cifrado temporal, **matemática de pautas/stock verificada en Lean 4** | Gratis hasta 3 medicamentos; Premium **US$39,99/año o US$89,99 pago único**; 1 familiar gratis (hasta 4 con Premium); panel cuidador (Pro); sin cuentas ni anuncios ([sitio](https://chronopill.com/)) |
| **EveryDose** | Lista de medicamentos, prospectos, imágenes de fármacos, alertas de interacción (EE. UU.), **hasta 5 perfiles** (Plus), **14+ medidores de salud** con gráficos, recordatorios de recarga, temas/avatares; productos para clínicas y aseguradoras | Plan gratis + **EveryDose Plus** ([Plus](https://www.everydose.ai/app/plus), [features](https://www.everydose.ai/app/features)) |
| **Dosecast** | Pautas diarias/semanales/mensuales, cada X días/semanas, **después de X horas/días desde la última dosis**, **máximo de dosis por día o 24 h**, registro tardío, saltar antes/después, posponer individual o en grupo, **silenciamiento inteligente** (noche y pausas del tratamiento), zona horaria, **recordatorio de respaldo** si no se atiende, médico/farmacia con llamar/correo en 1 toque, nº de receta y **repeticiones restantes**, fotos del medicamento, múltiples tipos (inyección, inhalador, gotas, spray, crema, parche, líquido) y multipersona | Gratis; **Pro con CloudSync** para multidispositivo ([features](https://dosecast.com/features)) |
| **Caremint** | Timbre tipo alarma; si no se contesta **repite a los 5 y 10 min y envía un último aviso**; Tomar/posponer/saltar desde la alarma; suena con Silencio/No molestar; **deshacer**; conteo de pastillas y **control de vencimiento**; escaneo IA de caja; aviso a la familia | Gratis hasta 3 medicamentos; alertas familiares y escaneo IA con Premium; **próximamente en Android** ([sitio](https://caremint.app/)) |
| **Pilora** | Escaneo de etiqueta (ingredientes, cantidad, porción), recordatorio con botón Tomar, **avisos de dosis omitida**, **Pro**: comidas/ayuno, **fases, descensos y ciclos on/off**, alertas críticas, recarga, **horas de silencio**; Family hasta 6 personas | Gratis 5 ítems y 1 horario por ítem; Pro y Family pagos ([Pilora](https://pilora.app/app/pill-reminder)) |
| **DoseAlert** | **8 estilos de pauta**: horas fijas, cada X horas (fija o **flotante desde la última toma**), ventana activa diaria, cada X días/semanas, días específicos, **ciclos on/off**, **descenso escalonado (taper)**, **PRN con enfriamiento**; fecha de inicio y **fin de curso**; **"tomar B 30 min después de A"**; **"Todas tomadas" en un toque** para grupo de misma hora; escaneo de etiqueta de farmacia; paquetes de fotos de prueba cifrados; emparejamiento de dos teléfonos para cuidador | Prueba 7 días y luego **US$9,99 CAD pago único**, sin suscripción ([pautas](https://dosealert.app/help/schedules), [sitio](https://dosealert.app/)) |
| **PillRem** (iOS) | Escaneo de caja (nombre, dosis, vencimiento), **foto de la caja en cada dosis y en widgets**, **hasta 8 perfiles familiares**, avisos críticos, Live Activity/Dynamic Island, **modo discreto** (oculta nombres en bloqueo), widgets que registran dosis, progreso semanal/mensual/anual | Gratis con funciones; sin anuncios ni cuenta ([PillRem](https://www.pillremapp.com/)) |
| **Round Health** | Ventana de recordatorio flexible (hasta 3 h), vista simple | **Retirada de la App Store** en varios países (comprobaciones nov/dic-2026, según [Cadence](https://www.cadencehealth.app/blog/round-health-alternative)); lección: los datos deben poder exportarse siempre |

### 1.2 Open source y privacidad (referencia clave para MedicalClock)

| App | Funciones diferenciales | Notas |
|---|---|---|
| **MedTimer** (Android) | Pautas por horas fijas, **intervalo continuo**, **intervalo con ventana diaria** (p. ej. cada 4 h entre 09:00 y 21:00), **recordatorios ligados a la siguiente toma** (hasta 23 h 59 min, incluso entre medicamentos distintos), **modo fin de semana**, **ciclos activo/pausa**, días de la semana / del mes, inicio y fin de período; **stock** con deducción por dosis, "Reponer ahora", **proyección de agotamiento**, aviso de stock bajo (configurable) y vencimiento; agregar fecha estimada de agotamiento al calendario; etiquetas y filtros; vistas tabla/calendario/gráfico; exportar CSV y respaldo JSON; posponer por ubicación (solo variante con Google Play Services) | Free, sin anuncios; variantes FOSS y full ([GitHub](https://github.com/Futsch1/medTimer), [F-Droid](https://f-droid.org/en/packages/com.futsch1.medtimer)) |
| **Dosezy** (Android, MIT) | **Recordatorios repetidos si no se confirma**; **posponer con gesto atrás** y silenciar con teclas de volumen; **duración del tono configurable** (30 s–5 min o bucle); **umbral "tarde" (1–3 h) y "omitida" (3–9 h)**; **saltar con motivo clínico** (indicación médica, reacción adversa, ayuno, enfermedad) sin penalizar racha; **deshacer 5 s**; stock con deducción y alertas; **generador de pedido de receta** (15/30/60/90 días) para compartir; calendario semanal/mensual; **adherencia 7/30/90 días y total**; **perfiles familiares** con stock y contactos médicos; **respaldo ZIP cifrado con restauración selectiva** (crear/fusionar/reemplazar); **informe PDF imprimible**; botón de emergencia regional + contactos por perfil; **escudo de confiabilidad de notificaciones** (diagnóstico de alarmas exactas, batería y canales); bordes de alto contraste; **intervalos de ingesta rodantes**, formas "sachet" y "scoop" | F-Droid 2.5.14 (dic-2026) ([Dosezy](https://f-droid.org/en/packages/com.saad2134.dosezy/)) |
| **Nexpill** (Android, GPL) | Enfoque cuidador: estado "vence en 8 min / atrasada 25 min / puede darse de nuevo a las 8:19"; **pautas de descenso por fecha o por número de dosis** (p. ej. cada 24 h × 5, luego cada 36 h); **corrección de hora conservando el registro original**; **quién administró cada dosis**; stock restante; **"Próximas" 12 h–7 días** con totales para **cargar el pastillero**; corregir tomas anticipadas con confirmación; resumen para el médico | GPL-3.0, sin internet ([Nexpill](https://f-droid.org/en/packages/com.superdavelab.nexpill/)) |
| **PillMate** (Android, GPL) | Pensada para **PRN**: registro en un toque, **widget de inicio**, **notificación de registro rápido**, reloj de 24 h, vista semanal, estadísticas con conclusiones; recordatorios opcionales; **fotos del medicamento y notas de voz cifradas**; bloqueo con huella/rostro; respaldo ZIP/CSV/PDF; **sin permiso de Internet** | F-Droid 2.1.0 ([PillMate](https://f-droid.org/packages/com.d4vram.pillmate/)) |
| **Flare Enough** (Android) | Enfermedad crónica: recordatorios exactos, **diario de síntomas con mapa corporal, notas y etiquetas**, **tracker de período opcional**, sección "Quietud" (temporizador de respiración y campana suave), estética calmada, **sin culpa ni rachas**, textos grandes, TalkBack completo, alto contraste | F-Droid 0.1.5, sin permiso de Internet ([Flare Enough](https://f-droid.org/en/packages/club.hiraeth.flareenough/)) |
| **Medic Log** (Android, GPL) | **Notas médicas** con archivos/imágenes y etiquetas, búsqueda, **múltiples perfiles** (mayores y familia), recordatorios, historial de tomas, **calendario de adherencia mensual**, **escaneo de código de barras con búsqueda opcional de nombre (NLM RxNorm, EE. UU.)** | F-Droid 2.6.0 (20-dic-2026) ([Medic Log](https://f-droid.org/en/packages/m.co.rh.id.a_medic_log/)) |

### 1.3 Inyecciones, GLP-1 y otras especializadas

- **Dose Track, Shotsy, MeAgain, Glapp, Glowise, JabTrack, ShotWise, Gilly, Phaze, Weekwell, Dosario, Nexdose, Shotline**: rotación de **sitios de inyección** con mapa corporal (10 zonas o sugerencia del siguiente sitio), **pauta de titulación** por pasos (Gilly la precarga; nosotros debe ingresarla el usuario como pauta de pasos), **suministro de pluma/vial con fecha de uso** y aviso de agotamiento, **efectos secundarios 0–10** (MeAgain), registro de comidas/peso y **gráfico estimado de niveles** (Dose Track, Shotsy, Glapp, Glowise, MeAgain), resultados de laboratorio con foto/PDF (Dose Track), registro desde pantalla de bloqueo (Phaze/Weekwell) ([comparativa Dose Track](https://dosetrack.app/best-glp-1-tracker-apps), [MeAgain](https://meagain.com/glp-1-tracker-app), [JabTrack](https://play.google.com/store/apps/details?id=com.jabtrack.app), [Gilly](https://trygilly.com/)).
- **Cadence / As Needed / DoseStream / LumaCare**: **PRN con espaciado mínimo y límite diario**, destacando que el límite "cada 24 h" es **ventana rodante de 24 h**, no día calendario; contador visible de la última dosis; "overdose warnings" (solo avisos definidos por el usuario, sin consejo clínico) ([Cadence PRN](https://www.cadencehealth.app/as-needed-medication-tracker), [LumaCare](https://lumacare.dk/features/medications), [DoseStream](https://dosestream.uk/)).
- **Medication Timer / Pillsner / Pillephant / DoseMate**: **widget de pantalla de bloqueo y notificación persistente** con temporizador PRN en Android 12+; widgets con Tomar/Posponer/Registrar; app Wear OS con dosis agrupadas por día y tres respuestas; aviso de recarga que proyecta según las dosis realmente tomadas y **alerta de vencimiento**; modo viaje experimental ([Medication Timer](https://medicationtimer.com/faq/mobile-only-widgets-how-do-lock-screen-timers-work-on-android), [Pillsner](https://play.google.com/store/apps/details?id=nl.hexmaster.pillsner), [DoseMate](https://genieeplus.com/dosemate)).
- **MedRemind / SnapRx / PillSnap / Pilora**: escaneo de etiqueta de receta o caja con OCR/IA (a veces en la nube), perfiles de mascotas, alertas de interacción; **son tendencia, pero chocan con el diseño local-first/sin IA de MedicalClock** (ver §4).

- **De la revisión 1**: RememRx (app completa de Apple Watch: confirmar dosis, registrar varias y recuperar dosis; historial completo como compra única) y RememDy (inventario y recarga gratis con cantidad actual, tamaño del envase, umbral de stock bajo y tres modos de cálculo) siguen como referencia de funciones que MedicalClock puede cubrir sin costo.

## 2. Lo que MedicalClock ya ofrece gratis

| Función que otras cobran o limitan | Estado en MedicalClock |
|---|---|
| Diagnósticos, tratamientos y medicamentos ilimitados | ✅ |
| Alarmas exactas + alarmas individuales sin tratamiento | ✅ |
| 3 tonos propios, vibración, bucle de sonido, pantalla completa con esfera 3D | ✅ |
| Posponer configurable (5/10/15 min), acciones desde notificación y reloj (notificaciones replicadas) | ✅ |
| Estadísticas total/7/30 días, racha, sellos, calendario de calor editable por día | ✅ |
| Resumen para el médico (compartir/copiar) | ✅ |
| Exportar JSON/CSV, compartir y **importar con confirmación** | ✅ |
| Sin cuentas, anuncios, rastreadores, suscripciones ni nube; `allowBackup=false` | ✅ |
| Informe PDF nativo, inventario/recarga, citas, perfiles, widget, informe con rango de fechas | ⏳ hoja de ruta |

## 3. Nuevos features detectados en esta pasada

Clasificados por área. La columna de prioridad se detalla en §4.

### 3.1 Motor de pautas (lo que más piden las apps maduras)
1. **Pauta por pasos (escalada / descenso / titulación)** definida por el usuario: cada paso con dosis, duración en días **o en número de dosis**, e intervalo; se muestra el paso actual y el próximo cambio. Solo se ingresa lo indicado por el profesional; la app nunca sugiere dosis. *(Nexpill, DoseAlert, Pilora, MyTherapy/Gilly).* — **P1**
2. **Varias tomas por día con etiquetas** (mañana / mediodía / tarde / noche / con el desayuno…) y **dosis distinta según el momento** (p. ej. 1 comprimido mañana y 2 en la noche). *(Dosecast, DoseAlert, Dosezy).* — **P1**
3. **Intervalos con ventana diaria**: cada N horas entre las 09:00 y las 21:00 para no despertar; y **intervalo flotante** que cuenta desde la última dosis confirmada. *(MedTimer, DoseAlert, Dosezy).* — **P1**
4. **Calendario de pauta ampliado**: cada X días, cada X semanas, mensual, días específicos de la semana, **ciclos activo/pausa** (N días sí / M días no), fecha de inicio futura y **fecha de término de curso** (antibióticos). *(MedTimer, DoseAlert, Dosecast).* — **P1**
5. **Recordatorios ligados**: "tomar B 30 min después de A" (hasta 23 h 59 min, incluso entre medicamentos distintos). *(MedTimer, DoseAlert).* — **P2**
6. **Modo fin de semana** (en días elegidos retrasar los recordatorios de madrugada hasta una hora de fin) y **pausa/vacaciones** con fecha de reanudación sin perder el historial. *(MedTimer, Medisafe, Dosecast).* — **P1**
7. **PRN / según necesidad**: sin horario fijo, con **intervalo mínimo entre dosis**, **límite máximo en 24 h rodantes o por día calendario**, temporizador hasta la próxima dosis permitida y contador visible; sin consejo médico ni bloqueo clínico, solo registro y aviso de los límites que configuró el usuario. *(Cadence, As Needed, DoseAlert, LumaCare, PillMate).* — **P2**

### 3.2 Tomas, registro y adherencia
8. **"Tomar todas" en un toque** cuando varias tomas coinciden a la misma hora (un solo recordatorio con checklist y un botón). *(DoseAlert, CareMint).* — **P1**
9. **Registrar tarde / antes y corregir la hora**: conserva el registro original y la hora corregida con auditoría; "considerada tarde" y "omitida" según umbrales configurables (p. ej. tarde desde 1–3 h y omitida desde 3–9 h). *(Dosezy, Nexpill, Dosecast, MedTimer).* — **P1**
10. **Saltar con motivo**: indicación médica, efectos adversos, ayuno, enfermedad, “no me lo tomé”, “no lo voy a tomar” u "otro"; los saltos justificados **no penalizan la racha** (se muestran aparte), con **deshacer inmediato (5 s)**. *(Dosezy, Nexpill).* — **P1**
11. **Quién administró la dosis** (yo, familiar, cuidador) y **notas por toma**. *(Nexpill, Medic Log).* — **P2** (se vuelve clave con perfiles).
12. **Aviso repetido de dosis sin confirmar**: repite a los 5 y 10 min, o "crítico" en bucle hasta que se atienda; **teclas de volumen** silencian y **gesto atrás** pospone en la pantalla de alarma. *(Caremint, Dosezy, DoseAlert).* — **P1**
13. **Recordatorio de respaldo** si el primer aviso no se atendió (además del posponer manual) y duración del tono configurable (30 s–5 min o bucle). *(Dosecast, Dosezy).* — **P1**

### 3.3 Inventario, receta y caducidad
14. **Stock con unidades y fracciones** (1 comprimido, 0,5; 2,5 mL; 1 sachet): deduce al confirmar, **no deduce si se salta**, "Reponer ahora" (suma cantidad configurable), **proyección de fecha de agotamiento**, aviso de stock bajo (una vez, cada dosis o diario) y aviso de vencimiento. *(MedTimer, RemMedy, Dosezy, PillMate).* — **P1**
15. **Consumo tras apertura**: fecha de apertura y vida útil tras abrir (gotas oftálmicas, insulina, jarabes) distinta de la caducidad de fábrica. *(buena práctica citada por MyTherapy/CareMint/Dose Track para uso tras abrir).* — **P2**
16. **Receta y farmacia**: nº de receta, repeticiones restantes, médico y farmacia con **llamar o escribir en un toque**, foto de la receta/caja; **generador de pedido de receta** para 15/30/60/90 días con texto listo para compartir por WhatsApp/correo y copiar. *(Dosecast, Dosezy, PillRem).* — **P1**
17. **Foto de la caja/medicamento** en la ficha y en la notificación/pantalla de alarma para reconocerlo de un vistazo (almacenamiento local, comprimida). *(PillRem, PillMate, Dosecast).* — **P1**
18. **"Cargar pastillero"**: vista "Próximas 12 h a 7 días" con totales por franja para preparar el organizador semanal; opción de imprimir/compartir. *(Nexpill).* — **P2**

### 3.4 Formas farmacéuticas e inyecciones
19. **Tipo de forma farmacéutica**: comprimido, cápsula, jarabe/líquido, gotas, inyección/pluma, inhalador, aerosol nasal, parche, crema/ungüento, sachet/scoop; cambia unidades y textos de dosis ("aplicar", "inhalar"). *(Dosecast, Dosezy, Meds-app/Criosoft).* — **P1**
20. **Rotador de sitios de inyección**: mapa corporal simple (abdomen, muslo, brazo, glúteo; 8–10 zonas), último sitio usado, sugerencia del siguiente y registro del sitio en cada dosis; historial de rotación. *(MyTherapy, Dose Track, Shotline, JabTrack, ShotWise, MeAgain, Gilly).* — **P1** (muy pedido por usuarios de GLP-1/insulina)
21. **Dosis multiunidad**: mostrar "1000 mg = 2 × comprimido de 500 mg" y permitir dosis parciales (media tableta) sin confundir mg con unidades. *(Meds-app/Criosoft, Pilora, PillMate).* — **P2**

### 3.5 Diario, mediciones y reportes
22. **Mediciones y síntomas**: peso, presión, glicemia, temperatura, etc. con fecha/hora y gráficos simples; **síntomas/efectos con intensidad 0–10, etiquetas, notas, fotos y mapa corporal** opcional; todo local y exportable. Nunca interpreta ni diagnostica. *(MyTherapy, EveryDose, ChronoPill, MeAgain, Flare Enough, Medic Log).* — **P2**
23. **Citas médicas y exámenes** con recordatorio (reutilizando el motor de alarmas), dirección/notas y adjuntos. *(MyTherapy, CuidarApp).* — **P2**
24. **Informe PDF nativo** (rango de fechas, resumen de adherencia, pautas activas, tomas, mediciones, síntomas, citas y notas), con gráficos simples y versión imprimible; **modo consulta** a pantalla completa con letra grande. *(MyTherapy, ChronoPill, EveryDose, Dosezy, PillMate).* — **P1**
25. **Resumen semanal/mensual e ideas de patrones** (p. ej. "tus olvidos se concentran en la franja noche"), sin juicios ni predicciones; ocultable si abruma. *(ChronoPill, Dosezy, PillMate).* — **P2**
26. **Respaldo ZIP con fotos**, exportar CSV/PDF y **restauración selectiva** (crear nuevo, fusionar, reemplazar) + **respaldo local automático rotativo** (p. ej. últimos 5 JSON cifrados en almacenamiento privado) para recuperarse de errores o actualizaciones. *(Dosezy, PillMate, ChronoPill "recuperar lista anterior").* — **P1**
27. **Importar/exportar datos portables**: CSV genérico de medicamentos/pautas además del JSON completo y `.ics` para calendario (citas, recetas, vacaciones). *(ChronoPill, MedTimer, Dosezy).* — **P2**

### 3.6 Recordatorios, plataforma y confiabilidad
28. **Widgets de pantalla de inicio**: próxima toma + acciones "Tomar" / "Posponer" y lista compacta del día (RemoteViews, sin dependencias); **notificación persistente opcional** con cuenta regresiva (útil para PRN); **Quick Settings tile** ("Próxima toma"); **notificación de registro rápido**; Wear OS tile/complicación como extra opcional. *(PillMate, Medication Timer, Pillsner, DoseAlert).* — **P1** (widget/QS); Wear OS → P3
29. **Modo viaje / zona horaria**: al cambiar de zona, elegir **mantener la hora local** (08:00 sigue a las 08:00) o **mantener el momento original** (cada 24 h reales/intervalo); aviso de cambio de hora / DST; modo vacaciones. *(ChronoPill, Medisafe, Dosecast, Medication Timer, myHealthPal).* — **P1**
30. **Escudo de confiabilidad**: diagnóstico paso a paso (permiso de alarmas exactas, optimización de batería, notificaciones, canal, ventanas emergentes en segundo plano/autostart según fabricante) y **alarma de prueba en 1 minuto**. *(Dosezy; MedicalClock ya tiene piezas en Ajustes y README).* — **P1**
31. **Horas de silencio** (p. ej. no repetir avisos entre 23:00 y 07:00, posponiendo a la mañana) y **posponer en grupo** varias dosis atrasadas. *(Dosecast, Pilora).* — **P2**
32. **Modo ayuno informativo**: mostrar ventana de ayuno definida por el usuario (p. ej. Ramadán, Yom Kipur, ayuno intermitente) junto a las tomas; **nunca mover recordatorios automáticamente**. *(ChronoPill).* — **P3**

### 3.7 Accesibilidad, cuidado y emergencias
33. **Modo simplificado / adulto mayor**: letra grande, botones amplios, alto contraste, bordes marcados, TalkBack completo y vista "Solo hoy" con una acción principal; **modo discreto** configurable en notificaciones (MedicalClock ya usa título genérico). *(Dosezy, Flare Enough, DoseAlert, PillRem).* — **P2**
34. **Perfiles locales** (familia, dependientes, mascotas) con lista, pauta, stock, historial y contactos médicos separados, cambio en un toque; **quién administró** cada dosis. *(Dosezy, ChronoPill, EveryDose, Medic Log, PillRem, Dosecast, MedRemind).* — **P2**
35. **Tarjeta de emergencia / contactos SOS**: contactos por perfil, alergias/condiciones y números de emergencia locales (Chile: 131 SAMU, 132 Bomberos, 133 Carabineros) con llamada en un toque; solo visible si el usuario lo activa. *(Dosezy).* — **P2**
36. **Ficha para farmacia**: tarjeta con principio activo, dosis indicada y texto "mostrar al farmacéutico; no sustituir sin indicación"; en español y con enlace a la ficha oficial. *(ChronoPill INN card; MedicalClock ya tiene CIMA/openFDA).* — **P3**
37. **Etiquetas y búsqueda** de medicamentos/tratamientos, archivos e imágenes adjuntas a notas médicas. *(MedTimer, Medic Log).* — **P2**
38. **Ocultar rachas/sellos y tono sin culpa**: opción de desactivar la gamificación para quien se siente presionado por las rachas. *(Flare Enough).* — **P2** (muy barato de implementar)

### 3.8 Seguridad y datos
39. **Bloqueo de app con PIN/biometría** (BiometricPrompt del sistema) y **respaldo cifrado con contraseña** (PBKDF2 + AES-GCM, sin dependencias). *(PillMate, ChronoPill, Dosezy).* — **P2**
40. **Escaneo de códigos/caja 100 % en el dispositivo** (QR/Data Matrix/EAN + foto de caja) con base local: útil, pero suma cámara y peso/permisos; se evalúa para P3 solo con librería liviana y sin nube. *(ChronoPill, Medic Log).* — **P3**
41. **Health Connect (Personal Health Records / FHIR MedicationRequest-MedicationStatement)**: posible integración opt-in futura, pero requiere permisos de datos médicos y no está en el Android 12 base; explorar sin prisa. — **P3**

## 4. Hoja de ruta revisada (P1 / P2 / P3)

### P1 — Próxima iteración (alto valor, local-first, sin dependencias nuevas)
1. **Motor de pautas v2**: múltiples tomas por día con etiquetas, días específicos, cada X días/semanas, intervalos con ventana diaria / flotantes, ciclos activo-pausa, fecha fin de curso y **pautas por pasos** (días o número de dosis). Migración SQLite v4 con una tabla `schedule_plans`/`plan_steps` o columnas nuevas en `alarms`; las alarmas actuales (cada N horas desde primera toma) siguen funcionando sin cambios.
2. **Tomas agrupadas + repetición de avisos**: notificación única con checklist y "Tomar todas"; si no se confirma, repetir a los 5/10 min; teclas de volumen y gesto atrás; duración de tono.
3. **Registro honesto**: registrar tarde/antes, corregir hora con auditoría, saltar con motivo sin penalizar racha, deshacer 5 s, umbrales de tarde/omitida y "quién administró".
4. **Inventario, receta y pedido**: stock con fracciones/unidades, "Reponer ahora", proyección de agotamiento, alertas de stock y caducidad, nº de receta/repeticiones, médico/farmacia con llamar/escribir, generador de pedido 15/30/60/90 días y foto de caja.
5. **Formas farmacéuticas + rotador de inyecciones** (mapa corporal simple con último sitio y sugerencia).
6. **Informe PDF nativo** + CSV/ZIP con fotos + **restauración selectiva** y respaldo local automático rotativo.
7. **Widgets** (próxima toma / tomar / posponer) + Quick Settings tile + notificación persistente opcional.
8. **Modo viaje/zona horaria** y **escudo de confiabilidad** con alarma de prueba.
9. **Opciones de bienestar**: ocultar rachas/sellos y diseño "sin culpa".

### P2 — Siguiente
- **Perfiles locales** (familia/mascotas) y modo cuidador local (cambio rápido, resumen por perfil).
- **Diario de mediciones y síntomas** (intensidad, etiquetas, notas, fotos, mapa corporal), **citas médicas** con alarma y **resumen semanal/patrones**.
- **PRN** con límites/intervalos rodantes definidos por el usuario y temporizador visible.
- **Recordatorios ligados** ("tomar B 30 min después de A"), **horas de silencio**, posponer en grupo y **modo fin de semana/pausa** ampliados.
- **Accesibilidad**: modo adulto mayor, alto contraste, TalkBack completo, vista "Solo hoy".
- **Seguridad**: PIN/biometría, backups cifrados con contraseña, **modo discreto** de notificaciones.
- **Citas/recetas/agenda**: exportar `.ics`, "cargar pastillero", adjuntos y etiquetas.
- **Consumo tras apertura**, dosis multiunidad y tarjeta de emergencia con contactos médicos/SOS.
- **Inglés** (`values-en`) y textos claros; más idiomas si hay voluntarios.
- **Wear OS tile/complicación** opcional (solo si se acepta una variante con Play Services o se mantiene el puente por notificación).

### P3 — Evaluar / nicho
- **Modo ayuno informativo** (ventana definida por el usuario; nunca reprograma solo).
- **Escaneo local de cajas/códigos** (QR/Data Matrix/EAN + OCR) sin nube, solo si el APK no crece más de ~1–2 MB y funciona en equipos lentos.
- **Notas de voz cifradas** por toma/síntoma.
- **Ficha para farmacia** bilingüe / principio activo local.
- **Health Connect / FHIR** como exportación opt-in.
- **Recordatorio por ubicación** (llegar a casa): requiere Google Play Services; no encaja con la variante FOSS.

### No hacer (por diseño, privacidad o riesgo regulatorio)
- **Estimación de niveles plasmáticos / gráficos de vida media** (GLP-1, etc.): se acerca a cálculo clínico y los datos de entrada son aproximados; evitarlo.
- **Calculadora de reconstitución de péptidos / ajuste de dosis / recomendaciones de titulación automática**: riesgo SaMD y de daño; la app solo guarda la pauta que el usuario copia de su profesional.
- **Chequeador de interacciones medicamentosas** y alertas clínicas automáticas: requiere registro sanitario y datos validados (el previo se mantiene).
- **Escaneo con IA en la nube / OCR que suba fotos**: contradice local-first y privacidad.
- **Aviso remoto a cuidadores / sincronización en la nube / multidispositivo**: requiere servidor y convierte datos sensibles en datos en tránsito; alternativa local: exportar/compartir informe o "resumen de hoy".
- **Contador de calorías/comidas o registro de entrenamientos**: fuera de alcance (MedicalClock es tratamiento, no bienestar general).
- **Suscripciones, anuncios, rastreadores, Medfriend en la nube**: nunca.

## 5. Fuentes consultadas (23-dic-2026)

- Medisafe: [Medisafe pasa a ser totalmente pagada fuera de EE. UU.](https://help-center.medisafe.com/en/articles/13052285-medisafe-is-now-a-fully-paid-app-for-users-outside-the-u-s); [Medfriend](https://help-center.medisafe.com/en/articles/8097801-what-is-a-medfriend-and-how-does-the-feature-work); [recordatorio de recarga](https://help-center.medisafe.com/en/articles/8103161-can-i-get-reminded-when-it-is-time-to-refill-my-med); [Google Play](https://play.google.com/store/apps/details?id=com.medisafe.android.client).
- MyTherapy: [sitio y funciones](https://www.mytherapyapp.com/); [inyecciones para pérdida de peso](https://www.mytherapyapp.com/app-weight-loss-injections); [Google Play](https://play.google.com/store/apps/details?id=eu.smartpatient.mytherapy).
- ChronoPill: [funciones](https://chronopill.com/); [novedades](https://chronopill.com/whats-new.html); [zonas horarias](https://chronopill.com/medication-time-zones.html); [familia y cuidadores](https://chronopill.com/family-medication-reminders.html).
- EveryDose: [funciones](https://www.everydose.ai/app/features); [EveryDose Plus](https://www.everydose.ai/app/plus); [Google Play](https://play.google.com/store/apps/details?id=com.groovehealthrx.groovehealth).
- Dosecast: [features](https://dosecast.com/features); [ediciones](https://www.montunosoftware.com/dosecast_editions/).
- Caremint: [sitio](https://caremint.app/).
- Pilora: [app](https://pilora.app/app/pill-reminder).
- DoseAlert: [sitio](https://dosealert.app/); [tipos de pauta](https://dosealert.app/help/schedules).
- PillRem: [sitio](https://www.pillremapp.com/).
- Round Health retirada: [Cadence (dic-2026)](https://www.cadencehealth.app/blog/round-health-alternative).
- Open source: [MedTimer GitHub](https://github.com/Futsch1/medTimer), [tipos de recordatorio](https://github.com/Futsch1/medTimer/blob/main/docs/help/reminder-types.md), [stock](https://github.com/Futsch1/medTimer/blob/main/docs/help/stock-handling.md), [programación](https://github.com/Futsch1/medTimer/blob/main/docs/help/scheduling-reminders.md); [Dosezy](https://f-droid.org/en/packages/com.saad2134.dosezy/); [Nexpill](https://f-droid.org/en/packages/com.superdavelab.nexpill/); [PillMate](https://f-droid.org/packages/com.d4vram.pillmate/); [Flare Enough](https://f-droid.org/en/packages/club.hiraeth.flareenough/); [Medic Log](https://f-droid.org/en/packages/m.co.rh.id.a_medic_log/).
- GLP-1 / inyecciones: [Dose Track comparativa 2026](https://dosetrack.app/best-glp-1-tracker-apps); [MeAgain](https://meagain.com/glp-1-tracker-app); [JabTrack](https://play.google.com/store/apps/details?id=com.jabtrack.app); [ShotWise](https://www.getshotwise.com/); [Gilly](https://trygilly.com/); [Phaze](https://phaze.fit/injection-tracker).
- PRN y plataforma: [Cadence PRN](https://www.cadencehealth.app/as-needed-medication-tracker); [LumaCare](https://lumacare.dk/features/medications); [DoseStream](https://dosestream.uk/); [Medication Timer widgets Android 12+](https://medicationtimer.com/faq/mobile-only-widgets-how-do-lock-screen-timers-work-on-android); [Pillsner Wear OS](https://play.google.com/store/apps/details?id=nl.hexmaster.pillsner); [DoseMate](https://genieeplus.com/dosemate).
- Android: [Health Connect — Medical Records data format](https://developer.android.com/health-and-fitness/guides/personal-health-records/data-format).