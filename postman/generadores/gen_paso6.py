import json

def js(s): return s.strip("\n").split("\n")
def ev(listen, script): return {"listen": listen, "script": {"type": "text/javascript", "exec": js(script)}}
def auth(who):
    if who is None: return {"type": "noauth"}
    return {"type": "bearer", "bearer": [{"key": "token", "value": "{{%sToken}}" % who, "type": "string"}]}

def req(name, method, path, who, tests, body=None, desc="", pre=None, ws="wsId", headers=None):
    hs = [{"key": "X-Request-Id", "value": "{{$guid}}", "description": "UUID de trazabilidad"}]
    if ws: hs.append({"key": "X-Workspace-Id", "value": "{{%s}}" % ws, "description": "Espacio activo (obligatorio en endpoints de negocio)"})
    if body is not None: hs.append({"key": "Content-Type", "value": "application/json"})
    for k, v in (headers or {}).items(): hs.append({"key": k, "value": v})
    url_path = path.split("?")[0]
    r = {"method": method, "header": hs,
         "url": {"raw": "{{baseUrl}}/" + path, "host": ["{{baseUrl}}"], "path": [p for p in url_path.split("/") if p]},
         "description": desc, "auth": auth(who)}
    if "?" in path:
        r["url"]["query"] = [{"key": kv.split("=")[0], "value": kv.split("=")[1]} for kv in path.split("?")[1].split("&")]
    if body is not None:
        r["body"] = {"mode": "raw", "raw": json.dumps(body, indent=2, ensure_ascii=False), "options": {"raw": {"language": "json"}}}
    events = []
    if pre: events.append(ev("prerequest", pre))
    events.append(ev("test", tests))
    return {"name": name, "event": events, "request": r}

def status(code): return "pm.test('Estado %d', () => pm.response.to.have.status(%d));" % (code, code)
def problem(code, err): return status(code) + "\npm.test('code %s', () => pm.expect(pm.response.json().code).to.eql('%s'));" % (err, err)
def setvar(name, expr): return "pm.collectionVariables.set('%s', %s);" % (name, expr)
V = lambda n: "{{%s}}" % n

def tx(typ, date, amount, account, **kw):
    b = {"type": typ, "date": date, "amount": amount, "accountId": V(account)}
    for k, v in kw.items(): b[k] = v
    return b

