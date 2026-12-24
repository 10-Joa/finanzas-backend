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

def tx(typ, amount, account, **kw):
    b = {"date": kw.pop("date", V("today")), "type": typ, "amount": amount, "accountId": V(account)}
    if typ != "TRANSFER": b["categoryId"] = V(kw.pop("category", "foodId" if typ == "EXPENSE" else "salaryId"))
    for k, v in kw.items(): b[k] = v
    return b

def register(who, label, first=False):
    pre = ""
    if first:
        pre = """
pm.collectionVariables.set('runId', Date.now());
// «hoy» en el calendario de Lima (UTC-5, sin horario de verano), que es la zona de los espacios de esta colección
const lima = new Date(Date.now() - 5 * 3600 * 1000);
const day = (offset) => new Date(lima.getTime() + offset * 86400000).toISOString().slice(0, 10);
pm.collectionVariables.set('today', day(0)); pm.collectionVariables.set('tomorrow', day(1));
pm.collectionVariables.set('yesterday', day(-1)); pm.collectionVariables.set('lastWeek', day(-7)); pm.collectionVariables.set('monthAgo', day(-30));
"""
    pre += "pm.collectionVariables.set('%sEmail', '%s4.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken") + "\n" + setvar(who + "Id", "b.user.id"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def workspace(n, name, currency, var):
    return req("%s. Crear el espacio «%s» (%s)" % (n, name, currency), "POST", "workspaces", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": name, "baseCurrency": currency, "timezone": "America/Lima"}, ws=None)

def account(n, label, who, ws, var, body):
    return req("%s. Cuenta «%s»" % (n, label), "POST", "accounts", who, status(201) + "\n" + setvar(var, "pm.response.json().id"), body=body, ws=ws)

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    workspace("3", "Hogar", "PEN", "wsId"),
    req("4. Ana invita a Beto (VIEWER, sin correo)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    workspace("6", "Negocio", "USD", "ws2Id"),
    req("7. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("8a. Categoría «Comida»", "POST", "categories", "owner", status(201) + "\n" + setvar("foodId", "pm.response.json().id"), body={"name": "Comida", "kind": "EXPENSE"}),
    req("8b. Categoría «Sueldo»", "POST", "categories", "owner", status(201) + "\n" + setvar("salaryId", "pm.response.json().id"), body={"name": "Sueldo", "kind": "INCOME"}),
    account("9", "Mi efectivo (PEN)", "owner", "wsId", "cashId", {"name": "Mi efectivo", "type": "CASH", "currency": "PEN", "openingBalance": 1300}),
    account("10", "Interbank (PEN)", "owner", "wsId", "bankId", {"name": "Interbank", "type": "SAVINGS", "currency": "PEN", "openingBalance": 100}),
    account("11", "Interbank USD (USD)", "owner", "wsId", "usdId", {"name": "Interbank USD", "type": "SAVINGS", "currency": "USD", "openingBalance": 50}),
    account("12", "Caja de Negocio (USD)", "owner", "ws2Id", "ws2AccountId", {"name": "Caja", "type": "CASH", "currency": "USD"}),
]}

rates = {"name": "01 · Tipos de cambio", "item": [
    req("1. Sin tipos de cambio todavía (200)", "GET", "exchange-rates", "viewer", status(200) + "\npm.test('vacío', () => pm.expect(pm.response.json()).to.have.length(0));"),
    req("2. Guardar USD→PEN de hace una semana (201)", "POST", "exchange-rates", "owner", status(201) + "\npm.test('manual', () => { const b = pm.response.json(); pm.expect(b.source).to.eql('MANUAL'); pm.expect(b.rate).to.eql(3.7); pm.expect(b.fromCurrency).to.eql('USD'); });",
        body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("lastWeek"), "rate": 3.70}),
    req("3. Mismo par y día (409 RATE_ALREADY_EXISTS)", "POST", "exchange-rates", "owner", problem(409, "RATE_ALREADY_EXISTS"), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("lastWeek"), "rate": 3.80}),
    req("4. Monedas iguales (400)", "POST", "exchange-rates", "owner", problem(400, "VALIDATION_ERROR"), body={"fromCurrency": "USD", "toCurrency": "USD", "date": V("today"), "rate": 1}),
    req("5. Tasa en cero (400)", "POST", "exchange-rates", "owner", problem(400, "VALIDATION_ERROR"), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("today"), "rate": 0}),
    req("6. Moneda inválida (400)", "POST", "exchange-rates", "owner", problem(400, "VALIDATION_ERROR"), body={"fromCurrency": "DOLAR", "toCurrency": "PEN", "date": V("today"), "rate": 3}),
    req("7. Beto (VIEWER) intenta guardar (403 ROLE_INSUFFICIENT)", "POST", "exchange-rates", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("today"), "rate": 3.9}),
    req("8. Guardar USD→PEN de ayer (201)", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("yesterday"), "rate": 3.47}),
    req("9. Corregir el de ayer (200)", "PUT", "exchange-rates", "owner", status(200) + "\npm.test('3.74', () => pm.expect(pm.response.json().rate).to.eql(3.74));", body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("yesterday"), "rate": 3.74}),
    req("10. Lista: el más reciente primero (200)", "GET", "exchange-rates", "viewer", status(200) + "\npm.test('3.74 y luego 3.70', () => pm.expect(pm.response.json().map(r => r.rate)).to.eql([3.74, 3.7]));"),
    req("11. Filtrar por moneda (200)", "GET", "exchange-rates?from=USD&to=PEN", "viewer", status(200) + "\npm.test('2', () => pm.expect(pm.response.json()).to.have.length(2));"),
    req("12. Otro par sin datos (200)", "GET", "exchange-rates?from=EUR", "viewer", status(200) + "\npm.test('vacío', () => pm.expect(pm.response.json()).to.have.length(0));"),
    req("13. Los tipos de cambio son por espacio (200)", "GET", "exchange-rates", "owner", status(200) + "\npm.test('Negocio no ve los de Hogar', () => pm.expect(pm.response.json()).to.have.length(0));", ws="ws2Id"),
]}

