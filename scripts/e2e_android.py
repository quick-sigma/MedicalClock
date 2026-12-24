#!/usr/bin/env python3
"""Prueba E2E de MedicalClock (build DEBUG) con ADB + UI Automator (estilo Appium, sin servidor).

- Solo actúa sobre el paquete DEBUG (*.debug) para no tocar jamás los datos de la app personal.
- Limpia los datos de la app debug al inicio (pm clear), recorre flujos reales de la interfaz,
  verifica la base SQLite resultante con el helper `run-as` (solo posible en debug) y comprueba
  el PDF del informe médico y las copias automáticas.
Uso: python3 scripts/e2e_android.py [--shots CARPETA]
Requisitos: adb en PATH o variable ADB; dispositivo desbloqueado con la app debug instalada.
"""
import os, re, sys, time, html, sqlite3, subprocess, tempfile, argparse

PKG = "com.quicksigma.medicalclock.debug"
ADB = os.environ.get("ADB", "adb")
SHOTS = None
step_no = 0


def sh(*args, timeout=25, binary=False):
    p = subprocess.run([ADB] + list(args), capture_output=True, timeout=timeout)
    if binary:
        return p.stdout
    return p.stdout.decode("utf-8", errors="replace") + p.stderr.decode("utf-8", errors="replace")


def log(msg):
    print(msg, flush=True)


def ok(name, cond, detail=""):
    global step_no
    step_no += 1
    if cond:
        log(f"  [PASS {step_no:02d}] {name}")
    else:
        log(f"  [FAIL {step_no:02d}] {name} {detail}")
        shot("FAIL")
        sys.exit(1)


def shot(name):
    if not SHOTS:
        return
    os.makedirs(SHOTS, exist_ok=True)
    data = subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout
    path = os.path.join(SHOTS, f"{step_no:02d}-{name}.png")
    open(path, "wb").write(data)


def dump_raw():
    try:
        sh("shell", "uiautomator", "dump", "/sdcard/ui.xml", timeout=15)
        s = sh("exec-out", "cat", "/sdcard/ui.xml", timeout=15)
    except Exception:
        return []
    nodes = []
    for m in re.finditer(r"<node[^>]*>", s):
        tag = m.group(0)

        def g(k):
            mm = re.search(k + r'="([^"]*)"', tag)
            return html.unescape(mm.group(1)) if mm else ""

        b = re.findall(r"-?\d+", g("bounds"))
        if len(b) != 4:
            continue
        bounds = [int(x) for x in b]
        if bounds[2] <= bounds[0] or bounds[3] <= bounds[1]:
            continue
        nodes.append({
            "text": g("text"), "rid": g("resource-id").split("/")[-1],
            "desc": g("content-desc"), "bounds": bounds,
            "cls": g("class"),
        })
    return nodes


def find(text=None, rid=None, contains=False, desc=None, nodes=None):
    every = nodes if nodes is not None else dump_raw()
    for n in every:
        if rid is not None and n["rid"] == rid:
            return n
        if text is not None:
            if contains and text.lower() in n["text"].lower():
                return n
            if not contains and n["text"] == text:
                return n
        if desc is not None and desc.lower() in n["desc"].lower():
            return n
    return None


def wait_for(text=None, rid=None, contains=False, desc=None, timeout=12.0):
    end = time.time() + timeout
    while time.time() < end:
        n = find(text=text, rid=rid, contains=contains, desc=desc)
        if n:
            return n
        time.sleep(0.4)
    return None


