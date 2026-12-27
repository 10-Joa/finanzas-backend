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
    pre += "pm.collectionVariables.set('%sEmail', '%s7.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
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

def plan(card="visaId", amount=3400, count=6, **kw):
    b = {"cardAccountId": V(card), "description": "Laptop", "principalAmount": amount, "installmentsCount": count, "firstDueDate": "2027-01-15"}
    b.update(kw)
    return b

def pay(n, label, plan_var, number, amount, tests, source="bankId", who="owner", **kw):
    b = {"fromAccountId": V(source), "actualAmount": amount}; b.update(kw)
    r = req("%s. %s" % (n, label), "POST", "installment-plans/{{%s}}/installments/%s/pay" % (plan_var, number), who, tests, body=b)
    r["request"]["body"]["raw"] = r["request"]["body"]["raw"].replace('"#', "{{").replace('#"', "}}")   # "#var#" = número en variable
    return r

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Crear el espacio «Cuotas»", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Cuotas", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    req("4. Ana invita a Beto (VIEWER)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), body={"email": V("viewerEmail"), "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta", "POST", "invitations/accept", "viewer", status(200), body={"token": V("inviteToken")}, ws=None),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    req("7a. Categoría «Compras»", "POST", "categories", "owner", status(201) + "\n" + setvar("shopId", "pm.response.json().id"), body={"name": "Compras", "kind": "EXPENSE"}),
    req("7b. Categoría «Intereses y comisiones»", "POST", "categories", "owner", status(201) + "\n" + setvar("interestId", "pm.response.json().id"), body={"name": "Intereses y comisiones", "kind": "EXPENSE"}),
    req("8. Cuenta «Banco» con 10000", "POST", "accounts", "owner", status(201) + "\n" + setvar("bankId", "pm.response.json().id"),
        body={"name": "Banco", "type": "SAVINGS", "currency": "PEN", "openingBalance": 10000}),
    account("9", "Visa", "visaId", "CREDIT_CARD"),
    account("10", "Master", "masterId", "CREDIT_CARD"),
    account("11", "Visa Dólares", "usdCardId", "CREDIT_CARD", "USD"),
]}

create = {"name": "01 · Crear un plan sin interés", "item": [
    req("1. Laptop: 3400 en 6 cuotas, registrando la compra", "POST", "installment-plans", "owner", status(201) + "\n" + setvar("planId", "pm.response.json().id")
        + check("Cinco de 566.67 y una de 566.65", "b.installments.map(i => i.estimatedAmount).join() === '566.67,566.67,566.67,566.67,566.67,566.65'")
        + check("Vencen el 15 de cada mes", "b.installments[0].dueDate === '2027-01-15' && b.installments[5].dueDate === '2027-06-15'")
        + check("Activo, sin interés, todo pendiente", "b.status === 'ACTIVE' && b.interestType === 'NONE' && b.pendingPrincipal === 3400 && b.installments.every(i => i.status === 'PENDING')"),
        body=plan(registerPurchase=True, categoryId=V("shopId"))),
    balances("2", "La compra es un solo egreso en la tarjeta", {"Visa": -3400, "Banco": 10000}),
    req("3. Detalle (Beto, VIEWER)", "GET", "installment-plans/{{planId}}", "viewer", status(200) + check("6 cuotas", "b.installments.length === 6")),
    req("4. Listar", "GET", "installment-plans", "viewer", status(200) + check("Un plan", "b.length === 1 && b[0].description === 'Laptop'")),
    req("5. Buscar el movimiento de la compra (200)", "GET", "transactions?accountId={{visaId}}&limit=200", "owner", status(200) + "\n" + setvar("purchaseId", "pm.response.json().items[0].id")
        + check("Un egreso de 3400", "b.items.length === 1 && b.items[0].type === 'EXPENSE' && b.items[0].amount === 3400")),
    req("6. No se puede borrar con el plan activo (409)", "DELETE", "transactions/{{purchaseId}}", "owner", problem(409, "TRANSACTION_IN_USE")),
    balances("7", "La compra sigue contando (200)", {"Visa": -3400, "Banco": 10000}),
]}