mov = {"name": "02 · Movimientos", "item": [
    req("1. Registrar un egreso con Idempotency-Key (201)", "POST", "transactions", "owner", status(201) + """
const b = pm.response.json();
""" + setvar("txId", "b.id") + """
pm.test('datos del movimiento', () => {
  pm.expect(b.type).to.eql('EXPENSE'); pm.expect(b.status).to.eql('POSTED'); pm.expect(b.amount).to.eql(31.1); pm.expect(b.currency).to.eql('PEN');
  pm.expect(b.accountId).to.eql(pm.collectionVariables.get('cashId')); pm.expect(b.categoryId).to.eql(pm.collectionVariables.get('foodId'));
  pm.expect(b.createdBy).to.eql(pm.collectionVariables.get('ownerId')); pm.expect(b.version).to.eql(0);
  pm.expect(b.exchangeRate).to.be.undefined; pm.expect(b.amountBase).to.be.undefined; pm.expect(b.toAccountId).to.be.undefined;
});""", body=tx("EXPENSE", 31.10, "cashId", note="Mercado"), headers={"Idempotency-Key": "{{idemKey}}"},
        pre="pm.collectionVariables.set('idemKey', 'paso4-' + pm.collectionVariables.get('runId'));"),
    req("2. Reintento con la misma clave y cuerpo: devuelve el original (201)", "POST", "transactions", "owner", status(201) + "\npm.test('mismo id, no se duplicó', () => pm.expect(pm.response.json().id).to.eql(pm.collectionVariables.get('txId')));",
        body=tx("EXPENSE", 31.10, "cashId", note="Mercado"), headers={"Idempotency-Key": "{{idemKey}}"}),
    req("3. Misma clave con otro monto (409 IDEMPOTENCY_KEY_REUSED)", "POST", "transactions", "owner", problem(409, "IDEMPOTENCY_KEY_REUSED"),
        body=tx("EXPENSE", 99, "cashId", note="Mercado"), headers={"Idempotency-Key": "{{idemKey}}"}),
    req("4. Hay exactamente un movimiento (200)", "GET", "transactions", "owner", status(200) + "\npm.test('1 solo', () => pm.expect(pm.response.json().items).to.have.length(1));"),
    req("5. Monto cero (422 AMOUNT_MUST_BE_POSITIVE)", "POST", "transactions", "owner", problem(422, "AMOUNT_MUST_BE_POSITIVE"), body=tx("EXPENSE", 0, "cashId")),
    req("6. Monto negativo (422 AMOUNT_MUST_BE_POSITIVE)", "POST", "transactions", "owner", problem(422, "AMOUNT_MUST_BE_POSITIVE"), body=tx("EXPENSE", -5, "cashId")),
    req("7. Ingreso con categoría de egreso (422 CATEGORY_KIND_MISMATCH)", "POST", "transactions", "owner", problem(422, "CATEGORY_KIND_MISMATCH"), body=tx("INCOME", 100, "bankId", category="foodId")),
    req("8. Egreso sin categoría (400)", "POST", "transactions", "owner", problem(400, "VALIDATION_ERROR"), body={"date": V("today"), "type": "EXPENSE", "amount": 5, "accountId": V("cashId")}),
    req("9. Realizado con fecha futura (400)", "POST", "transactions", "owner", problem(400, "VALIDATION_ERROR"), body=tx("EXPENSE", 5, "cashId", date=V("tomorrow"))),
    req("10. Pendiente con fecha futura «Agua (aprox.)» (201)", "POST", "transactions", "owner", status(201) + "\n" + setvar("plannedId", "pm.response.json().id") + "\npm.test('PLANNED', () => pm.expect(pm.response.json().status).to.eql('PLANNED'));",
        body=tx("EXPENSE", 41.30, "cashId", date=V("tomorrow"), status="PLANNED", note="Agua (aprox.)")),
    req("11. Cuenta en USD sin tipo de cambio: usa el último guardado (201)", "POST", "transactions", "owner", status(201) + """
const b = pm.response.json();
pm.test('cambio de ayer (3.74) y equivalente en soles', () => { pm.expect(b.currency).to.eql('USD'); pm.expect(b.amount).to.eql(12); pm.expect(b.exchangeRate).to.eql(3.74); pm.expect(b.amountBase).to.eql(44.88); });""",
        body=tx("EXPENSE", 12, "usdId", note="Netflix")),
    req("12. Cuenta en USD con tipo de cambio explícito (201)", "POST", "transactions", "owner", status(201) + "\npm.test('12 x 3.80 = 45.60', () => { const b = pm.response.json(); pm.expect(b.exchangeRate).to.eql(3.8); pm.expect(b.amountBase).to.eql(45.6); });",
        body=tx("EXPENSE", 12, "usdId", exchangeRate=3.80)),
    req("13. USD con fecha anterior a todo tipo de cambio (422 EXCHANGE_RATE_REQUIRED)", "POST", "transactions", "owner", problem(422, "EXCHANGE_RATE_REQUIRED"), body=tx("EXPENSE", 12, "usdId", date=V("monthAgo"))),
    req("14. Cuenta en soles ignora un tipo de cambio enviado (201)", "POST", "transactions", "owner", status(201) + "\npm.test('sin cambio', () => { const b = pm.response.json(); pm.expect(b.exchangeRate).to.be.undefined; pm.expect(b.amountBase).to.be.undefined; });",
        body=tx("EXPENSE", 5, "cashId", exchangeRate=9.99)),
    req("15. Transferencia Interbank → Mi efectivo (201)", "POST", "transactions", "owner", status(201) + "\npm.test('sin categoría y con destino', () => { const b = pm.response.json(); pm.expect(b.type).to.eql('TRANSFER'); pm.expect(b.toAccountId).to.eql(pm.collectionVariables.get('cashId')); pm.expect(b.categoryId).to.be.undefined; });",
        body=tx("TRANSFER", 300, "bankId", toAccountId=V("cashId"))),
    req("16. Transferencia entre monedas sin monto de destino (422 TO_AMOUNT_REQUIRED)", "POST", "transactions", "owner", problem(422, "TO_AMOUNT_REQUIRED"), body=tx("TRANSFER", 374, "bankId", toAccountId=V("usdId"))),
    req("17. Transferencia entre monedas con monto de destino (201)", "POST", "transactions", "owner", status(201) + "\npm.test('entran 100 USD', () => pm.expect(pm.response.json().toAmount).to.eql(100));",
        body=tx("TRANSFER", 374, "bankId", toAccountId=V("usdId"), toAmount=100)),
    req("18. Transferencia a la misma cuenta (422 TRANSFER_SAME_ACCOUNT)", "POST", "transactions", "owner", problem(422, "TRANSFER_SAME_ACCOUNT"), body=tx("TRANSFER", 5, "cashId", toAccountId=V("cashId"))),
    req("19. Transferencia con categoría (400)", "POST", "transactions", "owner", problem(400, "VALIDATION_ERROR"), body={"date": V("today"), "type": "TRANSFER", "amount": 5, "accountId": V("cashId"), "toAccountId": V("bankId"), "categoryId": V("foodId")}),
    req("20. Cuenta de otro espacio (400)", "POST", "transactions", "owner", problem(400, "VALIDATION_ERROR"), body=tx("EXPENSE", 5, "ws2AccountId"),
        desc="La cuenta de «Negocio» no existe en «Hogar»."),
    req("21. Proyecto que no existe (400)", "POST", "transactions", "owner", problem(400, "VALIDATION_ERROR"), body=tx("EXPENSE", 5, "cashId", projectId="00000000-0000-4000-8000-000000000001"),
        desc="Aún no existe el módulo de proyectos: la base rechaza el proyecto por clave foránea y la API lo traduce a VALIDATION_ERROR (campo projectId). Si esto responde 500, la traducción de la clave foránea no está funcionando."),
    req("22. Beto (VIEWER) intenta registrar (403 ROLE_INSUFFICIENT)", "POST", "transactions", "viewer", problem(403, "ROLE_INSUFFICIENT"), body=tx("EXPENSE", 5, "cashId")),
    req("23. Detalle (200)", "GET", "transactions/{{txId}}", "viewer", status(200) + "\npm.test('el mismo', () => pm.expect(pm.response.json().id).to.eql(pm.collectionVariables.get('txId')));"),
    req("24. Detalle inexistente (404)", "GET", "transactions/00000000-0000-4000-8000-000000000000", "viewer", problem(404, "NOT_FOUND")),
    req("25. Editar el egreso (200)", "PUT", "transactions/{{txId}}", "owner", status(200) + "\npm.test('cambió y sube la versión', () => { const b = pm.response.json(); pm.expect(b.amount).to.eql(40); pm.expect(b.note).to.eql('Mercado grande'); pm.expect(b.version).to.eql(1); pm.expect(b.id).to.eql(pm.collectionVariables.get('txId')); });",
        body=tx("EXPENSE", 40, "cashId", note="Mercado grande")),
    req("26. Editar con monto cero (422)", "PUT", "transactions/{{txId}}", "owner", problem(422, "AMOUNT_MUST_BE_POSITIVE"), body=tx("EXPENSE", 0, "cashId")),
    req("27. Confirmar el pendiente: cuenta desde hoy (200)", "POST", "transactions/{{plannedId}}/confirm", "owner", status(200) + "\npm.test('POSTED y con fecha de hoy', () => { const b = pm.response.json(); pm.expect(b.status).to.eql('POSTED'); pm.expect(b.date).to.eql(pm.collectionVariables.get('today')); });",
        desc="La fecha original era mañana: un movimiento real no puede tener fecha futura, así que cuenta desde hoy."),
    req("28. Confirmar otra vez (422 TRANSACTION_NOT_PLANNED)", "POST", "transactions/{{plannedId}}/confirm", "owner", problem(422, "TRANSACTION_NOT_PLANNED")),
    req("29. Confirmar uno que no existe (404)", "POST", "transactions/00000000-0000-4000-8000-000000000000/confirm", "owner", problem(404, "NOT_FOUND")),
    req("30. Beto (VIEWER) intenta borrar (403)", "DELETE", "transactions/{{txId}}", "viewer", problem(403, "ROLE_INSUFFICIENT")),
    req("31. Borrar el egreso (204)", "DELETE", "transactions/{{txId}}", "owner", status(204)),
    req("32. Ya no existe (404)", "GET", "transactions/{{txId}}", "owner", problem(404, "NOT_FOUND")),
    req("33. Borrarlo otra vez (404)", "DELETE", "transactions/{{txId}}", "owner", problem(404, "NOT_FOUND")),
    req("34. Reintentar la clave de un movimiento borrado devuelve el original (201)", "POST", "transactions", "owner", status(201) + "\npm.test('no crea otro: sigue siendo el mismo id', () => pm.expect(pm.response.json().id).to.eql(pm.collectionVariables.get('txId')));",
        body=tx("EXPENSE", 31.10, "cashId", note="Mercado"), headers={"Idempotency-Key": "{{idemKey}}"}),
    req("35. El movimiento de Hogar no existe en «Negocio» (404)", "GET", "transactions/{{plannedId}}", "owner", problem(404, "NOT_FOUND"), ws="ws2Id"),
]}

