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
    pre += "pm.collectionVariables.set('%sEmail', '%s9.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def account(n, label, var, typ, currency="PEN"):
    return req("%s. Cuenta «%s» (%s)" % (n, label, currency), "POST", "accounts", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": label, "type": typ, "currency": currency})

def check(label, cond): return "\npm.test('%s', () => { const b = pm.response.json(); pm.expect(%s).to.be.true; });" % (label, cond)
def field(name): return problem(400, "VALIDATION_ERROR") + check("Señala el campo " + name, "b.errors.some(e => e.field === '%s')" % name)

def bal(expected):
    """Saldos exactos por nombre de cuenta."""
    return "".join("\npm.test('Saldo de %s: %s', () => pm.expect(pm.response.json().find(a => a.name === '%s').balance).to.eql(%s));" % (n, v, n, v) for n, v in expected.items())
def balances(n, label, expected): return req("%s. %s" % (n, label), "GET", "accounts/balances", "owner", status(200) + bal(expected))

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Ahorros»", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Ahorros", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("7. Cuenta «Banco» con 10000", "POST", "accounts", "owner", status(201) + "\n" + setvar("bankId", "pm.response.json().id"),
        body={"name": "Banco", "type": "SAVINGS", "currency": "PEN", "openingBalance": 10000}),
    account("8", "Ahorro", "savingsId", "SAVINGS"),
    account("9", "Ahorro Dólares", "usdId", "SAVINGS", "USD"),
]}

G = "savings/goals/{{goalId}}"
def goal(n, label, checks): return req("%s. %s" % (n, label), "GET", G, "owner", status(200) + "".join(check(*c) for c in checks))

goals = {"name": "01 · Metas y ficha", "item": [
    req("1. Crear solo con el nombre", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("ideaId", "pm.response.json().id")
        + check("IDEA, en soles y sin objetivo", "b.status === 'IDEA' && b.currency === 'PEN' && b.saved === 0 && !('targetAmount' in b) && !('progressPct' in b)"), body={"name": "Laptop nueva"}),
    req("2. Crear «Viaje a Cusco»", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("goalId", "pm.response.json().id")
        + check("Julio de 2027 queda en el día 1", "b.targetDate === '2027-07-01' && b.datePrecision === 'MONTH'") + check("Falta todo", "b.remaining === 3000 && b.progressPct === 0"),
        body={"name": "Viaje a Cusco", "status": "ACTIVE", "targetAmount": 3000, "targetDate": "2027-07-18", "datePrecision": "MONTH", "plannedMonthly": 250, "linkedAccountId": V("savingsId"), "priority": 1}),
    req("3. Ficha", "PUT", G + "/profile", "owner", status(200) + check("Destino y frase", "b.destination === 'Cusco, Perú' && b.durationLabel === '6 días' && b.targetAmount === 3000"),
        body={"destination": "Cusco, Perú", "durationLabel": "6 días", "motivationQuote": "Quiero ver el amanecer en Machu Picchu."}),
    req("4. Listar: primero la de prioridad 1", "GET", "savings/goals", "viewer", status(200) + check("Cusco y luego Laptop", "b.map(g => g.name).join() === 'Viaje a Cusco,Laptop nueva'")),
    req("5. Filtrar por estado", "GET", "savings/goals?status=IDEA", "viewer", status(200) + check("Solo Laptop", "b.length === 1 && b[0].name === 'Laptop nueva'")),
]}

details = {"name": "02 · Lugares y rubros", "item": [
    req("1. Agregar un lugar", "POST", G + "/places", "owner", status(201) + "\n" + setvar("placeId", "pm.response.json().id") + check("Sin visitar", "b.visited === false"), body={"name": "Machu Picchu", "estimatedCost": 250}),
    req("2. Marcarlo como visitado", "PUT", G + "/places/{{placeId}}", "owner", status(200) + check("Visitado", "b.visited === true"), body={"name": "Machu Picchu", "estimatedCost": 250, "visited": True}),
    req("3. Listar lugares", "GET", G + "/places", "viewer", status(200) + check("Uno", "b.length === 1")),
    req("4. Rubro «Pasajes»: 800", "POST", G + "/items", "owner", status(201) + "\n" + setvar("itemId", "pm.response.json().id"), body={"name": "Pasajes", "amount": 800}),
    req("5. Rubro «Hospedaje»: 1000", "POST", G + "/items", "owner", status(201) + "\n" + setvar("hotelId", "pm.response.json().id"), body={"name": "Hospedaje", "amount": 1000}),
    goal("6", "Los rubros no cambian el objetivo", [("3000", "b.targetAmount === 3000 && b.targetFromItems === false")]),
    req("7. Subir pasajes a 1000", "PUT", G + "/items/{{itemId}}", "owner", status(200) + check("1000", "b.amount === 1000"), body={"name": "Pasajes", "amount": 1000}),
    req("8. Listar rubros", "GET", G + "/items", "viewer", status(200) + check("Suman 2000", "b.reduce((s, i) => s + i.amount, 0) === 2000")),
    req("9. Borrar un rubro (204)", "DELETE", G + "/items/{{itemId}}", "owner", status(204)),
    req("10. Borrar el otro (204)", "DELETE", G + "/items/{{hotelId}}", "owner", status(204)),
    goal("11", "Sin rubros sigue el mismo objetivo", [("3000", "b.targetAmount === 3000")]),
    req("12. Borrar el lugar (204)", "DELETE", G + "/places/{{placeId}}", "owner", status(204)),
]}

