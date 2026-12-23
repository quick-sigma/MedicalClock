# MedicalClock — encuadre legal, fuentes y privacidad

> Este documento es una investigación técnica y de producto; no es asesoría legal profesional. Fecha de revisión: diciembre de 2026.

## 1. MedicalClock no es un dispositivo médico (Chile)

El Instituto de Salud Pública de Chile (ISP) define software considerado dispositivo médico (**SaMD**) como el software destinado a uno o más fines médicos sin ser parte de un dispositivo con hardware, y ha publicado material sobre la incorporación de los dispositivos médicos —incluido el software— al Régimen de Control Sanitario mediante el **Decreto N.º 25/2026**, con registro sanitario obligatorio a partir de 2029.

- ISP, *Guía Técnica sobre Dispositivos Médicos Frontera* (2022): https://www.ispch.cl/wp-content/uploads/2022/10/GTDMFronteraV02-04102022B-1.pdf
- ISP, *Material informativo para facilitar implementación del Decreto 25/2026*: https://www.ispch.gob.cl/noticia/isp-publica-material-informativo-para-facilitar-implementacion-del-decreto-25-2026-que-incorpora-dispositivos-medicos-dm-al-regimen-de-control-sanitario
- ISP, *Desafíos de regular softwares como dispositivos médicos en Chile*: https://www.ispch.gob.cl/noticia/isp-participa-en-encuentro-sobre-desafios-de-regular-softwares-como-dispositivos-medicos-en-chile/

**Decisión de producto para mantenerlo fuera del ámbito de dispositivo médico y evitar publicidad engañosa:**

- MedicalClock se presenta como **“central de tratamiento”, registro personal y recordatorio local**. No diagnostica, no prescribe, no sugiere dosis, no recomienda iniciar/suspender medicamentos, no interpreta síntomas, no calcula interacciones y no reemplaza a un profesional de salud.
- Los textos de la app y este repositorio usan una declaración de uso previsto coherente: “Registro personal y recordatorio local. No es dispositivo médico ni reemplaza indicación profesional.”
- No se afirma que la app sea un “instrumento médico” ni se usa para decisiones clínicas. Si en el futuro se quisiera convertir en dispositivo médico SaMD (p. ej. recomendaciones terapéuticas), correspondería evaluación de riesgo, sistema de calidad, registro sanitario ISP y cumplimiento de las obligaciones de SaMD/software.
- **Las alarmas pueden fallar o retrasarse** por permisos, modo de ahorro de batería, políticas del fabricante (MIUI y similares) o fallas del sistema; la app lo advierte y muestra accesos directos a los ajustes. No debe usarse como único mecanismo para medicamentos críticos o de vida o muerte.
- El resumen para el médico es **autoreportado**, generado desde el teléfono: “Documento de apoyo para la consulta; no es un registro clínico oficial”.

## 2. Información de medicamentos “sin efectos secundarios”: cómo hacerlo legal y ético

La petición era extraer información del medicamento **sin efectos secundarios para evitar el sesgo** (nocebo). Omitir la información de seguridad sin más sería engañoso y riesgoso; la forma correcta es:

1. **Mostrar solo una ficha factual de referencia**: principio activo, presentación/dosis, forma farmacéutica, vía, laboratorio y registro; sin afirmaciones de eficacia, comparaciones ni promesas.
2. **No listar efectos secundarios en la ficha** (para no sesgar ni asustar), pero **siempre**:
   - una nota visible: “Información de referencia sin efectos secundarios. Los efectos adversos y precauciones están en el prospecto oficial”, y
   - un **enlace directo al prospecto/ficha técnica oficial** (CIMA para España, DailyMed para EE. UU.) donde está toda la información de seguridad.
3. **Atribuir la fuente y su licencia** (ver abajo), con fecha de consulta y enlace; permitir **editar** todos los campos.
4. **No adaptar dosis ni sustituir** el prospecto o la indicación médica; los campos de notas son del usuario.
5. Si la fuente no está disponible, se ofrece el resumen de Wikipedia **filtrando** oraciones con “efectos secundarios”, “efectos adversos”, “contraindicaciones”, “interacciones”, etc., y se marca como resumen de referencia; nunca se presenta como prospecto.

## 3. Fuentes de datos y licencias/condiciones