def register(who, label, first=False):
    pre = "pm.collectionVariables.set('runId', Date.now());\n" if first else ""
    pre += "pm.collectionVariables.set('%sEmail', '%s6.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def account(n, label, var, typ, currency="PEN"):
    return req("%s. Cuenta «%s» (%s)" % (n, label, currency), "POST", "accounts", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": label, "type": typ, "currency": currency})

def check(label, cond): return "\npm.test('%s', () => { const b = pm.response.json(); pm.expect(%s).to.be.true; });" % (label, cond)
def field(name): return problem(400, "VALIDATION_ERROR") + check("Señala el campo " + name, "b.errors.some(e => e.field === '%s')" % name)

def rule(name="Gimnasio", amount=50, typ="EXPENSE", account="cashId", category="gymId", day=None, start="{{today}}", **kw):
    b = {"name": name, "type": typ, "amount": amount, "accountId": V(account), "categoryId": V(category),
         "dayOfMonth": "@day" if day is None else day, "startDate": start}
    b.update(kw)
    return b

def ruleReq(name, method, path, who, tests, body, **kw):
    r = req(name, method, path, who, tests, body=body, **kw)
    r["request"]["body"]["raw"] = r["request"]["body"]["raw"].replace('"@day"', "{{todayDay}}")   # número, sin comillas
    return r

TODAY = """
// Las reglas usan el día de hoy en Lima: así el job las encuentra pendientes en cuanto se crean
const today = new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10);   // Lima es siempre UTC-5
const [y, m, d] = today.split('-').map(Number);
const lastDay = new Date(Date.UTC(y, m + 1, 0)).getUTCDate();   // último día del mes siguiente
const next = new Date(Date.UTC(y, m, Math.min(d, lastDay))).toISOString().slice(0, 10);
pm.collectionVariables.set('today', today);
pm.collectionVariables.set('todayDay', d);
pm.collectionVariables.set('firstOfMonth', today.slice(0, 8) + '01');
pm.collectionVariables.set('nextMonthDay', next);
"""

def wait_for(name, notes, tests):
    """Antes de enviarse, espera (máximo 90 s) a que el job haya generado los movimientos con esas notas. Al esperar dentro
    de la propia petición, funciona igual con el botón Send y con el Collection Runner."""
    pre = """
// Pregunta cada 2 s hasta que el job haya generado los movimientos; después se envía la petición
const notes = %s;
const url = pm.variables.replaceIn('{{baseUrl}}/transactions?from={{firstOfMonth}}&to={{today}}&limit=200');
const header = { Authorization: 'Bearer ' + pm.variables.get('viewerToken'), 'X-Workspace-Id': pm.variables.get('wsId') };
const started = Date.now();
const look = () => pm.sendRequest({ url, method: 'GET', header }, (error, response) => {
  if (error || response.code !== 200) { return; }   // se envía igual y sus pruebas muestran el error
  const found = response.json().items.map(t => t.note);
  if (notes.every(n => found.includes(n)) || Date.now() - started > 90000) { return; }
  console.log('Esperando al job de recurrentes...');
  setTimeout(look, 2000);
});
look();""" % json.dumps(notes, ensure_ascii=False)
    script = status(200) + """
const items = pm.response.code === 200 ? pm.response.json().items : [];
pm.test('El job ya generó: %s (si falla, revisa que el API esté corriendo con el código del paso 6)', () =>
  pm.expect(items.map(t => t.note)).to.include.members(%s));""" % (", ".join(notes), json.dumps(notes, ensure_ascii=False)) + tests
    return req(name, "GET", "transactions?from={{firstOfMonth}}&to={{today}}&limit=200", "viewer", script, pre=pre,
               desc="El job corre cada minuto por defecto (`RECURRING_JOB_INTERVAL`). Esta petición espera sola hasta ver el resultado: puede tardar algo más de un minuto en responder. Es normal; no la canceles.")

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Recurrentes»", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Recurrentes", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("7. Id de Ana", "GET", "me", "owner", status(200) + "\n" + setvar("ownerId", "pm.response.json().id"), ws=None),
    req("8. Categoría «Sueldo»", "POST", "categories", "owner", status(201) + "\n" + setvar("salaryId", "pm.response.json().id"), body={"name": "Sueldo", "kind": "INCOME"}),
    req("9. Categoría «Gym»", "POST", "categories", "owner", status(201) + "\n" + setvar("gymId", "pm.response.json().id"), body={"name": "Gym", "kind": "EXPENSE"}),
    account("10", "Efectivo", "cashId", "CASH"),
    account("11", "Banco", "bankId", "SAVINGS"),
]}

create = {"name": "01 · Crear reglas y ver lo que genera el job", "item": [
    ruleReq("1. «Gimnasio», 50, el día de hoy", "POST", "recurring-rules", "owner", status(201) + "\n" + setvar("gymRuleId", "pm.response.json().id")
        + check("Activa y no estimada por defecto", "b.active === true && b.isEstimated === false")
        + check("nextRun es hoy", "b.nextRun === pm.collectionVariables.get('today')")
        + check("Sin fecha de fin no viene endDate", "!('endDate' in b)"), rule()),
    ruleReq("2. «Luz», 92, estimada", "POST", "recurring-rules", "owner", status(201) + "\n" + setvar("lightRuleId", "pm.response.json().id")
        + check("Estimada", "b.isEstimated === true"), rule("Luz", 92, isEstimated=True)),
    ruleReq("3. «Sueldo», 2500, ingreso al banco", "POST", "recurring-rules", "owner", status(201), rule("Sueldo", 2500, "INCOME", "bankId", "salaryId")),
    ruleReq("4. «Revista», en pausa", "POST", "recurring-rules", "owner", status(201) + "\n" + setvar("pausedRuleId", "pm.response.json().id")
        + check("En pausa no hay nextRun", "b.active === false && !('nextRun' in b)"), rule("Revista", 20, active=False)),
    wait_for("5. El job genera los movimientos (espera hasta 1 min)", ["Gimnasio", "Luz", "Sueldo"], """
const of = note => items.filter(t => t.note === note);
pm.test('Gimnasio: un egreso real de 50 con fecha de hoy, a nombre de la dueña del espacio', () => {
  pm.expect(of('Gimnasio')).to.have.length(1);
  const t = of('Gimnasio')[0];
  pm.expect([t.type, t.status, t.amount, t.date, t.createdBy]).to.eql(['EXPENSE', 'POSTED', 50, pm.collectionVariables.get('today'), pm.collectionVariables.get('ownerId')]);
});
pm.test('Luz (estimada): un PLANNED de 92', () => pm.expect(of('Luz').map(t => [t.status, t.amount])).to.eql([['PLANNED', 92]]));
pm.test('Sueldo: un ingreso de 2500', () => pm.expect(of('Sueldo').map(t => [t.type, t.amount])).to.eql([['INCOME', 2500]]));
pm.test('La regla en pausa no genera', () => pm.expect(of('Revista')).to.have.length(0));
const light = of('Luz')[0];
if (light) { pm.collectionVariables.set('lightTxId', light.id); }"""),
    req("6. Las reglas avanzaron al mes siguiente (Beto, VIEWER)", "GET", "recurring-rules", "viewer", status(200)
        + check("4 reglas en orden de creación", "b.map(r => r.name).join() === 'Gimnasio,Luz,Sueldo,Revista'")
        + check("nextRun del mes siguiente", "b.slice(0, 3).every(r => r.nextRun === pm.collectionVariables.get('nextMonthDay'))")),
    req("7. Saldos: la luz pendiente no resta", "GET", "accounts/balances", "owner", status(200)
        + check("Efectivo -50 y Banco 2500", "JSON.stringify(b.map(x => x.balance).sort((x, y) => x - y)) === '[-50,2500]'")),
    req("8. Confirmar la luz", "POST", "transactions/{{lightTxId}}/confirm", "owner", status(200) + check("Ya es real", "b.status === 'POSTED'"),
        pre="if (!pm.collectionVariables.get('lightTxId')) { throw new Error('Falta lightTxId: envía antes la petición 5 y espera a que responda.'); }"),
]}