payments = {"name": "02 · Pagar, equivocarse y deshacer", "item": [
    pay("1", "Cuota 1 con 570.10", "planId", 1, 570.10, status(200) + "\n" + setvar("paymentId", "pm.response.json().paymentTransactionId")
        + check("PAID con el monto real", "b.status === 'PAID' && b.actualAmount === 570.1 && b.estimatedAmount === 566.67")),
    req("2. Movimientos: transferencia de 566.67 e intereses de 3.43", "GET", "transactions?accountId={{bankId}}&limit=200", "owner", status(200)
        + check("Dos movimientos", "b.items.length === 2")
        + check("566.67 a la tarjeta", "b.items.some(t => t.type === 'TRANSFER' && t.amount === 566.67 && t.toAccountId === pm.collectionVariables.get('visaId'))")
        + check("3.43 en «Intereses y comisiones»", "b.items.some(t => t.type === 'EXPENSE' && t.amount === 3.43 && t.categoryId === pm.collectionVariables.get('interestId'))")),
    balances("3", "Saldos después de pagar", {"Visa": -2833.33, "Banco": 9429.9}),
    pay("4", "Pagarla otra vez (409)", "planId", 1, 570.10, problem(409, "INSTALLMENT_ALREADY_PAID")),
    req("5. Borrar un plan con pagos (409)", "DELETE", "installment-plans/{{planId}}", "owner", problem(409, "PLAN_HAS_PAYMENTS")),
    req("6. Deshacer: borrar el movimiento del pago (204)", "DELETE", "transactions/{{paymentId}}", "owner", status(204)),
    req("7. La cuota vuelve a pendiente", "GET", "installment-plans/{{planId}}", "owner", status(200)
        + check("PENDING y sin monto real", "b.installments[0].status === 'PENDING' && !('actualAmount' in b.installments[0]) && b.pendingPrincipal === 3400")),
    balances("8", "Y los intereses también se deshicieron", {"Visa": -3400, "Banco": 10000}),
    pay("9", "Pagarla bien, sin intereses", "planId", 1, 566.67, status(200)),
    balances("10", "Saldos", {"Visa": -2833.33, "Banco": 9433.33}),
]}

rate = {"name": "03 · Plan con interés hasta terminarlo", "item": [
    req("1. Televisor: 1000 en 3 cuotas al 24 % anual", "POST", "installment-plans", "owner", status(201) + "\nconst p = pm.response.json();\n" + setvar("ratePlanId", "p.id")
        + "".join("\n" + setvar("fee%d" % k, "p.installments[%d].estimatedAmount" % (k - 1)) for k in (1, 2, 3))
        + check("Cuota fija de 345.46", "b.installments[0].estimatedAmount === 345.46 && b.installments[1].estimatedAmount === 345.46")
        + check("RATE 0.24; el pendiente es solo capital", "b.interestType === 'RATE' && b.annualRate === 0.24 && b.pendingPrincipal === 1000"),
        body=plan("masterId", 1000, 3, description="Televisor", interestType="RATE", annualRate=0.24, registerPurchase=True, categoryId=V("shopId"), purchaseDate="2026-12-01")),
    pay("2", "Cuota 1", "ratePlanId", 1, "#fee1#", status(200)),
    pay("3", "Cuota 2", "ratePlanId", 2, "#fee2#", status(200)),
    pay("4", "Cuota 3", "ratePlanId", 3, "#fee3#", status(200)),
    req("5. El plan terminó", "GET", "installment-plans/{{ratePlanId}}", "owner", status(200) + check("DONE y nada pendiente", "b.status === 'DONE' && b.pendingPrincipal === 0")),
    balances("6", "La deuda de la tarjeta queda en cero", {"Master": 0}),
    req("7. Terminado el plan, la tarjeta se puede borrar (204)", "DELETE", "accounts/{{masterId}}", "owner", status(204)),
    req("8. Sin saber la tasa: 3400 en 6, el banco dice «unos 603 al mes»", "POST", "installment-plans", "owner", status(201) + "\n" + setvar("approxPlanId", "pm.response.json().id")
        + check("Las 6 cuotas se estiman en 603", "b.installments.every(i => i.estimatedAmount === 603)")
        + check("El capital pendiente sigue siendo 3400", "b.pendingPrincipal === 3400"),
        body=plan(description="Refrigeradora", estimatedInstallment=603)),
    pay("9", "Se pagó 610", "approxPlanId", 1, 610, status(200)),
    req("10. El interés sale de la resta: 610 − 566.67 = 43.33", "GET", "transactions?accountId={{bankId}}&limit=200", "owner", status(200)
        + check("566.67 a la tarjeta y 43.33 de intereses", "b.items.filter(t => t.note.includes('Refrigeradora')).map(t => t.amount).sort((x, y) => x - y).join() === '43.33,566.67'")),
    req("11. La compra del televisor, con el plan terminado", "GET", "transactions?accountId={{masterId}}&limit=200", "owner", status(200)
        + "\n" + setvar("ratePurchaseId", "pm.response.json().items.find(t => t.type === 'EXPENSE').id")),
    req("12. Tampoco se puede borrar (409)", "DELETE", "transactions/{{ratePurchaseId}}", "owner", problem(409, "TRANSACTION_IN_USE")),
]}