def give(n, label, amount, tests, src=None, dst=None, who="owner", g="goalId", key=None, **kw):
    b = {"amount": amount}
    if src: b["fromAccountId"] = V(src)
    if dst: b["toAccountId"] = V(dst)
    b.update(kw)
    r = req("%s. %s" % (n, label), "POST", "savings/goals/{{%s}}/contributions" % g, who, tests, body=b)
    if key: r["request"]["header"].append({"key": "Idempotency-Key", "value": key})
    return r

contributions = {"name": "03 · Aportes y retiros", "item": [
    give("1", "Solo seguimiento: 300", 300, status(201) + check("Sin movimiento", "!('transactionId' in b)")),
    balances("2", "Los saldos no cambian", {"Banco": 10000, "Ahorro": 0}),
    give("3", "Transferencia real: 500 del banco al ahorro", 500, status(201) + "\n" + setvar("contribId", "pm.response.json().id") + "\n" + setvar("txId", "pm.response.json().transactionId")
        + check("Vinculado a un movimiento", "!!b.transactionId"), src="bankId", dst="savingsId", key="aporte-{{runId}}"),
    give("4", "Reintento con la misma Idempotency-Key", 500, status(201) + check("Es el mismo aporte", "b.id === pm.collectionVariables.get('contribId')"), src="bankId", dst="savingsId", key="aporte-{{runId}}"),
    give("5", "La misma clave con otro monto (409)", 600, problem(409, "IDEMPOTENCY_KEY_REUSED"), src="bankId", dst="savingsId", key="aporte-{{runId}}"),
    balances("6", "El dinero se movió una sola vez", {"Banco": 9500, "Ahorro": 500}),
    goal("7", "Avance: 800 de 3000", [("26.7 %", "b.saved === 800 && b.remaining === 2200 && b.progressPct === 26.7")]),
    give("8", "Retiro real de 100", -100, status(201), src="savingsId", dst="bankId"),
    balances("9", "Vuelve al banco", {"Banco": 9600, "Ahorro": 400}),
    req("10. Listar aportes", "GET", G + "/contributions", "viewer", status(200) + check("300, 500 y -100", "b.map(c => c.amount).sort((x, y) => x - y).join() === '-100,300,500'")),
]}

sync = {"name": "04 · Corregir y borrar desde los movimientos", "item": [
    req("1. Corregir la transferencia a 550", "PUT", "transactions/{{txId}}", "owner", status(200), body={"date": "2026-12-01", "type": "TRANSFER", "amount": 550, "accountId": V("bankId"), "toAccountId": V("savingsId")}),
    goal("2", "El aporte también cambió", [("300 + 550 - 100", "b.saved === 750")]),
    req("3. Convertirla en transferencia a otra moneda (400)", "PUT", "transactions/{{txId}}", "owner", field("toAccountId"), body={"date": "2026-12-01", "type": "TRANSFER", "amount": 550, "accountId": V("bankId"), "toAccountId": V("usdId"), "toAmount": 150}),
    req("4. Borrar el movimiento (204)", "DELETE", "transactions/{{txId}}", "owner", status(204)),
    goal("5", "Su aporte también se fue", [("300 - 100", "b.saved === 200")]),
    balances("6", "Y los saldos", {"Banco": 10100, "Ahorro": -100}),
]}

