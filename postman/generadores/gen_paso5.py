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
    pre += "pm.collectionVariables.set('%sEmail', '%s5.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def account(n, label, var, typ, currency="PEN"):
    return req("%s. Cuenta «%s» (%s)" % (n, label, currency), "POST", "accounts", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": label, "type": typ, "currency": currency})

def money(n, label, body, extra=""):
    return req("%s. %s" % (n, label), "POST", "transactions", "owner", status(201) + extra, body=body)

def settings(n, label, body):
    return req("%s. %s" % (n, label), "PUT", "workspaces/{{wsId}}/settings", "owner", status(200), body=body, ws=None)

def totals(label, expr, income, expense, net):
    return """
pm.test('%s: ingresos %s, egresos %s, neto %s', () => {
  const t = %s;
  pm.expect(t, 'periodo').to.exist;
  pm.expect([t.income, t.expense, t.net]).to.eql([%s, %s, %s]);
});""" % (label, income, expense, net, expr, income, expense, net)

def week(start, income, expense, net): return totals("Semana " + start, "pm.response.json().weeks.find(w => w.weekStart === '%s')" % start, income, expense, net)
def month(m, income, expense, net): return totals("Mes " + m, "pm.response.json().months.find(x => x.month === '%s')" % m, income, expense, net)
def check(label, cond): return "\npm.test('%s', () => { const b = pm.response.json(); pm.expect(%s).to.be.true; });" % (label, cond)

prep = {"name": "00 · Preparación (espacio dedicado, fechas fijas de octubre y noviembre de 2026)", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Reportes» (PEN; por defecto lunes y ON_PAYMENT)", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Reportes", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("7a. Categoría «Comida»", "POST", "categories", "owner", status(201) + "\n" + setvar("foodId", "pm.response.json().id"), body={"name": "Comida", "kind": "EXPENSE"}),
    req("7b. Categoría «Sueldo»", "POST", "categories", "owner", status(201) + "\n" + setvar("salaryId", "pm.response.json().id"), body={"name": "Sueldo", "kind": "INCOME"}),
    account("8", "Efectivo", "cashId", "CASH"),
    account("9", "Banco", "bankId", "SAVINGS"),
    account("10", "Dólares", "usdId", "SAVINGS", "USD"),
    account("11", "Visa", "cardId", "CREDIT_CARD"),
    account("12", "Ahorro", "savingsId", "SAVINGS"),
    money("13", "15 oct: sueldo 500", tx("INCOME", "2026-10-15", 500, "bankId", categoryId=V("salaryId"))),
    money("14", "16 oct: comida 100 en efectivo", tx("EXPENSE", "2026-10-16", 100, "cashId", categoryId=V("foodId"))),
    money("15", "1 nov (domingo): comida 10 en efectivo", tx("EXPENSE", "2026-11-01", 10, "cashId", categoryId=V("foodId"))),
    money("16", "2 nov (lunes): sueldo 1000", tx("INCOME", "2026-11-02", 1000, "bankId", categoryId=V("salaryId"))),
    money("17", "3 nov: comida 50 en efectivo", tx("EXPENSE", "2026-11-03", 50, "cashId", categoryId=V("foodId"), note="Mercado")),
    money("18", "4 nov: compra de 400 con la Visa", tx("EXPENSE", "2026-11-04", 400, "cardId", categoryId=V("foodId"), note="Compra con tarjeta")),
    money("19", "5 nov: 10 USD a 3.74 = 37.40", tx("EXPENSE", "2026-11-05", 10, "usdId", categoryId=V("foodId"), exchangeRate=3.74)),
    money("20", "10 nov: pago de 300 a la Visa", tx("TRANSFER", "2026-11-10", 300, "bankId", toAccountId=V("cardId"))),
    money("21", "11 nov: 200 a Ahorro (no cuenta nunca)", tx("TRANSFER", "2026-11-11", 200, "bankId", toAccountId=V("savingsId"))),
    money("22", "12 nov: pendiente de 999 (no cuenta)", tx("EXPENSE", "2026-11-12", 999, "cashId", categoryId=V("foodId"), status="PLANNED")),
    money("23", "3 nov: 77 que se borrará", tx("EXPENSE", "2026-11-03", 77, "cashId", categoryId=V("foodId")), "\n" + setvar("goneId", "pm.response.json().id")),
    req("24. Borrarlo (204)", "DELETE", "transactions/{{goneId}}", "owner", status(204)),
]}

