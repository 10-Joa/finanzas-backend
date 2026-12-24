import json, re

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
    pre = "names.forEach(name => pm.collectionVariables.set(name, ''));\npm.collectionVariables.set('runId', Date.now());\n" if first else ""
    if first: pre = "// Una corrida nueva no reutiliza nada de la anterior\nconst names = __NAMES__;\n" + pre
    pre += "pm.collectionVariables.set('%sEmail', '%s10.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def account(n, label, var, typ, currency="PEN"):
    return req("%s. Cuenta «%s» (%s)" % (n, label, currency), "POST", "accounts", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": label, "type": typ, "currency": currency})

def category(n, label, var, kind="EXPENSE"):
    return req("%s. Categoría «%s»" % (n, label), "POST", "categories", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"), body={"name": label, "kind": kind})

def check(label, cond): return "\npm.test('%s', () => { const b = pm.response.json(); pm.expect(%s).to.be.true; });" % (label, cond)
def field(name): return problem(400, "VALIDATION_ERROR") + check("Señala el campo " + name, "b.errors.some(e => e.field === '%s')" % name)

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Hogar»", "POST", "workspaces", "owner", status(201) + "\n__NAMES__.slice(__NAMES__.indexOf('wsId')).forEach(name => pm.collectionVariables.set(name, ''));   // lo demás era del espacio anterior\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Hogar", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    account("7", "Banco", "bankId", "SAVINGS"),
    account("8", "Visa", "cardId", "CREDIT_CARD"),
    account("9", "Dólares", "usdId", "SAVINGS", "USD"),
    category("10", "Comidas fuera", "foodId"),
    category("11", "Gimnasio 10", "gymId"),
    category("12", "Honorarios", "incomeId", "INCOME"),
]}

G = "savings/goals/{{goalId}}"
def goal(n, label, checks): return req("%s. %s" % (n, label), "GET", G, "owner", status(200) + "".join(check(*c) for c in checks))

def get(n, label, path, checks, who="viewer"): return req("%s. %s" % (n, label), "GET", path, who, status(200) + "".join(check(*c) for c in checks))
# Meses desde hoy (Lima = UTC-5), siempre en el día 1
MONTHS = r"""
const inMonths = n => { const d = new Date(Date.now() - 5 * 3600e3); return new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + n, 1)).toISOString().slice(0, 10); };"""

def move(n, label, body, tests=""): return req("%s. %s" % (n, label), "POST", "transactions", "owner", status(201) + tests, body=body)
def row(name): return "b.rows.find(r => r.name === '%s')" % name

categories = {"name": "01 · Gasto por categoría", "item": [
    move("1", "8,880 en comidas repartidos en 6 meses (agosto)", tx("EXPENSE", "2025-08-10", 8000, "bankId", categoryId=V("foodId"))),
    move("2", "Y en noviembre", tx("EXPENSE", "2025-11-30", 880, "bankId", categoryId=V("foodId"))),
    move("3", "1,500 en diciembre de 2025", tx("EXPENSE", "2025-12-10", 1500, "bankId", categoryId=V("foodId"))),
    move("4", "Compra de 400 con la tarjeta", tx("EXPENSE", "2025-12-11", 400, "cardId", categoryId=V("gymId"))),
    move("5", "Pago de 300 a la tarjeta", tx("TRANSFER", "2025-12-20", 300, "bankId", toAccountId=V("cardId"))),
    get("6", "Diciembre comparado con su promedio", "reports/by-category?from=2025-12-01&to=2025-12-31&compare=avg6m", [
        ("Comidas: 1,500 contra 1,480 = +1.35 %", row("Comidas fuera") + ".amount === 1500 && " + row("Comidas fuera") + ".average === 1480 && " + row("Comidas fuera") + ".variationPct === 1.35"),
        ("Al pagar, la compra con tarjeta no está y sí el pago", "b.rows.map(r => r.name).join() === 'Comidas fuera,Pago de tarjetas'"),
        ("El pago no tiene categoría ni variación (antes no hubo)", "!('categoryId' in b.rows[1]) && b.rows[1].amount === 300 && b.rows[1].average === 0 && !('variationPct' in b.rows[1])")]),
    get("7", "Suma lo mismo que el mensual", "reports/monthly?from=2025-12-01&to=2025-12-31", [("1,800", "b.months[0].expense === 1800")]),
    get("8", "Sin comparar", "reports/by-category?from=2025-12-01&to=2025-12-31", [("Sin promedio", "b.rows.length === 2 && b.rows.every(r => !('average' in r))")]),
    get("9", "Lo comprado con tarjeta", "reports/card-purchases-by-category?from=2025-12-01&to=2025-12-31", [("Solo 400 del gimnasio", "b.rows.length === 1 && b.rows[0].name === 'Gimnasio 10' && b.rows[0].amount === 400")]),
    get("10", "Sin fechas: el mes en curso, vacío", "reports/by-category", [("Sin filas", "b.rows.length === 0")]),
]}