| Fuente | Uso en la app | Condiciones observadas | Enlaces |
|---|---|---|---|
| **Wikipedia en español** | Descripción de diagnósticos; respaldo de resumen de medicamentos con filtro de seguridad | Texto bajo **CC BY-SA 4.0**: se atribuye “Wikipedia en español (CC BY-SA 4.0)” y se enlaza al artículo. API con User-Agent identificable; se envía solo el término. | https://es.wikipedia.org/ · https://wikimediafoundation.org/policies/ |
| **CIMA · AEMPS** (España) | Búsqueda de medicamentos y ficha de referencia | La AEMPS publica **datos abiertos** reutilizables con el requisito de **atribución de la fuente**; la ficha incluye “CIMA · AEMPS (datos abiertos)” y enlace a la ficha pública. Se enlaza al prospecto oficial alojado en CIMA. | https://sede.aemps.gob.es/datos-abiertos/ · https://cima.aemps.es/cima/publico/nomenclator.html |
| **openFDA · FDA** (EE. UU.) | Respaldo cuando CIMA no responde o no hay coincidencia | API pública de datos abiertos del Gobierno de EE. UU. (dominio público); se atribuye “openFDA · FDA EE. UU.” y se enlaza a DailyMed. Se extraen solo principio activo, fortalezas y laboratorio; nunca textos de reacciones adversas. | https://open.fda.gov/apis/drug/label/ · https://dailymed.nlm.nih.gov/ |

Notas:
- CIMA es un registro de **España**; openFDA de **EE. UU.** Un medicamento puede no existir en esos registros o tener otro nombre/presentación en Chile. La app lo advierte en el onboarding y en `docs/README`: “puede no coincidir con tu país; revisa el prospecto oficial y consulta a tu médico o farmacéutico”.
- No se raspan sitios con prohibición de scraping ni se usan APIs con clave.
- No se envían datos de salud del usuario más allá del término escrito en la búsqueda (sin identificadores, sin historial, sin email).
- Las insignias, nombres de terceros y marcas pertenecen a sus dueños; MedicalClock no está afiliada a Wikipedia, AEMPS ni FDA.

## 4. Privacidad y protección de datos

- **Diseño local-first**: diagnósticos, tratamientos, alarmas y tomas se guardan en SQLite dentro del sandbox de la app. No hay backend propio, cuentas, analítica, publicidad, crash reporting ni rastreadores.
- **Ley 19.628** (vigente) y **Ley 21.719** de protección de datos personales (promulgada en 2024 y, según fuentes a diciembre de 2026, su entrada en vigencia general fue postergada al **15 de octubre de 2027** por la Ley 21.855): los datos de salud son **datos sensibles**. MedicalClock evita el tratamiento por parte del desarrollador: no hay servidor que reciba la información; el usuario es quien conserva y exporta sus datos.
- **Respaldo del sistema desactivado**: `allowBackup=false` y reglas `dataExtractionRules`/`backup_rules` que excluyen todo, para que el sistema no copie la base de salud a la nube de Google sin que el usuario lo decida. Las copias son **manuales** y bajo acción explícita (JSON/CSV).
- **Permisos mínimos** y explicados en README; `INTERNET` solo para búsquedas puntuales bajo acción del usuario.
- **Derechos del titular**: acceso, rectificación, supresión y portabilidad se ejercen directamente en la app (editar/borrar + exportar JSON/CSV). Borrar un diagnóstico/tratamiento elimina sus alarmas y registros (con confirmación).
- **Compartir**: el resumen para el médico y el respaldo se comparten solo si el usuario pulsa compartir; el sistema muestra el selector.
- Los respaldos exportados y el CSV pueden contener datos sensibles: el usuario decide dónde guardarlos.

Fuentes:
- Ley 21.719 (BCN): https://www.bcn.cl/leychile/navegar?idNorma=1209272
- Nota sobre postergación de vigencia (Ley 21.855) — fuente secundaria a dic-2026: https://ia.saludix.cl/guias/ley-21719-centros-de-salud

## 5. Límites honestos y responsabilidades del usuario

- Las alarmas dependen de Android y del fabricante; en MIUI hay que permitir notificaciones, alarmas exactas, ventanas emergentes en segundo plano y quitar la optimización de batería.
- La adherencia se calcula con las alarmas existentes: si una alarma se crea después de su hora de inicio, las tomas anteriores a su creación no se cuentan como esperadas. Si la alarma se elimina, su historial queda congelado.
- Un día sin registro cuenta como “sin registro” para estadísticas; el usuario puede marcar tomada/saltada o quitar el registro desde el calendario.
- La información de referencia puede estar incompleta o desactualizada; siempre prevalecen el prospecto oficial y el criterio de un profesional de salud.