once = {"name": "02 · Un movimiento por regla y mes", "item": [
    ruleReq("1. Editar «Gimnasio»: 60 y otro inicio", "PUT", "recurring-rules/{{gymRuleId}}", "owner", status(200)
        + check("60, y la próxima fecha sigue siendo la del mes siguiente", "b.amount === 60 && b.nextRun === pm.collectionVariables.get('nextMonthDay')"), rule("Gimnasio", 60, start="{{firstOfMonth}}")),
    ruleReq("2. Reactivar «Revista»", "PUT", "recurring-rules/{{pausedRuleId}}", "owner", status(200)
        + check("nextRun vuelve al mes en curso", "b.active === true && b.nextRun === pm.collectionVariables.get('today')"), rule("Revista", 20, active=True)),
    wait_for("3. El job vuelve a correr (espera hasta 1 min)", ["Revista"], """
pm.test('Reactivada, la Revista se genera una vez', () => pm.expect(items.filter(t => t.note === 'Revista')).to.have.length(1));
pm.test('Gimnasio sigue con un solo movimiento, el de 50', () => pm.expect(items.filter(t => t.note === 'Gimnasio').map(t => t.amount)).to.eql([50]));
pm.test('En total, 4 movimientos', () => pm.expect(items).to.have.length(4));"""),
]}

usage = {"name": "03 · Cuentas y categorías que usa una regla", "item": [
    account("1", "Reserva", "spareId", "SAVINGS"),
    ruleReq("2. Regla que empieza en 2090", "POST", "recurring-rules", "owner", status(201) + "\n" + setvar("futureRuleId", "pm.response.json().id")
        + check("Día 31 en febrero: el último del mes", "b.nextRun === '2090-02-28'"), rule("Futuro", 10, account="spareId", day=31, start="2090-02-01")),
    req("3. Borrar la cuenta (409)", "DELETE", "accounts/{{spareId}}", "owner", problem(409, "ACCOUNT_IN_USE")),
    req("4. Borrar la regla (204)", "DELETE", "recurring-rules/{{futureRuleId}}", "owner", status(204)),
    req("5. Ahora la cuenta sí se borra (204)", "DELETE", "accounts/{{spareId}}", "owner", status(204)),
    req("6. Categoría «Mascota»", "POST", "categories", "owner", status(201) + "\n" + setvar("petId", "pm.response.json().id"), body={"name": "Mascota", "kind": "EXPENSE"}),
    ruleReq("7. Regla con esa categoría", "POST", "recurring-rules", "owner", status(201) + "\n" + setvar("petRuleId", "pm.response.json().id"), rule("Veterinario", 80, category="petId", start="2090-01-01")),
    req("8. Borrar la categoría (204): se archiva", "DELETE", "categories/{{petId}}", "owner", status(204)),
    ruleReq("9. La regla que ya la usaba se puede editar (200)", "PUT", "recurring-rules/{{petRuleId}}", "owner", status(200) + check("85", "b.amount === 85"), rule("Veterinario", 85, category="petId", start="2090-01-01")),
    ruleReq("10. Una regla nueva no puede usarla (400)", "POST", "recurring-rules", "owner", field("categoryId"), rule("Otra", 5, category="petId")),
    req("11. Borrar «Gimnasio» (204)", "DELETE", "recurring-rules/{{gymRuleId}}", "owner", status(204)),
    req("12. Su movimiento se conserva", "GET", "transactions?from={{today}}&to={{today}}&limit=200", "owner", status(200)
        + check("Sigue ahí", "b.items.filter(t => t.note === 'Gimnasio').length === 1")),
    req("13. Borrarla otra vez (404)", "DELETE", "recurring-rules/{{gymRuleId}}", "owner", problem(404, "NOT_FOUND")),
]}