pay = {"name": "01 · Criterio ON_PAYMENT (al pagar)", "item": [
    req("1. Semanal de noviembre (Beto, VIEWER)", "GET", "reports/weekly?month=2026-11", "viewer", status(200)
        + check("6 semanas completas: del 26 oct al 6 dic", "b.weeks.length === 6 && b.weeks[0].weekStart === '2026-10-26' && b.weeks[5].weekStart === '2026-11-30'")
        + check("42 días seguidos", "b.days.length === 42 && b.days[0].date === '2026-10-26' && b.days[41].date === '2026-12-06'")
        + week("2026-10-26", 0, 10, -10) + week("2026-11-02", 1000, 87.4, 912.6) + week("2026-11-09", 0, 300, -300) + week("2026-11-16", 0, 0, 0)
        + check("La compra con tarjeta se ve en su día aunque no sume", "b.days.find(d => d.date === '2026-11-04').transactions[0].note === 'Compra con tarjeta'")
        + check("El pendiente se ve en su día como PLANNED", "b.days.find(d => d.date === '2026-11-12').transactions[0].status === 'PLANNED'")
        + check("El borrado no aparece", "b.days.find(d => d.date === '2026-11-03').transactions.length === 1")
        + check("Un día sin movimientos trae una lista vacía", "b.days.find(d => d.date === '2026-11-20').transactions.length === 0")),
    req("2. Mensual de octubre a noviembre", "GET", "reports/monthly?from=2026-10-01&to=2026-11-30", "viewer", status(200)
        + check("2 meses", "b.months.length === 2") + month("2026-10", 500, 100, 400) + month("2026-11", 1000, 397.4, 602.6)
        + check("Tasa de ahorro 0.8 y 0.6026", "b.months[0].savingsRate === 0.8 && b.months[1].savingsRate === 0.6026")
        + check("Promedios 750 y 248.70", "b.averageIncome === 750 && b.averageExpense === 248.7")),
    req("3. Solo la cuenta Banco", "GET", "reports/monthly?from=2026-11-01&to=2026-11-30&accountId={{bankId}}", "owner", status(200) + month("2026-11", 1000, 300, 700)),
    req("4. Solo la Visa: lo pagado", "GET", "reports/monthly?from=2026-11-01&to=2026-11-30&accountId={{cardId}}", "owner", status(200) + month("2026-11", 0, 300, -300)
        + check("Sin ingresos no hay savingsRate", "!('savingsRate' in b.months[0])")),
    req("5. Un mes sin datos sale en cero", "GET", "reports/monthly?from=2026-08-01&to=2026-08-31", "owner", status(200) + month("2026-08", 0, 0, 0)),
    req("6. Sin fechas: 6 meses hasta hoy", "GET", "reports/monthly", "owner", status(200) + check("6 meses", "b.months.length === 6")),
]}

buy = {"name": "02 · Criterio ON_PURCHASE (al comprar): cambian los totales, no los datos", "item": [
    settings("1", "Cambiar el espacio a ON_PURCHASE", {"cardAccountingMode": "ON_PURCHASE"}),
    req("2. Semanal: suma la compra y no el pago", "GET", "reports/weekly?month=2026-11", "owner", status(200)
        + week("2026-11-02", 1000, 487.4, 512.6) + week("2026-11-09", 0, 0, 0)
        + check("Los días traen los mismos 8 movimientos", "b.days.reduce((n, d) => n + d.transactions.length, 0) === 8")),
    req("3. Mensual", "GET", "reports/monthly?from=2026-11-01&to=2026-11-30", "owner", status(200) + month("2026-11", 1000, 497.4, 502.6)),
    req("4. Solo la Visa: lo comprado", "GET", "reports/monthly?from=2026-11-01&to=2026-11-30&accountId={{cardId}}", "owner", status(200) + month("2026-11", 0, 400, -400)),
    req("5. Coincide con GET /transactions filtrado igual", "GET", "transactions?from=2026-11-01&to=2026-11-30&type=EXPENSE&status=POSTED&limit=200", "owner", status(200)
        + check("Los egresos suman 497.40", "Math.abs(b.items.reduce((s, t) => s + (t.amountBase ?? t.amount), 0) - 497.4) < 0.001")),
]}

sunday = {"name": "03 · Semana que empieza en domingo", "item": [
    settings("1", "Domingo y ON_PAYMENT", {"weekStartsOn": "SUNDAY", "cardAccountingMode": "ON_PAYMENT"}),
    req("2. El domingo 1 abre la semana", "GET", "reports/weekly?month=2026-11", "owner", status(200)
        + check("5 semanas: del 1 nov al 5 dic", "b.weeks.length === 5 && b.weeks[0].weekStart === '2026-11-01' && b.days.length === 35")
        + week("2026-11-01", 1000, 97.4, 902.6)),
    settings("3", "Volver a lunes", {"weekStartsOn": "MONDAY"}),
]}

errors = {"name": "04 · Errores, cabecera y aislamiento", "item": [
    req("1. Semanal sin month (400)", "GET", "reports/weekly", "owner", problem(400, "VALIDATION_ERROR") + check("Señala el campo month", "b.errors[0].field === 'month'")),
    req("2. Mes inexistente (400)", "GET", "reports/weekly?month=2026-13", "owner", problem(400, "VALIDATION_ERROR")),
    req("3. Rango al revés (422)", "GET", "reports/monthly?from=2026-12-01&to=2026-11-01", "owner", problem(422, "INVALID_RANGE")),
    req("4. Más de 120 meses (400)", "GET", "reports/monthly?from=2000-01-01&to=2026-11-01", "owner", problem(400, "VALIDATION_ERROR")),
    req("5. Fecha mal escrita (400)", "GET", "reports/monthly?from=ayer", "owner", status(400)),
    req("6. Sin X-Workspace-Id (400)", "GET", "reports/weekly?month=2026-11", "owner", problem(400, "WORKSPACE_HEADER_REQUIRED"), ws=None),
    req("7. Espacio ajeno (403)", "GET", "reports/monthly", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    req("8. Sin sesión (401)", "GET", "reports/monthly", None, status(401)),
    req("9. Otro espacio no ve estos datos", "GET", "reports/monthly?from=2026-11-01&to=2026-11-30", "viewer", status(200) + month("2026-11", 0, 0, 0), ws="viewerPersonalWsId"),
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
names = ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken", "foodId", "salaryId",
         "cashId", "bankId", "usdId", "cardId", "savingsId", "goneId"]
coll = {
  "info": {"name": "Finanzas API · Paso 5: Reportes del Resumen y la Semana",
           "description": "Prueba de GET /reports/weekly y GET /reports/monthly con números exactos y los dos criterios de tarjetas. Ejecuta la colección COMPLETA y EN ORDEN con el Collection Runner: cada carpeta depende de las anteriores.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, pay, buy, sunday, errors],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso5.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