usage = {"name": "04 · Tarjeta en uso y otra moneda", "item": [
    req("1. Borrar la Visa (409)", "DELETE", "accounts/{{visaId}}", "owner", problem(409, "ACCOUNT_IN_USE")),
    req("2. Celular: 300 USD en 3 cuotas", "POST", "installment-plans", "owner", status(201) + "\n" + setvar("usdPlanId", "pm.response.json().id"),
        body=plan("usdCardId", 300, 3, description="Celular")),
    req("3. Cambiar la moneda de esa tarjeta (409)", "PUT", "accounts/{{usdCardId}}", "owner", problem(409, "ACCOUNT_IN_USE"),
        body={"name": "Visa Dólares", "type": "CREDIT_CARD", "currency": "PEN"}),
    pay("4", "Pagar 102 USD desde soles sin tipo de cambio (422)", "usdPlanId", 1, 102, problem(422, "EXCHANGE_RATE_REQUIRED")),
    pay("5", "Con tipo de cambio 3.75", "usdPlanId", 1, 102, status(200) + "\n" + setvar("usdPaymentId", "pm.response.json().paymentTransactionId"), exchangeRate=3.75),
    req("6. Salen 375 PEN y entran 100 USD", "GET", "transactions/{{usdPaymentId}}", "owner", status(200) + check("375 → 100", "b.amount === 375 && b.toAmount === 100")),
    req("7. Plan sin pagos, registrando la compra (201)", "POST", "installment-plans", "owner", status(201) + "\n" + setvar("freshPlanId", "pm.response.json().id"), body=plan(amount=90, count=3, description="Audífonos", registerPurchase=True, categoryId=V("shopId"))),
    req("8. Borrarlo (204)", "DELETE", "installment-plans/{{freshPlanId}}", "owner", status(204)),
    req("9. Ya no existe (404)", "GET", "installment-plans/{{freshPlanId}}", "owner", problem(404, "NOT_FOUND")),
    req("10. Su compra se conserva (200)", "GET", "transactions?accountId={{visaId}}&limit=200", "owner", status(200)
        + "\n" + setvar("freshPurchaseId", "pm.response.json().items.find(t => t.type === 'EXPENSE' && t.amount === 90).id")),
    req("11. Sin el plan, la compra ya se puede borrar (204)", "DELETE", "transactions/{{freshPurchaseId}}", "owner", status(204)),
]}

