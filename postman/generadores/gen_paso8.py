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
    pre += "pm.collectionVariables.set('%sEmail', '%s8.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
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

PRJ = "projects/{{houseId}}"

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Obras»", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Obras", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("7. Categoría «Proyectos»", "POST", "categories", "owner", status(201) + "\n" + setvar("projectsCatId", "pm.response.json().id"), body={"name": "Proyectos", "kind": "EXPENSE"}),
    req("8. Cuenta «Banco» con 10000", "POST", "accounts", "owner", status(201) + "\n" + setvar("bankId", "pm.response.json().id"),
        body={"name": "Banco", "type": "SAVINGS", "currency": "PEN", "openingBalance": 10000}),
    account("9", "Banco Dólares", "usdId", "SAVINGS", "USD"),
]}

create = {"name": "01 · Proyecto, áreas y trabajos", "item": [
    req("1. Crear solo con el nombre", "POST", "projects", "owner", status(201) + "\n" + setvar("weddingId", "pm.response.json().id")
        + check("Nace como IDEA y sin datos vacíos", "b.status === 'IDEA' && !('budgetTotal' in b)"), body={"name": "Boda"}),
    req("2. Su resumen, sin presupuesto", "GET", "projects/{{weddingId}}/summary", "viewer", status(200)
        + check("Sin presupuesto, nada pagado, listas vacías", "!('budget' in b) && !('remaining' in b) && !('durationWeeks' in b) && b.paid === 0 && b.areas.length === 0 && b.plannedPayments.length === 0")),
    req("3. Crear «Remodelación casa» con 15000", "POST", "projects", "owner", status(201) + "\n" + setvar("houseId", "pm.response.json().id"),
        body={"name": "Remodelación casa", "status": "PLANNED", "budgetTotal": 15000, "location": "Barranca, Lima", "responsible": "Constructora Andes", "startDate": "2026-11-16", "endDate": "2026-12-27"}),
    req("4. Área «Cocina»", "POST", PRJ + "/areas", "owner", status(201) + "\n" + setvar("areaId", "pm.response.json().id"), body={"name": "Cocina", "sortOrder": 1}),
    req("5. Trabajo sin presupuesto todavía", "POST", PRJ + "/items", "owner", status(201) + "\n" + setvar("lightId", "pm.response.json().id"), body={"name": "Luces"}),
    req("6. El total manual sigue valiendo", "GET", PRJ + "/summary", "owner", status(200) + check("15000 y 6 semanas", "b.budget === 15000 && b.durationWeeks === 6")
        + check("Luces está fuera de las áreas", "b.unassignedItems.length === 1 && b.areas[0].items.length === 0")),
    req("7. «Enchape de piso» en Cocina: 2000", "POST", PRJ + "/items", "owner", status(201) + "\n" + setvar("floorId", "pm.response.json().id"),
        body={"name": "Enchape de piso", "areaId": V("areaId"), "budgetAmount": 2000, "startDate": "2026-11-16", "endDate": "2026-11-20"}),
    req("8. Los trabajos no cambian el total", "GET", PRJ + "/summary", "owner", status(200) + check("Presupuesto 15000", "b.budget === 15000 && b.remaining === 15000 && b.areas[0].budget === 2000")
        + check("Enchape PENDING", "b.areas[0].items[0].status === 'PENDING'")),
    req("9. Editar el área", "PUT", PRJ + "/areas/{{areaId}}", "owner", status(200) + check("Nombre nuevo, misma posición", "b.name === 'Cocina y patio' && b.sortOrder === 1"), body={"name": "Cocina y patio"}),
    req("10. Editar el trabajo «Luces»", "PUT", PRJ + "/items/{{lightId}}", "owner", status(200) + check("Con presupuesto 500", "b.budgetAmount === 500"), body={"name": "Luces LED", "budgetAmount": 500}),
    req("11. Editar el proyecto sin enviar el estado", "PUT", PRJ, "owner", status(200) + check("Conserva PLANNED", "b.status === 'PLANNED' && b.name === 'Casa'"),
        body={"name": "Casa", "budgetTotal": 15000, "startDate": "2026-11-16", "endDate": "2026-12-27"}),
    req("12. Listar por estado", "GET", "projects?status=PLANNED", "viewer", status(200) + check("Solo Casa", "b.length === 1 && b[0].name === 'Casa'")),
    req("13. Detalle", "GET", PRJ, "viewer", status(200) + check("Casa", "b.name === 'Casa'")),
]}

def pay(n, label, amount, tests, item=None, who="owner", project="houseId", acc="bankId", key=None, **kw):
    b = {"amount": amount, "accountId": V(acc)}
    if item: b["projectItemId"] = V(item)
    b.update(kw)
    r = req("%s. %s" % (n, label), "POST", "projects/{{%s}}/payments" % project, who, tests, body=b)
    if key: r["request"]["header"].append({"key": "Idempotency-Key", "value": key})
    return r
