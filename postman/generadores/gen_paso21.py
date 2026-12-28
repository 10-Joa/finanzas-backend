from comun import *

def save(name): return "\n" + setvar(name, "pm.response.json().id")
def edit(n, label, amount, version, tests, headers=None):
    body = tx("EXPENSE", "2026-12-05", amount, "cashId", categoryId=V("foodId"))
    if version is not None: body["version"] = version
    return req("%s. %s" % (n, label), "PUT", "transactions/{{txId}}", "owner", tests, body=body, headers=headers)

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 21, True),
    req("1. Mi espacio", "GET", "workspaces", "owner", status(200) + "\n" + setvar("wsId", "pm.response.json()[0].id"), ws=None),
    account(2, "Billetera", "cashId", "CASH"), account(3, "Dólares", "usdId", "SAVINGS", "USD"), account(4, "Visa dólares", "cardId", "CREDIT_CARD", "USD"),
    category(5, "Comida de la 21", "foodId"),
]}
editing = {"name": "01 · Dos personas editan lo mismo", "item": [
    req("6. Un gasto", "POST", "transactions", "owner", status(201) + save("txId") + check("Empieza en la versión 0", "b.version === 0"),
        body=tx("EXPENSE", "2026-12-05", 10, "cashId", categoryId=V("foodId"))),
    edit(7, "La primera en guardar", 20, 0, status(200) + check("Sube la versión", "b.version === 1")),
    edit(8, "La segunda no la pisa", 30, 0, problem(409, "TRANSACTION_CHANGED")),
    edit(9, "El aviso, en inglés", 30, 0, problem(409, "TRANSACTION_CHANGED") + check("En inglés", "b.detail.startsWith('This transaction changed')"), headers={"Accept-Language": "en"}),
    req("10. Quedó lo de la primera", "GET", "transactions/{{txId}}", "owner", status(200) + check("20", "b.amount === 20")),
    edit(11, "Sin versión, como antes", 40, None, status(200) + check("40", "b.amount === 40")),
]}
rate = {"name": "02 · El tipo de cambio que se escribe", "item": [
    req("12. Un proyecto", "POST", "projects", "owner", status(201) + save("projectId"), body={"name": "Casa"}),
    req("13. Pago en dólares sin tipo de cambio", "POST", "projects/{{projectId}}/payments", "owner", problem(422, "EXCHANGE_RATE_REQUIRED"), body={"amount": 100, "accountId": V("usdId")}),
    req("14. Con el tipo de cambio", "POST", "projects/{{projectId}}/payments", "owner", status(201), body={"amount": 100, "accountId": V("usdId"), "exchangeRate": 3.74}),
    req("15. Pagos acordados", "POST", "projects/{{projectId}}/payment-plan", "owner", status(201) + check("Dos", "b.length === 2"),
        body={"accountId": V("usdId"), "exchangeRate": 3.7, "payments": [{"amount": 50, "date": "2027-01-05"}, {"amount": 50, "date": "2027-02-05"}]}),
    req("16. Compra en cuotas con la tarjeta en dólares", "POST", "installment-plans", "owner", status(201) + save("planId"),
        body={"cardAccountId": V("cardId"), "description": "Laptop", "principalAmount": 300, "installmentsCount": 3, "firstDueDate": "2027-06-15", "registerPurchase": True,
              "categoryId": V("foodId"), "exchangeRate": 3.8}),
    req("17. La compra guardó el suyo", "GET", "transactions?accountId={{cardId}}", "owner", status(200) + check("3.8", "b.items[0].exchangeRate === 3.8 && b.items[0].amountBase === 1140")),
    req("18. Uno imposible", "POST", "projects/{{projectId}}/payments", "owner", field("exchangeRate"), body={"amount": 100, "accountId": V("usdId"), "exchangeRate": 12345678901}),
]}
limits = {"name": "03 · Lo que no cabe", "item": [
    req("19. Un cuerpo enorme se corta", "POST", "transactions", "owner", status(413),
        body={"note": "x" * 100}, pre="pm.request.body.raw = JSON.stringify({ note: 'x'.repeat(2 * 1024 * 1024) });"),
    req("20. El estado del servidor sin mirar la base", "GET", "me", "owner", status(200) + """
pm.sendRequest(pm.variables.get('serverUrl') + '/actuator/health/liveness', (error, response) => pm.test('Vivo', () => pm.expect(response.json().status).to.eql('UP')));""", ws=None),
]}
write(21, "Correcciones", "Editar sin pisar el cambio de otra persona, escribir el tipo de cambio en proyectos y cuotas, y los topes de tamaño.", [prep, editing, rate, limits],
    ["runId", "ownerEmail", "ownerToken", "wsId", "cashId", "usdId", "cardId", "foodId", "txId", "projectId", "planId"], people=("owner",))
