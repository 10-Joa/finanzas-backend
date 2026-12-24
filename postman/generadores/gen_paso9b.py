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
    pre += "pm.collectionVariables.set('%sEmail', '%s9b.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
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

def get(n, label, path, checks, who="viewer"): return req("%s. %s" % (n, label), "GET", path, who, status(200) + "".join(check(*c) for c in checks))
# Meses desde hoy (Lima = UTC-5), siempre en el día 1
MONTHS = r"""
const inMonths = n => { const d = new Date(Date.now() - 5 * 3600e3); return new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + n, 1)).toISOString().slice(0, 10); };"""

def give(n, label, amount, tests, src=None, dst=None, who="owner", g="goalId", key=None, **kw):
    b = {"amount": amount}
    if src: b["fromAccountId"] = V(src)
    if dst: b["toAccountId"] = V(dst)
    b.update(kw)
    r = req("%s. %s" % (n, label), "POST", "savings/goals/{{%s}}/contributions" % g, who, tests, body=b)
    if key: r["request"]["header"].append({"key": "Idempotency-Key", "value": key})
    return r

def pre(r, script):
    r.setdefault("event", []).append(ev("prerequest", script))
    return r

forecast = {"name": "01 · Avance, simulador y plazos", "item": [
    pre(req("1. Meta de 120,000 para dentro de 60 meses", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("goalId", "pm.response.json().id"),
        body={"name": "Casa propia", "status": "ACTIVE", "targetAmount": 120000, "targetDate": "{{in60}}", "datePrecision": "MONTH"}), MONTHS + '\npm.collectionVariables.set("in60", inMonths(60));'),
    give("2", "Aportar 8000", 8000, status(201)),
    get("3", "Avance: a tu ritmo real", G + "/progress", [("Falta 112,000 (6.7 %)", "b.remaining === 112000 && b.progressPct === 6.7"), ("Promedio de 6 meses", "b.averageMonthly === 1333.33"),
        ("112,000 ÷ 1,333.33 = 85 meses", "b.monthsToGoal === 85"), ("Necesita 1,866.67 al mes: no llega a tiempo", "b.requiredMonthly === 1866.67 && b.onTrack === false")]),
    req("4. Simulador: 1500 al mes", "GET", G + "/projection?monthly=1500", "viewer", status(200) + MONTHS + check("75 meses", "b.months === 75") + check("La fecha es dentro de 75 meses", "b.estimatedDate === inMonths(75)") + check("Para llegar a tiempo", "b.requiredMonthlyForTargetDate === 1866.67")),
    get("5", "Opciones por plazo y un plazo libre", G + "/term-options?years=6.5", [("Siete plazos", "b.options.map(o => o.years).join() === '1,2,3,5,7,10,15'"), ("5 años: 1,866.67", "b.options[3].requiredMonthly === 1866.67"),
        ("Con tu promedio de 1,333.33 caben los plazos de 10 y 15 años", "b.options.map(o => o.reachable).join() === 'false,false,false,false,false,true,true'"), ("6.5 años", "b.custom.requiredMonthly === 1435.9")]),
    get("6", "Sin plazo libre no viene custom", G + "/term-options", [("Sin custom", "!('custom' in b)")]),
    req("7. Planificar 2000 al mes, con 5 % de rendimiento", "PUT", G, "owner", status(200), body={"name": "Casa propia", "targetAmount": 120000, "plannedMonthly": 2000, "expectedReturnRate": 0.05}),
    get("8", "Avance con lo planificado", G + "/progress", [("Con rendimiento son 51 meses, no 56", "b.monthsToGoal === 51"), ("Sin fecha objetivo no hay «a tiempo»", "!('onTrack' in b) && !('requiredMonthly' in b)")]),
    get("9", "Un aporte mínimo: no se alcanza", G + "/projection?monthly=0.01", [("Sin meses ni fecha", "b.monthly === 0.01 && !('months' in b) && !('estimatedDate' in b)")]),
]}

delete = {"name": "02 · Borrar un aporte apuntado por error", "item": [
    give("1", "Apuntar 500 por error", 500, status(201) + "\n" + setvar("wrongId", "pm.response.json().id")),
    req("2. VIEWER no lo borra (403)", "DELETE", G + "/contributions/{{wrongId}}", "viewer", problem(403, "ROLE_INSUFFICIENT")),
    req("3. Borrarlo (204)", "DELETE", G + "/contributions/{{wrongId}}", "owner", status(204)),
    get("4", "Vuelve a 8000", G, [("8000", "b.saved === 8000")]),
    req("5. Borrarlo otra vez (404)", "DELETE", G + "/contributions/{{wrongId}}", "owner", problem(404, "NOT_FOUND")),
    give("6", "Un aporte real de 100", 100, status(201) + "\n" + setvar("realId", "pm.response.json().id") + "\n" + setvar("txId", "pm.response.json().transactionId"), src="bankId", dst="savingsId"),
    req("7. Ese no se borra por aquí (400)", "DELETE", G + "/contributions/{{realId}}", "owner", field("contributionId")),
    req("8. Se borra con su movimiento (204)", "DELETE", "transactions/{{txId}}", "owner", status(204)),
    get("9", "También se fue de la meta", G, [("8000", "b.saved === 8000")]),
]}