lst = {"name": "03 · Listado, filtros y cursor", "item": [
    req("1. Primera página de 2 (200)", "GET", "transactions?limit=2", "viewer", status(200) + """
const b = pm.response.json();
pm.test('2 elementos y un cursor para seguir', () => { pm.expect(b.items).to.have.length(2); pm.expect(b.nextCursor).to.be.a('string'); });
""" + setvar("cursor1", "b.nextCursor") + "\n" + setvar("page1Ids", "JSON.stringify(b.items.map(t => t.id))") + """
pm.test('del más reciente al más antiguo', () => pm.expect(b.items[0].date >= b.items[1].date).to.eql(true));"""),
    req("2. Segunda página con el cursor (200)", "GET", "transactions?limit=2&cursor={{cursor1}}", "viewer", status(200) + """
const b = pm.response.json(); const first = JSON.parse(pm.collectionVariables.get('page1Ids'));
pm.test('no repite lo de la primera página', () => pm.expect(b.items.some(t => first.includes(t.id))).to.eql(false));
pm.test('trae más movimientos', () => pm.expect(b.items.length).to.be.above(0));"""),
    req("3. Pedir todo de una vez no trae cursor (200)", "GET", "transactions?limit=200", "viewer", status(200) + """
const b = pm.response.json();
pm.test('sin nextCursor', () => pm.expect(b.nextCursor).to.be.undefined);
pm.test('ordenado por fecha descendente', () => { for (let i = 1; i < b.items.length; i++) pm.expect(b.items[i - 1].date >= b.items[i].date).to.eql(true); });
pm.test('no incluye el borrado', () => pm.expect(b.items.some(t => t.id === pm.collectionVariables.get('txId'))).to.eql(false));"""),
    req("4. Solo transferencias (200)", "GET", "transactions?type=TRANSFER", "viewer", status(200) + "\npm.test('2 transferencias', () => { const b = pm.response.json(); pm.expect(b.items).to.have.length(2); pm.expect(b.items.every(t => t.type === 'TRANSFER')).to.eql(true); });"),
    req("5. Por cuenta: incluye las que la tienen de destino (200)", "GET", "transactions?accountId={{usdId}}", "viewer", status(200) + "\npm.test('los de la cuenta USD (origen o destino)', () => pm.expect(pm.response.json().items.length).to.be.above(2));"),
    req("6. Por categoría (200)", "GET", "transactions?categoryId={{salaryId}}", "viewer", status(200) + "\npm.test('sin ingresos', () => pm.expect(pm.response.json().items).to.have.length(0));"),
    req("7. Rango de fechas (200)", "GET", "transactions?from={{yesterday}}&to={{today}}", "viewer", status(200) + "\npm.test('todos dentro del rango', () => pm.expect(pm.response.json().items.every(t => t.date >= pm.collectionVariables.get('yesterday') && t.date <= pm.collectionVariables.get('today'))).to.eql(true));"),
    req("8. Rango al revés (422 INVALID_RANGE)", "GET", "transactions?from={{today}}&to={{lastWeek}}", "viewer", problem(422, "INVALID_RANGE")),
    req("9. Límite fuera de rango (400)", "GET", "transactions?limit=0", "viewer", problem(400, "VALIDATION_ERROR")),
    req("10. Cursor manipulado (400)", "GET", "transactions?cursor=basura", "viewer", problem(400, "VALIDATION_ERROR")),
    req("11. Tipo inválido (400)", "GET", "transactions?type=OTRO", "viewer", problem(400, "VALIDATION_ERROR")),
    req("12. Beto (VIEWER) ve los saldos de Hogar (200)", "GET", "accounts/balances", "viewer", status(200) + "\npm.test('las 3 cuentas de Hogar, con su equivalente en soles', () => { const b = pm.response.json(); pm.expect(b).to.have.length(3); pm.expect(b.every(a => a.balanceBase !== undefined)).to.eql(true); });"),
    req("13. «Negocio» no ve los movimientos de Hogar (200)", "GET", "transactions", "owner", status(200) + "\npm.test('vacío', () => pm.expect(pm.response.json().items).to.have.length(0));", ws="ws2Id"),
]}