usd = {"name": "05 · Ahorrar en dólares y resumen", "item": [
    req("1. Meta en dólares", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("usdGoalId", "pm.response.json().id"), body={"name": "Fondo en dólares", "status": "ACTIVE", "currency": "USD", "targetAmount": 1000, "linkedAccountId": V("usdId")}),
    give("2", "Desde soles sin tipo de cambio (422)", 100, problem(422, "EXCHANGE_RATE_REQUIRED"), src="bankId", dst="usdId", g="usdGoalId"),
    give("3", "Con tipo de cambio 3.75", 100, status(201), src="bankId", dst="usdId", g="usdGoalId", exchangeRate=3.75),
    balances("4", "Salen 375 soles y entran 100 dólares", {"Banco": 9725, "Ahorro Dólares": 100}),
    give("5", "Retirar 20 USD a soles, con 3.80", -20, status(201), src="usdId", dst="bankId", g="usdGoalId", exchangeRate=3.8),
    balances("6", "Entran 76 soles", {"Banco": 9801, "Ahorro Dólares": 80}),
    req("7. Resumen sin tipo de cambio guardado", "GET", "savings/summary", "viewer", status(200) + check("Avisa que falta convertir USD", "b.totalSaved === 200 && b.currenciesWithoutRate.join() === 'USD'") + check("2 activas de 3", "b.activeGoals === 2 && b.goals.length === 3")),
    req("8. Guardar el tipo de cambio 3.75", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": "2026-01-01", "rate": 3.75}),
    req("9. Resumen completo", "GET", "savings/summary", "viewer", status(200) + check("200 + 80 × 3.75", "b.totalSaved === 500 && !('currenciesWithoutRate' in b)")),
]}

def bad(n, label, f, **kw): return req("%s. %s" % (n, label), "POST", "savings/goals", "owner", field(f), body=dict({"name": "X"}, **kw))
errors = {"name": "06 · Errores, roles y aislamiento", "item": [
    bad(1, "Sin nombre (400)", "name", name=" "),
    bad(2, "Objetivo 0 (400)", "targetAmount", targetAmount=0),
    bad(3, "Moneda inventada (400)", "currency", currency="XYZ"),
    bad(4, "Cuenta en otra moneda (400)", "linkedAccountId", linkedAccountId=V("usdId")),
    give("5", "Monto 0 (422)", 0, problem(422, "AMOUNT_MUST_BE_POSITIVE")),
    give("6", "Retirar más de lo ahorrado (400)", -99999, field("amount")),
    give("7", "Solo una de las dos cuentas (400)", 10, field("toAccountId"), src="bankId"),
    give("8", "La misma cuenta (422)", 10, problem(422, "TRANSFER_SAME_ACCOUNT"), src="bankId", dst="bankId"),
    give("9", "Fecha futura (400)", 10, field("date"), date="2090-01-01"),
    req("10. Cambiar la moneda de una meta con aportes (400)", "PUT", G, "owner", field("currency"), body={"name": "Viaje a Cusco", "currency": "USD"}),
    req("11. Borrar la cuenta de ahorro de una meta (409)", "DELETE", "accounts/{{savingsId}}", "owner", problem(409, "ACCOUNT_IN_USE")),
    give("12", "VIEWER no aporta (403)", 10, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    req("13. VIEWER no crea (403)", "POST", "savings/goals", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"name": "X"}),
    req("14. Meta de otro espacio (404)", "GET", G, "viewer", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
    req("15. Espacio ajeno (403)", "GET", "savings/goals", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    req("16. Sin sesión (401)", "GET", "savings/goals", None, status(401)),
    req("17. Marcar «Viaje a Cusco» como lograda", "PUT", G, "owner", status(200) + check("Guarda cuándo y conserva la ficha", "b.status === 'ACHIEVED' && !!b.achievedAt && b.destination === 'Cusco, Perú'"), body={"name": "Viaje a Cusco", "status": "ACHIEVED", "targetAmount": 3000}),
    req("18. Borrar la meta (204)", "DELETE", G, "owner", status(204)),
    req("19. Ya no existe (404)", "GET", G, "owner", problem(404, "NOT_FOUND")),
    balances("20", "El dinero sigue donde estaba", {"Banco": 9801, "Ahorro": -100}),
]}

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
names = ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken",
         "bankId", "savingsId", "usdId", "ideaId", "goalId", "placeId", "itemId", "hotelId", "contribId", "txId", "usdGoalId"]
coll = {
  "info": {"name": "Finanzas API · Paso 9A: Metas de ahorro y aportes",
           "description": "Crea metas con ficha, lugares y rubros, aporta y retira (con y sin transferencia real) y comprueba avances y saldos. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, goals, details, contributions, sync, usd, errors],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso9a.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