# Un WebP válido de 1x1 cuyos bytes son todos ASCII: cabe en el JSON y no hay que elegir un archivo a mano.
WEBP = "RIFF\x16\0\0\0WEBPVP8L\x09\0\0\0/\0\0\0\0\x28\x40\x44\x04\0"

def upload(n, label, content, tests, who="owner", part="file"):
    r = req("%s. %s" % (n, label), "POST", G + "/cover", who, tests)
    r["request"]["header"] = [h for h in r["request"]["header"] if h["key"].lower() != "content-type"] + [{"key": "Content-Type", "value": "multipart/form-data; boundary=limite-foto"}]
    r["request"]["body"] = {"mode": "raw", "raw": "--limite-foto\r\nContent-Disposition: form-data; name=\"%s\"; filename=\"foto.webp\"\r\nContent-Type: image/webp\r\n\r\n%s\r\n--limite-foto--\r\n" % (part, content)}
    return r

def cover(n, label, tests, who="viewer", ws="wsId"): return req("%s. %s" % (n, label), "GET", G + "/cover", who, tests, ws=ws)

unchanged = cover("6", "Con el ETag guardado: 304 sin contenido", status(304))
unchanged["request"]["header"].append({"key": "If-None-Match", "value": "{{etag}}"})

photo = {"name": "03 · Foto de la meta", "item": [
    cover("1", "Todavía no hay (404)", problem(404, "NOT_FOUND")),
    upload("2", "Subir la foto", WEBP, status(200) + "\n" + setvar("coverUrl", "pm.response.json().coverUrl") + check("La meta trae su dirección", "b.coverUrl.includes('/cover?v=')")),
    cover("3", "Verla", status(200) + "\n" + setvar("etag", "pm.response.headers.get('ETag')") + """
pm.test("Es un WebP", () => pm.expect(pm.response.headers.get("Content-Type")).to.eql("image/webp"));
pm.test("Llega entera (30 bytes)", () => pm.expect(pm.response.responseSize).to.eql(30));"""),
    upload("4", "Reemplazarla", WEBP, status(200) + check("La dirección cambia", "b.coverUrl !== pm.collectionVariables.get('coverUrl')")),
    cover("5", "Ver la nueva, con otro ETag", status(200) + """
pm.test("Otro ETag", () => pm.expect(pm.response.headers.get("ETag")).to.not.eql(pm.collectionVariables.get("etag")));""" + "\n" + setvar("etag", "pm.response.headers.get('ETag')")),
    unchanged,
    upload("7", "Un texto con nombre de foto (422)", "hola", problem(422, "FILE_TYPE_NOT_ALLOWED")),
    pre(upload("8", "Más de 5 MB (422)", "{{big}}", problem(422, "FILE_TOO_LARGE")), 'pm.variables.set("big", "x".repeat(5 * 1024 * 1024 + 1));'),
    pre(upload("9", "Mucho más de 5 MB (422)", "{{big}}", problem(422, "FILE_TOO_LARGE")), 'pm.variables.set("big", "x".repeat(8 * 1024 * 1024));'),
    upload("10", "Sin el campo file (400)", WEBP, field("file"), part="otro"),
    upload("11", "VIEWER no sube (403)", WEBP, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    cover("12", "La foto sigue ahí", status(200)),
    cover("13", "Desde otro espacio (404)", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
    cover("14", "Sin sesión (401)", status(401), who=None),
]}

errors = {"name": "04 · Errores", "item": [
    req("1. Una idea, sin monto", "POST", "savings/goals", "owner", status(201) + "\n" + setvar("ideaId", "pm.response.json().id"), body={"name": "Laptop"}),
    req("2. Su avance no tiene proyección", "GET", "savings/goals/{{ideaId}}/progress", "viewer", status(200) + check("Solo ahorrado y promedio", "Object.keys(b).sort().join() === 'averageMonthly,saved'")),
    req("3. Simular sin monto (422)", "GET", "savings/goals/{{ideaId}}/projection?monthly=100", "viewer", problem(422, "GOAL_NO_TARGET")),
    req("4. Plazos sin monto (422)", "GET", "savings/goals/{{ideaId}}/term-options", "viewer", problem(422, "GOAL_NO_TARGET")),
    req("5. Aporte 0 (400)", "GET", G + "/projection?monthly=0", "viewer", field("monthly")),
    req("6. Sin monthly (400)", "GET", G + "/projection", "viewer", problem(400, "BAD_REQUEST")),
    req("7. Plazo de 200 años (400)", "GET", G + "/term-options?years=200", "viewer", field("years")),
    req("8. Avance desde otro espacio (404)", "GET", G + "/progress", "viewer", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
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
         "bankId", "savingsId", "usdId", "in60", "goalId", "ideaId", "wrongId", "realId", "txId", "coverUrl", "etag"]
coll = {
  "info": {"name": "Finanzas API · Paso 9B: Avance, simulador y foto de las metas",
           "description": "Comprueba el avance, el simulador, las opciones por plazo, el borrado de aportes de seguimiento y la foto. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, forecast, delete, photo, errors],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso9b.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