sal = {"name": "04 · Saldos (espacio dedicado, números exactos)", "item": [
    workspace("1", "Saldos", "PEN", "ws3Id"),
    req("2a. Categoría «Comida»", "POST", "categories", "owner", status(201) + "\n" + setvar("food3Id", "pm.response.json().id"), body={"name": "Comida", "kind": "EXPENSE"}, ws="ws3Id"),
    req("2b. Categoría «Sueldo»", "POST", "categories", "owner", status(201) + "\n" + setvar("salary3Id", "pm.response.json().id"), body={"name": "Sueldo", "kind": "INCOME"}, ws="ws3Id"),
    account("3", "Efectivo 1000", "owner", "ws3Id", "cash3Id", {"name": "Efectivo", "type": "CASH", "currency": "PEN", "openingBalance": 1000}),
    account("4", "Banco 500", "owner", "ws3Id", "bank3Id", {"name": "Banco", "type": "SAVINGS", "currency": "PEN", "openingBalance": 500}),
    account("5", "Dólares 100", "owner", "ws3Id", "usd3Id", {"name": "Dólares", "type": "SAVINGS", "currency": "USD", "openingBalance": 100}),
    account("6", "Tarjeta", "owner", "ws3Id", "card3Id", {"name": "Tarjeta", "type": "CREDIT_CARD", "currency": "PEN", "closingDay": 20, "dueDay": 15, "creditLimit": 3000}),
    req("7. Tipo de cambio USD→PEN 3.74", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": V("today"), "rate": 3.74}, ws="ws3Id"),
    req("8. Ingreso al banco +200", "POST", "transactions", "owner", status(201), body=tx("INCOME", 200, "bank3Id", category="salary3Id"), ws="ws3Id"),
    req("9. Egreso del efectivo −50", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", 50, "cash3Id", category="food3Id"), ws="ws3Id"),
    req("10. Transferencia banco → efectivo 100", "POST", "transactions", "owner", status(201), body=tx("TRANSFER", 100, "bank3Id", toAccountId=V("cash3Id")), ws="ws3Id"),
    req("11. Transferencia banco (S/ 374) → dólares (US$ 100)", "POST", "transactions", "owner", status(201), body=tx("TRANSFER", 374, "bank3Id", toAccountId=V("usd3Id"), toAmount=100), ws="ws3Id"),
    req("12. Compra con tarjeta −850", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", 850, "card3Id", category="food3Id"), ws="ws3Id"),
    req("13. Pago de la tarjeta desde el banco 200 (transferencia)", "POST", "transactions", "owner", status(201), body=tx("TRANSFER", 200, "bank3Id", toAccountId=V("card3Id")), ws="ws3Id"),
    req("14. Egreso en dólares −US$ 10 (con tipo de cambio guardado)", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", 10, "usd3Id", category="food3Id"), ws="ws3Id"),
    req("15. Pendiente de S/ 999 (no debe contar)", "POST", "transactions", "owner", status(201) + "\n" + setvar("planned3Id", "pm.response.json().id"), body=tx("EXPENSE", 999, "cash3Id", category="food3Id", status="PLANNED"), ws="ws3Id"),
    req("16. Egreso de S/ 777 que luego se borra", "POST", "transactions", "owner", status(201) + "\n" + setvar("gone3Id", "pm.response.json().id"), body=tx("EXPENSE", 777, "cash3Id", category="food3Id"), ws="ws3Id"),
    req("17. Borrar el de S/ 777 (no debe contar)", "DELETE", "transactions/{{gone3Id}}", "owner", status(204), ws="ws3Id"),
    req("18. Saldos exactos (200)", "GET", "accounts/balances", "owner", status(200) + """
const b = pm.response.json(); const by = Object.fromEntries(b.map(a => [a.name, a]));
pm.test('orden de creación', () => pm.expect(b.map(a => a.name)).to.eql(['Efectivo', 'Banco', 'Dólares', 'Tarjeta']));
pm.test('Efectivo = 1000 − 50 + 100 = 1050 (sin el pendiente ni el borrado)', () => { pm.expect(by['Efectivo'].balance).to.eql(1050); pm.expect(by['Efectivo'].balanceBase).to.eql(1050); });
pm.test('Banco = 500 + 200 − 100 − 374 − 200 = 26', () => pm.expect(by['Banco'].balance).to.eql(26));
pm.test('Dólares = 100 + 100 − 10 = 190 y su equivalente 190 x 3.74 = 710.60', () => { pm.expect(by['Dólares'].balance).to.eql(190); pm.expect(by['Dólares'].currency).to.eql('USD'); pm.expect(by['Dólares'].balanceBase).to.eql(710.6); });
pm.test('Tarjeta = −850 + 200 = −650 (deuda 650)', () => { pm.expect(by['Tarjeta'].balance).to.eql(-650); pm.expect(by['Tarjeta'].debt).to.eql(650); });
pm.test('solo la tarjeta trae deuda', () => pm.expect(b.filter(a => a.debt !== undefined).map(a => a.name)).to.eql(['Tarjeta']));""", ws="ws3Id",
        desc="Los números se calculan en la base de datos: solo cuentan los movimientos confirmados y no borrados."),
    req("19. Confirmar el pendiente de 999 baja el efectivo (200)", "POST", "transactions/{{planned3Id}}/confirm", "owner", status(200), ws="ws3Id"),
    req("20. Efectivo = 1050 − 999 = 51 (200)", "GET", "accounts/balances", "owner", status(200) + "\npm.test('51', () => pm.expect(pm.response.json().find(a => a.name === 'Efectivo').balance).to.eql(51));", ws="ws3Id"),
    req("21. Borrar lo confirmado devuelve el efectivo a 1050 (204)", "DELETE", "transactions/{{planned3Id}}", "owner", status(204), ws="ws3Id"),
    req("22. Efectivo vuelve a 1050 (200)", "GET", "accounts/balances", "owner", status(200) + "\npm.test('1050', () => pm.expect(pm.response.json().find(a => a.name === 'Efectivo').balance).to.eql(1050));", ws="ws3Id"),
    req("23. Hay 4 cuentas activas (200)", "GET", "accounts/balances", "owner", status(200) + "\npm.test('4 cuentas activas', () => pm.expect(pm.response.json()).to.have.length(4));", ws="ws3Id"),
]}

iso = {"name": "05 · Cabecera y aislamiento", "item": [
    req("1. Movimientos sin X-Workspace-Id (400 WORKSPACE_HEADER_REQUIRED)", "GET", "transactions", "owner", problem(400, "WORKSPACE_HEADER_REQUIRED"), ws=None),
    req("2. Saldos sin X-Workspace-Id (400)", "GET", "accounts/balances", "owner", problem(400, "WORKSPACE_HEADER_REQUIRED"), ws=None),
    req("3. Movimientos de un espacio ajeno (403 NOT_A_MEMBER)", "GET", "transactions", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    req("4. Tipos de cambio sin sesión (401)", "GET", "exchange-rates", None, status(401)),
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
names = ["runId", "ownerEmail", "ownerToken", "ownerId", "viewerEmail", "viewerToken", "viewerId", "today", "tomorrow", "yesterday", "lastWeek", "monthAgo",
         "wsId", "ws2Id", "ws3Id", "viewerPersonalWsId", "inviteToken", "foodId", "salaryId", "cashId", "bankId", "usdId", "ws2AccountId", "idemKey", "txId", "plannedId",
         "cursor1", "page1Ids", "food3Id", "salary3Id", "cash3Id", "bank3Id", "usd3Id", "card3Id", "planned3Id", "gone3Id"]
coll = {
  "info": {"name": "Finanzas API · Paso 4: Movimientos, tipos de cambio y saldos",
           "description": "Prueba de los 9 endpoints de Transactions, Exchange Rates y Accounts/balances del módulo ledger. Ejecuta la colección COMPLETA y EN ORDEN con el Collection Runner: cada carpeta depende de las anteriores.\n\nLas fechas se calculan solas en el calendario de Lima (UTC-5). La carpeta 04 crea un espacio dedicado para comprobar saldos con números exactos.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, rates, mov, lst, sal, iso],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso4.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