THIS = "{{thisMonth}}"; PREV = "{{lastMonth}}"; NEXT = "{{nextMonth}}"
netsavings = {"name": "02 · Ahorro neto", "item": [
    move("1", "Ingreso de 4,200 el mes pasado", tx("INCOME", PREV, 4200, "bankId", categoryId=V("incomeId"))),
    move("2", "Gasto de 3,490 el mes pasado", tx("EXPENSE", PREV, 3490, "bankId", categoryId=V("foodId"))),
    move("3", "Ingreso de 1,000 este mes", tx("INCOME", THIS, 1000, "bankId", categoryId=V("incomeId"))),
    req("4. Los últimos 3 meses", "GET", "reports/net-savings?months=3", "viewer", status(200) + MONTHS
        + check("Del más antiguo al actual", "b.months.map(m => m.month).join() === [-2, -1, 0].map(n => inMonths(n).slice(0, 7)).join()")
        + check("0, 710 y 1,000", "b.months.map(m => m.net).join() === '0,710,1000'")
        + check("Promedio 570 y tasa 32.88 %", "b.average === 570 && b.savingsRate === 0.3288")),
    get("5", "Por defecto, 6 meses", "reports/net-savings", [("Seis", "b.months.length === 6")]),
]}

commitments = {"name": "03 · Compromisos próximos", "item": [
    move("1", "Pago programado de 500 el mes que viene", tx("EXPENSE", NEXT, 500, "bankId", categoryId=V("foodId"), status="PLANNED")),
    move("2", "Un ingreso programado no es un compromiso", tx("INCOME", NEXT, 9999, "bankId", categoryId=V("incomeId"), status="PLANNED")),
    req("3. Compra en 3 cuotas de 189 con la tarjeta", "POST", "installment-plans", "owner", status(201),
        body={"cardAccountId": V("cardId"), "description": "Laptop", "principalAmount": 567, "installmentsCount": 3, "interestType": "NONE", "firstDueDate": NEXT}),
    req("4. Gimnasio: 90 al mes desde el mes que viene", "POST", "recurring-rules", "owner", status(201),
        body={"name": "Gimnasio", "type": "EXPENSE", "amount": 90, "accountId": V("bankId"), "categoryId": V("gymId"), "dayOfMonth": 5, "startDate": NEXT}),
    req("5. Los próximos 3 meses", "GET", "reports/commitments?months=3", "viewer", status(200) + MONTHS
        + check("Desde el mes en curso", "b.months.map(m => m.month).join() === [0, 1, 2].map(n => inMonths(n).slice(0, 7)).join()")
        + check("Este mes, nada", "b.months[0].total === 0")
        + check("El siguiente: 189 + 500 + 90 = 779", "b.months[1].installments === 189 && b.months[1].plannedPayments === 500 && b.months[1].recurring === 90 && b.months[1].total === 779")
        + check("El otro: 189 + 90 = 279", "b.months[2].total === 279")),
    req("6. Suscripción de 10 dólares al mes", "POST", "recurring-rules", "owner", status(201),
        body={"name": "Música", "type": "EXPENSE", "amount": 10, "accountId": V("usdId"), "categoryId": V("gymId"), "dayOfMonth": 5, "startDate": NEXT}),
    req("7. Sin tipo de cambio no se puede sumar (422)", "GET", "reports/commitments", "viewer", problem(422, "EXCHANGE_RATE_REQUIRED")),
    req("8. Registrar 3.75", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": THIS, "rate": 3.75}),
    get("9", "Ahora sí: 90 + 37.50", "reports/commitments", [("127.5 al mes en recurrentes", "b.months.length === 3 && b.months[1].recurring === 127.5 && b.months[2].recurring === 127.5")]),
]}

def csv(n, label, path, tests, who="viewer", ws="wsId"): return req("%s. %s" % (n, label), "GET", path, who, tests, ws=ws, headers={"Accept": "text/csv"})
export = {"name": "04 · Exportar a CSV", "item": [
    move("1", "Una nota con comas, comillas y salto de línea", tx("EXPENSE", "2024-05-01", 12.5, "bankId", categoryId=V("foodId"), note='Pan, "queso"\ny leche')),
    move("2", "Una nota que parece una fórmula, en dólares", tx("EXPENSE", "2024-05-02", 10, "usdId", categoryId=V("gymId"), note="=1+1", exchangeRate=3.7)),
    move("3", "Una transferencia", tx("TRANSFER", "2024-05-03", 100, "bankId", toAccountId=V("cardId"))),
    csv("4", "Descargar mayo de 2024 (en Postman: Send and Download)", "reports/export.csv?from=2024-05-01&to=2024-05-31", status(200) + r"""
const text = pm.response.text().replace(/^\uFEFF/, "");
pm.test("Es un CSV para descargar", () => { pm.expect(pm.response.headers.get("Content-Type")).to.include("text/csv"); pm.expect(pm.response.headers.get("Content-Disposition")).to.eql('attachment; filename="movimientos_2024-05-01_2024-05-31.csv"'); });
pm.test("Cabecera", () => pm.expect(text.split("\r\n")[0]).to.eql("fecha,tipo,estado,cuenta,categoría,monto,moneda,tipo de cambio,monto en moneda base,nota,proyecto,cuenta destino"));
pm.test("Comas, comillas y saltos de línea", () => pm.expect(text).to.include('2024-05-01,Egreso,Registrado,Banco,Comidas fuera,12.50,PEN,,12.50,"Pan, ""queso""\ny leche",,\r\n'));
pm.test("La fórmula queda como texto", () => pm.expect(text).to.include("2024-05-02,Egreso,Registrado,Dólares,Gimnasio 10,10.00,USD,3.70000000,37.00,'=1+1,,\r\n"));
pm.test("La transferencia lleva su destino", () => pm.expect(text).to.include("2024-05-03,Transferencia,Registrado,Banco,,100.00,PEN,,100.00,,,Visa\r\n"));"""),
    csv("5", "Un mes sin movimientos: solo la cabecera", "reports/export.csv?from=2023-01-01&to=2023-01-31", status(200) + """
pm.test("Una línea", () => pm.expect(pm.response.text().trim().split("\\r\\n").length).to.eql(1));"""),
    csv("6", "Fechas al revés (422), también si se pide CSV", "reports/export.csv?from=2024-05-02&to=2024-05-01", problem(422, "INVALID_RANGE")),
    csv("7", "Sin sesión (401)", "reports/export.csv", status(401), who=None),
    csv("8", "Sin ser miembro (403)", "reports/export.csv", problem(403, "NOT_A_MEMBER"), who="owner", ws="viewerPersonalWsId"),
]}

# Un WebP válido de 1x1 cuyos bytes son todos ASCII: cabe en el JSON y no hay que elegir un archivo a mano.
WEBP = "RIFF\x16\0\0\0WEBPVP8L\x09\0\0\0/\0\0\0\0\x28\x40\x44\x04\0"

def upload(n, label, content, tests, who="owner", part="file"):
    r = req("%s. %s" % (n, label), "POST", G + "/cover", who, tests)
    r["request"]["header"] = [h for h in r["request"]["header"] if h["key"].lower() != "content-type"] + [{"key": "Content-Type", "value": "multipart/form-data; boundary=limite-foto"}]
    r["request"]["body"] = {"mode": "raw", "raw": "--limite-foto\r\nContent-Disposition: form-data; name=\"%s\"; filename=\"foto.webp\"\r\nContent-Type: image/webp\r\n\r\n%s\r\n--limite-foto--\r\n" % (part, content)}
    return r

def cover(n, label, tests, method="GET", who="owner"): return req("%s. %s" % (n, label), method, G + "/cover", who, tests)
photo = {"name": "05 · Quitar la foto de una meta", "item": [
    req("1. Meta «Viaje»", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("goalId", "pm.response.json().id"), body={"name": "Viaje"}),
    cover("2", "Sin foto no hay nada que quitar (404)", problem(404, "NOT_FOUND"), "DELETE"),
    upload("3", "Subir la foto", WEBP, status(200) + check("Tiene foto", "'coverUrl' in b")),
    cover("4", "VIEWER no la quita (403)", problem(403, "ROLE_INSUFFICIENT"), "DELETE", "viewer"),
    cover("5", "Quitarla (204)", status(204), "DELETE"),
    cover("6", "Ya no está (404)", problem(404, "NOT_FOUND")),
    get("7", "La meta sigue, sin foto", G, [("Sin coverUrl", "b.name === 'Viaje' && !('coverUrl' in b)")]),
]}

errors = {"name": "06 · Errores", "item": [
    req("1. Comparar con otra cosa (400)", "GET", "reports/by-category?compare=avg3m", "viewer", field("compare")),
    req("2. 25 meses de ahorro neto (400)", "GET", "reports/net-savings?months=25", "viewer", field("months")),
    req("3. 0 meses de compromisos (400)", "GET", "reports/commitments?months=0", "viewer", field("months")),
    req("4. Fechas al revés (422)", "GET", "reports/card-purchases-by-category?from=2025-12-02&to=2025-12-01", "viewer", problem(422, "INVALID_RANGE")),
    req("5. Fecha inválida (400)", "GET", "reports/by-category?from=2025-13-01", "viewer", status(400)),
    req("6. Desde otro espacio no se ve nada", "GET", "reports/by-category?from=2025-12-01&to=2025-12-31", "viewer", status(200) + check("Vacío", "b.rows.length === 0"), ws="viewerPersonalWsId"),
]}

# Script previo de CADA petición (no de la colección, para no depender de que Postman ejecute los scripts generales).
DATES = {"lastMonth": -1, "thisMonth": 0, "nextMonth": 1}
def date_script(name):
    return '''(function () {   // día 1 del mes, en Lima (UTC-5)
  const d = new Date(Date.now() - 5 * 3600e3);
  const value = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + (%d), 1)).toISOString().slice(0, 10);
  pm.variables.set('%s', value);
  pm.collectionVariables.set('%s', value);
})();''' % (DATES[name], name, name)

# Si falta un dato, dice qué petición lo guarda en vez de recibir un 400 sin explicación
def needs_script(needs): return '''(function () {
  const source = %s;
  const missing = Object.keys(source).filter(name => !pm.collectionVariables.get(name));
  if (missing.length) { throw new Error('Antes envía: ' + missing.map(name => source[name]).join('; ')); }
})();''' % json.dumps(needs, ensure_ascii=False)

# El token dura 15 minutos: si venció, inicia sesión otra vez y sigue con los mismos datos
def token_script(who): return '''(function () {
  const payload = JSON.parse(atob(pm.collectionVariables.get('%s').split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
  if (payload.exp * 1000 > Date.now() + 5000) { return; }
  pm.sendRequest({
    url: pm.variables.get('baseUrl') + '/auth/login', method: 'POST', header: { 'Content-Type': 'application/json' },
    body: { mode: 'raw', raw: JSON.stringify({ email: pm.collectionVariables.get('%s'), password: 'MiClave2026' }) }
  }, (error, response) => {
    if (error || response.code !== 200) { throw new Error('No se pudo renovar la sesión; empieza de nuevo desde la carpeta 00.'); }
    pm.collectionVariables.set('%s', response.json().accessToken);
  });
})();''' % (who + "Token", who + "Email", who + "Token")

names = ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken",
         "bankId", "cardId", "usdId", "foodId", "gymId", "incomeId", "lastMonth", "thisMonth", "nextMonth", "goalId"]