def floor(n, label, st, paid, rest): return req("%s. %s" % (n, label), "GET", PRJ + "/summary", "owner", status(200)
    + check("Enchape %s" % st, "b.areas[0].items[0].status === '%s' && b.areas[0].items[0].paid === %s && b.areas[0].items[0].remaining === %s" % (st, paid, rest)))

payments = {"name": "02 · Pagos", "item": [
    pay("1", "Adelanto de 1000 al enchape", 1000, status(201) + "\n" + setvar("payId", "pm.response.json().id") + "\n" + setvar("payMonth", "pm.response.json().date.slice(0, 7)")
        + check("Egreso POSTED en «Proyectos», vinculado", "b.type === 'EXPENSE' && b.status === 'POSTED' && b.categoryId === pm.collectionVariables.get('projectsCatId') && b.projectItemId === pm.collectionVariables.get('floorId') && b.note === 'Adelanto'"),
        item="floorId", note="Adelanto", key="pago-{{runId}}"),
    pay("2", "Reintento con la misma Idempotency-Key", 1000, status(201) + check("Es el mismo movimiento", "b.id === pm.collectionVariables.get('payId')"), item="floorId", note="Adelanto", key="pago-{{runId}}"),
    floor("3", "PARTIAL", "PARTIAL", 1000, 1000),
    pay("4", "1000 más", 1000, status(201), item="floorId"),
    floor("5", "PAID", "PAID", 2000, 0),
    pay("6", "50 de más", 50, status(201) + "\n" + setvar("extraId", "pm.response.json().id"), item="floorId"),
    floor("7", "OVER_BUDGET", "OVER_BUDGET", 2050, -50),
    req("8. Borrar ese movimiento (204)", "DELETE", "transactions/{{extraId}}", "owner", status(204)),
    floor("9", "Vuelve a PAID", "PAID", 2000, 0),
    pay("10", "150 al proyecto, sin trabajo", 150, status(201)),
    req("11. También cuenta en el proyecto", "GET", PRJ + "/summary", "owner", status(200) + check("2150 pagado de 15000, faltan 12850", "b.paid === 2150 && b.budget === 15000 && b.remaining === 12850")),
    balances("12", "El dinero salió del banco una sola vez", {"Banco": 7850}),
    req("13. Se ve en los movimientos, filtrando por proyecto", "GET", "transactions?projectId={{houseId}}", "viewer", status(200) + check("3 movimientos", "b.items.length === 3")),
    req("14. Y en el reporte semanal", "GET", "reports/weekly?month={{payMonth}}", "viewer", status(200) + check("El adelanto está en su semana", "JSON.stringify(b).includes(pm.collectionVariables.get('payId'))")),
]}