def tap(n, wait=0.9):
    b = n["bounds"]
    sh("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(wait)


def tap_text(text, exact=True, timeout=8.0, wait=0.9):
    n = wait_for(text=text, contains=not exact, timeout=timeout)
    ok(f"veo «{text}»", n is not None)
    tap(n, wait)
    return n


def tap_rid(rid, timeout=8.0, wait=0.9):
    n = wait_for(rid=rid, timeout=timeout)
    ok(f"veo control {rid}", n is not None)
    tap(n, wait)
    return n


def tap_desc(desc, timeout=8.0, wait=0.9):
    n = wait_for(desc=desc, timeout=timeout)
    ok(f"veo descripción «{desc}»", n is not None)
    tap(n, wait)
    return n


def swipe_up(times=1):
    for _ in range(times):
        sh("shell", "input", "swipe", "360", "1200", "360", "480", "240")
        time.sleep(0.5)


def swipe_down(times=1):
    for _ in range(times):
        sh("shell", "input", "swipe", "360", "520", "360", "1250", "240")
        time.sleep(0.5)


def scroll_to_rid(rid, max_swipes=7):
    for i in range(max_swipes + 1):
        n = find(rid=rid)
        if n and 120 < (n["bounds"][1] + n["bounds"][3]) // 2 < 1400:
            return n
        swipe_up()
    return find(rid=rid)


def scroll_to_text(text, contains=False, max_swipes=7):
    for i in range(max_swipes + 1):
        n = find(text=text, contains=contains)
        if n and 120 < (n["bounds"][1] + n["bounds"][3]) // 2 < 1400:
            return n
        swipe_up()
    return find(text=text, contains=contains)


def hide_keyboard():
    sh("shell", "input", "keyevent", "4")
    time.sleep(0.6)


def set_field(rid, value, clear=True, scroll=True):
    n = scroll_to_rid(rid) if scroll else wait_for(rid=rid)
    ok(f"campo {rid} visible", n is not None)
    tap(n, 0.5)
    if clear:
        sh("shell", "input", "keyevent", "KEYCODE_MOVE_END")
        sh("shell", "input", "keyevent", "--longpress", "KEYCODE_DEL") if False else None
        for _ in range(45):
            sh("shell", "input", "keyevent", "KEYCODE_DEL")
    sh("shell", "input", "text", value.replace(" ", "%s"))
    time.sleep(0.5)


def focus_package():
    out = sh("shell", "dumpsys", "window")
    m = re.search(r"mCurrentFocus=Window\{[^}]*\s+([\w\.]+)/", out)
    return m.group(1) if m else ""


def pull_db():
    raw = sh("exec-out", "run-as", PKG, "cat", "databases/medicalclock.db", binary=True)
    tmp = tempfile.NamedTemporaryFile(delete=False, suffix=".db")
    tmp.write(raw)
    tmp.close()
    return tmp.name, raw


def query(sql, args=()):
    path, raw = pull_db()
    con = sqlite3.connect(path)
    try:
        return con.execute(sql, args).fetchall()
    finally:
        con.close()
        os.unlink(path)


def push_db(path):
    sh("shell", "am", "force-stop", PKG)
    sh("push", path, "/data/local/tmp/e2e_mc.db")
    sh("shell", f"run-as {PKG} sh -c 'cat /data/local/tmp/e2e_mc.db > databases/medicalclock.db; rm -f databases/medicalclock.db-journal databases/medicalclock.db-wal databases/medicalclock.db-shm'")
    sh("shell", "rm", "-f", "/data/local/tmp/e2e_mc.db")


def find_below(label, below_text):
    nodes = dump_raw()
    header = None
    for n in nodes:
        if below_text.lower() in n["text"].lower():
            header = n
            break
    if not header:
        return None
    hy = header["bounds"][1]
    candidates = [n for n in nodes if n["text"] == label and n["bounds"][1] > hy and (n["bounds"][1] + n["bounds"][3]) // 2 < 1400]
    return min(candidates, key=lambda n: n["bounds"][1]) if candidates else None


def start_main(tab=None):
    args = ["shell", "am", "start", "-n", f"{PKG}/com.quicksigma.medicalclock.ui.MainActivity"]
    if tab:
        args += ["--es", "tab", tab]
    sh(*args)
    time.sleep(1.6)


def main():
    global SHOTS
    ap = argparse.ArgumentParser()
    ap.add_argument("--shots", default=None)
    args = ap.parse_args()
    SHOTS = args.shots

    if not PKG.endswith(".debug"):
        raise SystemExit("Por seguridad, este script solo funciona con el paquete DEBUG (*.debug).")
    if "device" not in sh("devices"):
        raise SystemExit("No hay dispositivo ADB conectado.")

    log("== Preparando app DEBUG (solo se limpian datos de la app debug) ==")
    sh("shell", "svc", "power", "stayon", "true")
    sh("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    out = sh("shell", "pm", "clear", PKG)
    ok("pm clear solo sobre la app debug", "Success" in out, out)
    start_main()

    log("== 1. Bienvenida (5 pasos) ==")
    ok("arranca en el paso 1 de la bienvenida", wait_for(text="PASO 1 DE 5", contains=True, timeout=10) is not None)
    tap_text("SALTAR")
    tap_text("EMPEZAR")
    ok("llega a Inicio", wait_for(text="Tu central", timeout=10) is not None)

    log("== 2. Diagnóstico y medicamento ==")
    tap_text("NUEVO DIAGNÓSTICO")
    ok("abre editor de diagnóstico", wait_for(text="Nuevo diagnóstico", timeout=8) is not None)
    set_field("etName", "Hipertension")
    hide_keyboard()
    save = scroll_to_rid("btnSave")
    ok("botón guardar diagnóstico visible", save is not None)
    tap(save, 1.8)
    card = wait_for(text="Hipertension", timeout=8)
    ok("diagnóstico creado en Inicio", card is not None)
    tap(card, 1.6)
    add_t = scroll_to_text("AGREGAR TRATAMIENTO")
    ok("detalle del diagnóstico con botón agregar tratamiento", add_t is not None)
    tap(add_t, 1.0)
    tap_text("Medicamento")
    ok("abre editor de medicamento", wait_for(text="Nuevo medicamento", timeout=8) is not None)
    set_field("etTitle", "Losartan 50 mg")
    hide_keyboard()
    set_field("etActive", "losartan")
    hide_keyboard()
    set_field("etPresentation", "50 mg")
    hide_keyboard()
    save = scroll_to_rid("btnSave")
    ok("botón guardar tratamiento visible", save is not None)
    tap(save, 1.8)
    ok("detalle del tratamiento con el nombre", wait_for(text="Losartan 50 mg", timeout=8) is not None)

    log("== 3. Alarma avanzada (horas fijas, dos horarios) ==")
    add = scroll_to_text("+ AGREGAR ALARMA")
    ok("botón agregar alarma visible", add is not None)
    tap(add, 1.6)
    ok("abre editor de alarma", wait_for(text="Nueva alarma del tratamiento", timeout=8) is not None)
    tap_text("Horas fijas")
    ok("sección de horarios visible", wait_for(text="HORARIOS DEL DÍA", timeout=4) is not None)
    tap_text("＋ AGREGAR HORARIO", wait=0.8)
    save = scroll_to_rid("btnSave")
    ok("botón guardar alarma visible", save is not None)
    tap(save, 1.8)
    ok("vuelve al detalle con la alarma", wait_for(text="08:00 · 16:00", contains=True, timeout=8) is not None)
    row = query("SELECT schedule_type, times_json, start_minute, form FROM alarms ORDER BY id DESC LIMIT 1")
    ok("alarma guardada como horas fijas con 2 horarios", row and row[0][0] == "times" and "480" in row[0][1] and "960" in row[0][1], str(row))

    log("== 4. Inventario y receta ==")
    edit_inv = scroll_to_rid("btnInventoryEdit")
    ok("enlace editar inventario visible", edit_inv is not None)
    tap(edit_inv, 1.6)
    ok("abre pantalla de inventario", wait_for(text="INVENTARIO Y RECETA", timeout=8) is not None)
    set_field("etUnit", "comprimidos")
    hide_keyboard()
    set_field("etQuantity", "30")
    hide_keyboard()
    set_field("etLowThreshold", "10")
    hide_keyboard()
    set_field("etRx", "RX-123")
    hide_keyboard()
    save = scroll_to_rid("btnSave")
    ok("botón guardar inventario visible", save is not None)
    tap(save, 1.8)
    inv = query("SELECT quantity, low_threshold, rx_number, unit FROM inventory LIMIT 1")
    ok("inventario persistido", inv and inv[0][0] == 30.0 and inv[0][1] == 10.0 and inv[0][2] == "RX-123", str(inv))
    ok("detalle muestra el inventario", scroll_to_text("comprimidos", contains=True, max_swipes=4) is not None)

    log("== 5. Inicio: próxima toma, tomar (con stock) y deshacer ==")
    # Fixture: dejar una sola toma de hoy ya pasada (hace 10 min) para probar la UI de hoy.
    import datetime
    now = datetime.datetime.now()
    past = now - datetime.timedelta(minutes=10)
    minute = past.hour * 60 + past.minute
    path, raw = pull_db()
    con = sqlite3.connect(path)
    con.execute("UPDATE alarms SET times_json=?, start_minute=?, created_at=?, schedule_type='times' WHERE id=(SELECT MAX(id) FROM alarms)",
                (f"{minute},,1 comprimido", minute, int(now.replace(hour=0, minute=0, second=0, microsecond=0).timestamp() * 1000)))
    con.commit(); con.close()
    push_db(path); os.unlink(path)
    start_main("data")  # abre en Datos
    tap_desc("Tratamientos")
    ok("Inicio muestra la toma programada", wait_for(text="Losartan 50 mg", timeout=8) is not None)
    quick = wait_for(text="MARCAR TOMADA (TARDE)", timeout=8)
    ok("botón marcar tomada (tarde) visible", quick is not None)
    tap(quick, 1.2)
    ok("barra de deshacer visible", wait_for(text="DESHACER", contains=True, timeout=5) is not None)
    logs = query("SELECT action, reason, by_whom FROM dose_log ORDER BY scheduled_at DESC LIMIT 1")
    ok("toma registrada como tomada", logs and logs[0][0] == "taken", str(logs))
    stock = query("SELECT quantity FROM inventory LIMIT 1")[0][0]
    ok("stock descontado (30 → 29)", stock == 29.0, str(stock))
    undo = find(text="DESHACER", contains=True)
    tap(undo, 1.2)
    cnt = query("SELECT COUNT(*) FROM dose_log")[0][0]
    stock = query("SELECT quantity FROM inventory LIMIT 1")[0][0]
    ok("deshacer quita el registro y restaura el stock", cnt == 0 and stock == 30.0, f"logs={cnt} stock={stock}")

    log("== 6. Hoja de registro: saltar con motivo justificado y quitar ==")
    # Tocar la tarjeta de la toma (texto del medicamento) abre la hoja de registro.
    swipe_down(2)
    card = find_below("Losartan 50 mg", "HOY · TOMAS PROGRAMADAS")
    if card is None:
        swipe_up(1)
        card = find_below("Losartan 50 mg", "HOY · TOMAS PROGRAMADAS")
    ok("tarjeta de toma en Inicio", card is not None)
    tap(card, 1.4)
    ok("hoja de registro abierta", wait_for(text="ESTADO", timeout=6) is not None)
    tap_text("Saltada", exact=True)
    ok("aparece motivo del salto", wait_for(text="MOTIVO DEL SALTO", timeout=4) is not None)
    tap_text("Indicación médica", exact=True)
    save_btn = wait_for(text="GUARDAR", timeout=4)
    ok("botón guardar de la hoja", save_btn is not None)
    tap(save_btn, 1.4)
    logs = query("SELECT action, reason FROM dose_log ORDER BY scheduled_at DESC LIMIT 1")
    ok("salto justificado persistido", logs and logs[0][0] == "skipped" and logs[0][1] == "doctor", str(logs))
    stock = query("SELECT quantity FROM inventory LIMIT 1")[0][0]
    ok("saltar no descuenta stock", stock == 30.0, str(stock))
    # Reabrir la hoja y quitar el registro (botón neutro)
    card = find_below("Losartan 50 mg", "HOY · TOMAS PROGRAMADAS")
    ok("tarjeta sigue visible", card is not None)
    tap(card, 1.4)
    wait_for(text="ESTADO", timeout=5)
    neutral = wait_for(text="QUITAR REGISTRO", timeout=4)
    ok("botón quitar registro visible", neutral is not None)
    tap(neutral, 1.4)
    cnt = query("SELECT COUNT(*) FROM dose_log")[0][0]
    ok("registro quitado", cnt == 0, str(cnt))

    log("== 7. Ajustes, confiabilidad y opciones de bienestar ==")
    sh("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    start_main()
    menu_btn = wait_for(desc="Más opciones", timeout=6)
    ok("menú visible", menu_btn is not None)
    tap(menu_btn, 0.8)
    tap_text("Ajustes", exact=True, wait=1.4)
    ok("abre Ajustes", wait_for(text="Ajustes", timeout=6) is not None)
    swipe_up(3)
    rel = scroll_to_text("CHEQUEO DE CONFIABILIDAD", max_swipes=5)
    ok("acceso a chequeo de confiabilidad visible", rel is not None)
    tap(rel, 1.4)
    ok("abre chequeo de confiabilidad", wait_for(text="Tus alarmas, listas", timeout=6) is not None)
    test_btn = scroll_to_text("PROBAR ALARMA EN 1 MINUTO")
    ok("botón probar alarma visible", test_btn is not None)
    tap(test_btn, 0.8)
    cancel_btn = scroll_to_text("CANCELAR PRUEBA")
    ok("botón cancelar prueba visible", cancel_btn is not None)
    tap(cancel_btn, 0.8)
    sh("shell", "input", "keyevent", "4"); time.sleep(0.8)
    sh("shell", "input", "keyevent", "4"); time.sleep(0.8)

    log("== 8. Resumen médico: rango y PDF nativo ==")
    start_main("stats")
    ok("pestaña Estadísticas", wait_for(text="Estadísticas.", timeout=8) is not None)
    doc = scroll_to_text("RESUMEN PARA MI MÉDICO", max_swipes=8)
    ok("botón de resumen médico visible", doc is not None)
    tap(doc, 1.5)
    ok("abre resumen para el médico", wait_for(text="Resumen para tu médico", timeout=8) is not None)
    tap_text("7 días", exact=True, wait=0.8)
    ok("informe menciona el periodo", wait_for(text="Periodo del resumen: últimos 7 días", contains=True, timeout=5) is not None)
    pdf_btn = scroll_to_text("PDF", max_swipes=14)
    ok("botón PDF visible", pdf_btn is not None)
    tap(pdf_btn, 2.5)
    time.sleep(2.5)
    # Verificar por run-as que existe un PDF en cache/reports con cabecera %PDF
    ls = sh("shell", f"run-as {PKG} ls cache/reports")
    m = re.search(r"[\w\-\.]+\.pdf", ls)
    ok("PDF generado en cache/reports", m is not None, ls)
    if m:
        head = sh("exec-out", f"run-as {PKG} cat cache/reports/{m.group(0)}", binary=True)[:5]
        ok("archivo PDF válido", head.startswith(b"%PDF"), str(head))
    # cerrar hoja de compartir si se abrió
    for _ in range(2):
        sh("shell", "input", "keyevent", "4"); time.sleep(0.6)

    log("== 9. Datos: respaldo automático local y acciones ==")
    start_main("data")
    ok("pantalla Datos", wait_for(text="Tus datos", timeout=8) is not None)
    for t in ["EXPORTAR RESPALDO (ZIP CON FOTOS)", "EXPORTAR TOMAS (CSV)", "IMPORTAR RESPALDO (ZIP O JSON)"]:
        n = scroll_to_text(t, max_swipes=6)
        ok(f"botón «{t}» visible", n is not None)
    swipe_down(3)
    restore = scroll_to_text("RESTAURAR COPIA AUTOMÁTICA", max_swipes=8)
    ok("botón de restaurar copia automática visible", restore is not None)
    order_btn = scroll_to_text("GENERAR PEDIDO DE RECETA", max_swipes=8)
    ok("botón de pedido de receta visible", order_btn is not None)
    auto = sh("shell", f"run-as {PKG} ls files/backups")
    ok("copia automática local creada", ".json" in auto, auto)

    log("== TODO OK: prueba E2E completada ==")


if __name__ == "__main__":
    main()