folders = [prep, categories, netsavings, commitments, export, photo, errors]
sources = {}
for f in folders:
    for item in f["item"]:
        tests = "\n".join(line for e in item["event"] if e["listen"] == "test" for line in e["script"]["exec"])
        code = re.search(r"Estado (\d+)", tests).group(1)
        if "(%s)" % code not in item["name"] and "(%s)," % code not in item["name"]:
            item["name"] += " (%s)" % code   # todos los títulos dicen qué debe responder
        for name in re.findall(r"collectionVariables\.set\('(\w+)'", tests):
            sources.setdefault(name, "«%s» de la carpeta %s" % (item["name"], f["name"][:2]))
for f in folders:
    for item in f["item"]:
        if item["name"].startswith("Registrar a "): continue
        used = set(re.findall(r"\{\{(\w+)\}\}", json.dumps(item["request"])))
        scripts = [date_script(n) for n in DATES if n in used] + [needs_script({n: sources[n] for n in names if n in used and n in sources})]
        scripts += [token_script(who) for who in ("owner", "viewer") if who + "Token" in used]
        item["event"].insert(0, ev("prerequest", "\n".join(scripts)))
coll = {
  "info": {"name": "Finanzas API · Paso 10: Reportes completos y exportación",
           "description": "Comprueba el gasto por categoría, el ahorro neto, los compromisos, las compras con tarjeta, el CSV y quitar la foto de una meta. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una. El número entre paréntesis de cada título es la respuesta esperada. Si el token vence, se renueva solo.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": folders,
}
for item in prep["item"]:
    for e in item["event"]:
        e["script"]["exec"] = [line.replace("__NAMES__", json.dumps([n for n in names if n not in DATES])) for line in e["script"]["exec"]]
json.dump(coll, open("finanzas-paso10.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