planned = {"name": "03 · Pagos programados y otra moneda", "item": [
    req("1. Programar 3 pagos de 500 (desordenados)", "POST", "projects/{{weddingId}}/payment-plan", "owner", status(201) + check("3 movimientos PLANNED", "b.length === 3 && b.every(t => t.status === 'PLANNED' && t.amount === 500)"),
        body={"accountId": V("bankId"), "payments": [{"amount": 500, "date": "2090-03-15"}, {"amount": 500, "date": "2090-01-15"}, {"amount": 500, "date": "2090-02-15"}]}),
    req("2. Aparecen por fecha y no cuentan como pagado", "GET", "projects/{{weddingId}}/summary", "viewer", status(200) + "\n" + setvar("plannedId", "pm.response.json().plannedPayments[0].id")
        + check("Enero, febrero, marzo", "b.plannedPayments.map(t => t.date).join() === '2090-01-15,2090-02-15,2090-03-15' && b.paid === 0")),
    req("3. Confirmar el primero", "POST", "transactions/{{plannedId}}/confirm", "owner", status(200) + check("POSTED", "b.status === 'POSTED'")),
    req("4. Quedan dos", "GET", "projects/{{weddingId}}/summary", "viewer", status(200) + check("500 pagado, 2 programados", "b.paid === 500 && b.plannedPayments.length === 2")),
    req("5. Si uno está mal, no se programa ninguno (422)", "POST", "projects/{{weddingId}}/payment-plan", "owner", problem(422, "AMOUNT_MUST_BE_POSITIVE"),
        body={"accountId": V("bankId"), "payments": [{"amount": 500, "date": "2090-04-15"}, {"amount": 0, "date": "2090-05-15"}]}),
    req("6. Siguen siendo dos", "GET", "projects/{{weddingId}}/summary", "viewer", status(200) + check("2 programados", "b.plannedPayments.length === 2")),
    pay("7", "Desde dólares sin tipo de cambio (422)", 100, problem(422, "EXCHANGE_RATE_REQUIRED"), project="weddingId", acc="usdId"),
    req("8. Guardar el tipo de cambio 3.75", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": "2026-01-01", "rate": 3.75}),
    pay("9", "Pagar 100 USD", 100, status(201) + check("375 en soles", "b.currency === 'USD' && b.amountBase === 375"), project="weddingId", acc="usdId"),
    req("10. El proyecto suma en soles", "GET", "projects/{{weddingId}}/summary", "viewer", status(200) + check("500 + 375", "b.paid === 875")),
]}

def tx(n, label, tests, **kw): return req("%s. %s" % (n, label), "POST", "transactions", "owner", tests,
    body=dict({"date": "2026-12-01", "type": "EXPENSE", "amount": 5, "accountId": V("bankId"), "categoryId": V("projectsCatId")}, **kw))
errors = {"name": "04 · Borrados, errores, roles y aislamiento", "item": [
    req("1. Borrar un proyecto con pagos (409)", "DELETE", PRJ, "owner", problem(409, "PROJECT_HAS_PAYMENTS")),
    req("2. Borrar un área con trabajos (409)", "DELETE", PRJ + "/areas/{{areaId}}", "owner", problem(409, "AREA_NOT_EMPTY")),
    req("3. Borrar un trabajo con pagos (409)", "DELETE", PRJ + "/items/{{floorId}}", "owner", problem(409, "ITEM_HAS_PAYMENTS")),
    req("4. Borrar un trabajo sin pagos (204)", "DELETE", PRJ + "/items/{{lightId}}", "owner", status(204)),
    req("5. Mover el enchape fuera del área", "PUT", PRJ + "/items/{{floorId}}", "owner", status(200) + check("Sin área", "!('areaId' in b)"), body={"name": "Enchape de piso", "budgetAmount": 2000}),
    req("6. Ya se puede borrar el área (204)", "DELETE", PRJ + "/areas/{{areaId}}", "owner", status(204)),
    pay("7", "Pagar un trabajo de otro proyecto (422)", 10, problem(422, "ITEM_NOT_IN_PROJECT"), item="floorId", project="weddingId"),
    tx("8", "Lo mismo desde /transactions (422)", problem(422, "ITEM_NOT_IN_PROJECT"), projectId=V("weddingId"), projectItemId=V("floorId")),
    tx("9", "Vincular a un trabajo borrado (400)", field("projectItemId"), projectId=V("houseId"), projectItemId=V("lightId")),
    req("10. Trabajo en un área borrada (422)", "POST", PRJ + "/items", "owner", problem(422, "ITEM_NOT_IN_PROJECT"), body={"name": "X", "areaId": V("areaId")}),
    req("11. Sin nombre (400)", "POST", "projects", "owner", field("name"), body={"name": " "}),
    req("12. Fin antes del inicio (400)", "POST", "projects", "owner", field("endDate"), body={"name": "X", "startDate": "2026-12-02", "endDate": "2026-12-01"}),
    req("13. Estado desconocido (400)", "GET", "projects?status=OTRO", "owner", field("status")),
    pay("14", "Monto 0 (422)", 0, problem(422, "AMOUNT_MUST_BE_POSITIVE")),
    pay("15", "Pago real con fecha futura (400)", 10, field("date"), date="2090-01-01"),
    req("16. Plan de pagos vacío (400)", "POST", PRJ + "/payment-plan", "owner", field("payments"), body={"accountId": V("bankId"), "payments": []}),
    req("17. VIEWER no crea (403)", "POST", "projects", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"name": "X"}),
    pay("18", "VIEWER no paga (403)", 10, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    req("19. Proyecto de otro espacio (404)", "GET", PRJ + "/summary", "viewer", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
    req("20. Espacio ajeno (403)", "GET", "projects", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    req("21. Sin X-Workspace-Id (400)", "GET", "projects", "owner", problem(400, "WORKSPACE_HEADER_REQUIRED"), ws=None),
    req("22. Sin sesión (401)", "GET", "projects", None, status(401)),
    req("23. Proyecto sin pagos", "POST", "projects", "owner", status(201) + "\n" + setvar("emptyId", "pm.response.json().id"), body={"name": "Temporal"}),
    req("24. Borrarlo (204)", "DELETE", "projects/{{emptyId}}", "owner", status(204)),
    req("25. Ya no existe (404)", "GET", "projects/{{emptyId}}", "owner", problem(404, "NOT_FOUND")),
    tx("26", "Tampoco se le pueden vincular movimientos (400)", field("projectId"), projectId=V("emptyId")),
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
names = ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken", "projectsCatId",
         "bankId", "usdId", "weddingId", "houseId", "areaId", "lightId", "floorId", "payId", "payMonth", "extraId", "plannedId", "emptyId"]
coll = {
  "info": {"name": "Finanzas API · Paso 8: Proyectos",
           "description": "Crea proyectos con áreas y trabajos, registra y programa pagos y comprueba estados y saldos. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, create, payments, planned, errors],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso8.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