def bad(n, label, tests, body, who="owner", **kw): return req("%s. %s" % (n, label), "POST", "installment-plans", who, tests, body=body, **kw)
errors = {"name": "05 · Errores, roles y aislamiento", "item": [
    bad(1, "Sobre una cuenta que no es tarjeta (422)", problem(422, "NOT_A_CREDIT_CARD"), plan("bankId")),
    bad(2, "0 cuotas (400)", field("installmentsCount"), plan(count=0)),
    bad(3, "1.00 en 60 cuotas (400)", field("installmentsCount"), plan(amount=1, count=60)),
    bad(4, "Monto 0 (422)", problem(422, "AMOUNT_MUST_BE_POSITIVE"), plan(amount=0)),
    bad(5, "RATE sin tasa (400)", field("annualRate"), plan(interestType="RATE")),
    bad(6, "Tasa 24 en vez de 0.24 (400)", field("annualRate"), plan(interestType="RATE", annualRate=24)),
    bad(7, "Registrar la compra sin categoría (400)", field("categoryId"), plan(registerPurchase=True)),
    bad(8, "VIEWER no crea (403)", problem(403, "ROLE_INSUFFICIENT"), plan(), who="viewer"),
    pay("9", "VIEWER no paga (403)", "planId", 2, 10, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    pay("10", "Cuota que no existe (404)", "planId", 99, 10, problem(404, "NOT_FOUND")),
    pay("11", "Fecha futura (400)", "planId", 2, 10, field("date"), date="2090-01-01"),
    pay("12", "Desde la misma tarjeta (422)", "planId", 2, 10, problem(422, "TRANSFER_SAME_ACCOUNT"), source="visaId"),
    req("13. Los pagos fallidos no dejaron nada", "GET", "installment-plans/{{planId}}", "owner", status(200) + check("Solo la cuota 1 pagada", "b.installments.filter(i => i.status === 'PAID').length === 1")),
    bad(14, "Sin X-Workspace-Id (400)", problem(400, "WORKSPACE_HEADER_REQUIRED"), plan(), ws=None),
    req("15. Espacio ajeno (403)", "GET", "installment-plans", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId"),
    req("16. Plan de otro espacio (404)", "GET", "installment-plans/{{planId}}", "viewer", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
    req("17. Sin sesión (401)", "GET", "installment-plans", None, status(401)),
    bad(18, "Cuota aproximada menor que el capital (400)", field("estimatedInstallment"), plan(estimatedInstallment=500)),
    bad(19, "Tasa y cuota aproximada a la vez (400)", field("estimatedInstallment"), plan(interestType="RATE", annualRate=0.24, estimatedInstallment=603)),
]}

def mark(n, label, number, body, tests, who="owner", plan_var="markPlanId"):
    return req("%s. %s" % (n, label), "PUT", "installment-plans/{{%s}}/installments/%s/paid" % (plan_var, number), who, tests, body=body)
marks = {"name": "06 · Cuotas dentro del pago de la tarjeta", "item": [
    account("1", "Tarjeta", "markCardId", "CREDIT_CARD"),
    req("2. Tablet: 300 en 3 cuotas", "POST", "installment-plans", "owner", status(201) + "\n" + setvar("markPlanId", "pm.response.json().id"),
        body=plan("markCardId", 300, 3, description="Tablet")),
    mark(3, "Marcar la cuota 1 sin pago", 1, {"paid": True}, status(200) + check("Pagada, sin movimiento", "b.status === 'PAID' && b.paidSeparately === false && !b.paymentTransactionId")),
    req("4. La tarjeta no se movió", "GET", "transactions?accountId={{markCardId}}", "owner", status(200) + check("Sin movimientos", "b.items.length === 0")),
    mark(5, "Otra vez (409)", 1, {"paid": True}, problem(409, "INSTALLMENT_ALREADY_PAID")),
    mark(6, "Vuelve a pendiente", 1, {"paid": False}, status(200) + check("Pendiente", "b.status === 'PENDING'")),
    req("7. Pagar la tarjeta: 210", "POST", "transactions", "owner", status(201) + "\n" + setvar("markPaymentId", "pm.response.json().id"),
        body=tx("TRANSFER", "2026-01-10", 210, "bankId", toAccountId=V("markCardId"))),
    mark(8, "Cuota 1 en ese pago, con 10 de interés", 1, {"paid": True, "actualAmount": 110, "paymentTransactionId": V("markPaymentId")}, status(200)),
    mark(9, "Cuota 2 en el mismo pago", 2, {"paid": True, "paymentTransactionId": V("markPaymentId")}, status(200)),
    balances("10", "A la tarjeta entran 210 y le cargan 10", {"Tarjeta": 200}),
    req("11. Borrar el pago (204)", "DELETE", "transactions/{{markPaymentId}}", "owner", status(204)),
    req("12. Las dos cuotas vuelven a pendientes", "GET", "installment-plans/{{markPlanId}}", "owner", status(200) + check("Ninguna pagada", "b.installments.every(i => i.status === 'PENDING')")),
    balances("13", "Y el interés se quitó", {"Tarjeta": 0}),
    mark(14, "Un pago que no es de esta tarjeta (400)", 1, {"paid": True, "paymentTransactionId": V("usdPaymentId")}, field("paymentTransactionId")),
    mark(15, "La que tiene su propio pago (409)", 1, {"paid": False}, problem(409, "INSTALLMENT_PAID_SEPARATELY"), plan_var="usdPlanId"),
    mark(16, "VIEWER no marca (403)", 1, {"paid": True}, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    mark(17, "Sin decir si está pagada (400)", 1, {}, field("paid")),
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
names = ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerPersonalWsId", "inviteToken", "shopId", "interestId",
         "bankId", "visaId", "masterId", "usdCardId", "planId", "purchaseId", "freshPurchaseId", "paymentId", "ratePlanId", "ratePurchaseId", "fee1", "fee2", "fee3", "approxPlanId", "usdPlanId", "usdPaymentId", "freshPlanId", "markCardId", "markPlanId", "markPaymentId"]
coll = {
  "info": {"name": "Finanzas API · Paso 7: Compras en cuotas",
           "description": "Crea planes con y sin interés, paga cuotas, deshace un pago y comprueba los saldos al céntimo. Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, create, payments, rate, usage, errors, marks],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso7.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