def bad(n, label, tests, body, who="owner", **kw): return ruleReq("%s. %s" % (n, label), "POST", "recurring-rules", who, tests, body, **kw)
errors = {"name": "04 · Errores, roles y aislamiento", "item": [
    bad(1, "Día 32 (400)", field("dayOfMonth"), rule(day=32)),
    bad(2, "Termina antes de empezar (400)", field("endDate"), rule(endDate="2020-01-01")),
    bad(3, "Una transferencia no se repite (400)", field("type"), rule(typ="TRANSFER")),
    bad(4, "Cuenta inexistente (400)", field("accountId"), dict(rule(), accountId="{{$guid}}")),
    bad(5, "Monto 0 (422)", problem(422, "AMOUNT_MUST_BE_POSITIVE"), rule(amount=0)),
    bad(6, "Egreso con categoría de ingreso (422)", problem(422, "CATEGORY_KIND_MISMATCH"), rule(category="salaryId")),
    bad(7, "VIEWER no crea (403)", problem(403, "ROLE_INSUFFICIENT"), rule(), who="viewer"),
    bad(8, "Sin X-Workspace-Id (400)", problem(400, "WORKSPACE_HEADER_REQUIRED"), rule(), ws=None),
    req("9. Espacio ajeno (403)", "GET", "recurring-rules", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    ruleReq("10. Regla de otro espacio (404)", "PUT", "recurring-rules/{{lightRuleId}}", "viewer", problem(404, "NOT_FOUND"), rule(), ws="viewerPersonalWsId"),
    req("11. Sin sesión (401)", "GET", "recurring-rules", None, status(401)),
    req("12. Otro espacio no ve estas reglas", "GET", "recurring-rules", "viewer", status(200) + check("Vacío", "b.length === 0"), ws="viewerPersonalWsId"),
]}

create["item"][0]["event"].insert(0, ev("prerequest", TODAY))
GUARD = r'''
// Defensa de la colección: las carpetas dependen de lo que guarda la carpeta 00 y el token dura ~15 min.
(function () {
  if (/Registrar/.test(pm.info.requestName)) { return; }   // la carpeta 00 crea los datos
  const token = pm.collectionVariables.get('ownerToken');
  if (!token) {
    throw new Error('Faltan los datos de la corrida. Ejecuta la colección completa desde la carpeta «00 · Preparación» y en orden (Collection Runner).');
  }
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (payload.exp * 1000 < Date.now() + 5000) { throw new Error('EXPIRED'); }
  } catch (e) {
    if (e.message === 'EXPIRED') {
      throw new Error('El token de la corrida venció (dura ~15 min). Vuelve a ejecutar desde la carpeta «00 · Preparación».');
    }
  }
})();
'''
names = ["runId", "ownerEmail", "ownerToken", "ownerId", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken", "salaryId", "gymId",
         "petId", "cashId", "bankId", "spareId", "gymRuleId", "lightRuleId", "pausedRuleId", "futureRuleId", "petRuleId", "lightTxId",
         "today", "todayDay", "firstOfMonth", "nextMonthDay"]
coll = {
  "info": {"name": "Finanzas API · Paso 6: Gastos recurrentes y su job",
           "description": "Crea reglas que tocan hoy, espera a que el job genere sus movimientos y comprueba que no se duplican. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo. Dos peticiones esperan solas a que corra el job (cada minuto por defecto), así que pueden tardar en responder. Para no esperar, arranca el API en PowerShell con `$env:RECURRING_JOB_INTERVAL=\"2s\"; ./gradlew bootRun`.\n\nEvita ejecutarla justo a medianoche (hora de Lima): usa el día de hoy.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, create, once, usage, errors],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso6.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
