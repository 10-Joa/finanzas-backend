from comun import *

def save(name, path="id"): return "\n" + setvar(name, "pm.response.json().%s" % path)
def balance(n, label, account, amount):
    return req("%s. %s" % (n, label), "GET", "accounts/balances", "owner",
        status(200) + check("Saldo %s" % amount, "b.find(x => x.accountId === pm.collectionVariables.get('%s')).balance === %s" % (account, amount)))

RULE = {"name": "Mercado", "type": "EXPENSE", "amount": 400, "accountId": V("bankId"), "categoryId": V("foodId"), "startDate": "2030-01-01"}
prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 22, True),
    req("1. Mi espacio", "GET", "workspaces", "owner", status(200) + "\n" + setvar("wsId", "pm.response.json()[0].id"), ws=None),
    req("2. Banco con 5,000", "POST", "accounts", "owner", status(201) + save("bankId"), body={"name": "Banco", "type": "SAVINGS", "currency": "PEN", "openingBalance": 5000}),
    req("3. Tarjeta en soles que corta los 20", "POST", "accounts", "owner", status(201) + save("cardId"),
        body={"name": "Visa", "type": "CREDIT_CARD", "currency": "PEN", "creditLimit": 3000, "closingDay": 20, "dueDay": 15}),
    category(4, "Comida de la 22", "foodId"),
    req("5. Tipo de cambio", "POST", "exchange-rates", "owner", status(201), body={"fromCurrency": "USD", "toCurrency": "PEN", "date": "2025-01-01", "rate": 3.75}),
]}
weekly = {"name": "01 · Fijos semanales", "item": [
    req("6. Cada lunes", "POST", "recurring-rules", "owner", status(201) + save("ruleId") + check("Primer lunes de 2030", "b.nextRun === '2030-01-07' && b.dayOfWeek === 'MONDAY' && b.dayOfMonth === undefined"),
        body={**RULE, "dayOfWeek": "MONDAY"}),
    req("7. Pasa a cada mes", "PUT", "recurring-rules/{{ruleId}}", "owner", status(200) + check("El día 5", "b.nextRun === '2030-01-05' && b.dayOfMonth === 5 && b.dayOfWeek === undefined"),
        body={**RULE, "dayOfMonth": 5, "active": True}),
    req("8. Los dos días a la vez no", "POST", "recurring-rules", "owner", status(400) + check("VALIDATION_ERROR", "b.code === 'VALIDATION_ERROR'"), body={**RULE, "dayOfWeek": "MONDAY", "dayOfMonth": 5}),
    req("9. Ninguno tampoco", "POST", "recurring-rules", "owner", status(400) + check("VALIDATION_ERROR", "b.code === 'VALIDATION_ERROR'"), body=RULE),
]}
card = {"name": "02 · Una tarjeta en soles y dólares", "item": [
    req("10. Acepta dólares, y ya se debían 10", "PUT", "accounts/{{cardId}}/extra-currency", "owner", status(200) + save("usdId") + check("Unida a la tarjeta", "b.mainCardId === pm.collectionVariables.get('cardId') && b.currency === 'USD'"),
        body={"currency": "USD", "openingBalance": -10}),
    req("11. Una tercera moneda no", "PUT", "accounts/{{cardId}}/extra-currency", "owner", field("currency"), body={"currency": "EUR"}),
    req("12. Una cuenta de ahorro no", "PUT", "accounts/{{bankId}}/extra-currency", "owner", problem(422, "NOT_A_CREDIT_CARD"), body={"currency": "USD"}),
    req("13. Compra en soles", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", "2025-03-10", 850, "cardId", categoryId=V("foodId"))),
    req("14. Compra en dólares", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", "2025-03-12", 30, "usdId", categoryId=V("foodId"))),
    balance(15, "La deuda en soles", "cardId", -850), balance(16, "La deuda en dólares", "usdId", -40),
    req("17. Los movimientos de la tarjeta traen los dos", "GET", "transactions?accountId={{cardId}}", "owner", status(200) + check("Dos", "b.items.length === 2")),
    req("18. El estado de cuenta, con el total del banco", "PUT", "accounts/{{cardId}}/statements/2025-03", "owner", status(200) + check("1,010", "b.totalAmount === 1010 && b.extraAmount === 40"),
        body={"closingDate": "2025-03-20", "dueDate": "2025-04-15", "statementAmount": 850, "extraAmount": 40, "totalAmount": 1010}),
]}
PAY = {"fromAccountId": V("bankId"), "date": "2025-04-10", "amount": 860, "extraAmount": 40, "extraCost": 150, "interest": 10, "interestCategoryId": V("foodId"), "interestNote": "Intereses"}
KEY = {"Idempotency-Key": "pago-{{runId}}"}
pay = {"name": "03 · Pagarla", "item": [
    req("19. Si algo no vale, no se registra nada", "POST", "accounts/{{cardId}}/card-payments", "owner", field("extraCost"), body={k: v for k, v in PAY.items() if k != "extraCost"}),
    req("20. Desde la propia tarjeta no", "POST", "accounts/{{cardId}}/card-payments", "owner", field("fromAccountId"), body={**PAY, "fromAccountId": V("usdId")}),
    req("21. Intereses en una categoría que no existe: tampoco queda el pago", "POST", "accounts/{{cardId}}/card-payments", "owner", status(400), body={**PAY, "interestCategoryId": V("bankId")}),
    balance(22, "El banco sigue igual", "bankId", 5000),
    req("23. Las dos deudas y los intereses", "POST", "accounts/{{cardId}}/card-payments", "owner", status(201) + save("payId", "payment.id") + check("Los dos pagos", "b.payment.amount === 860 && b.extraPayment.toAmount === 40"), body=PAY, headers=KEY),
    req("24. Un reintento no paga dos veces", "POST", "accounts/{{cardId}}/card-payments", "owner", status(201) + check("El mismo", "b.payment.id === pm.collectionVariables.get('payId')"), body=PAY, headers=KEY),
    balance(25, "Salieron 1,010", "bankId", 3990), balance(26, "No se debe nada en soles", "cardId", 0), balance(27, "Ni en dólares", "usdId", 0),
    req("28. Un estado de cuenta con solo el total", "PUT", "accounts/{{cardId}}/statements/2025-03", "owner", status(200),
        body={"closingDate": "2025-03-20", "dueDate": "2025-04-15", "totalAmount": 1010}),
    req("29. El historial", "GET", "accounts/{{cardId}}/card-months", "owner", status(200) + check("13 periodos", "b.length === 13 && b[0].period > b[12].period")),
]}
recent = {"name": "04 · El historial de hace poco", "item": [
    req("30. Compra de hoy", "POST", "transactions", "owner", status(201), body=tx("EXPENSE", V("today"), 25, "usdId", categoryId=V("foodId")),
        pre="pm.collectionVariables.set('today', new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10));"),
    req("31. Está en el periodo abierto", "GET", "accounts/{{cardId}}/card-months", "owner", status(200) + check("25 dólares", "b[0].extraSpent === 25 && b[0].spent === 0")),
    req("32. La segunda moneda no se edita sola", "PUT", "accounts/{{usdId}}", "owner", status(400), body={"name": "Otra", "type": "CREDIT_CARD", "currency": "USD"}),
    req("33. Al archivar la tarjeta se archivan las dos", "DELETE", "accounts/{{cardId}}", "owner", status(204)),
    req("34. Las dos", "GET", "accounts?includeArchived=true", "owner", status(200) + check("Archivadas", "b.filter(x => x.name === 'Visa' && x.archived).length === 2")),
    req("35. Y vuelven juntas", "POST", "accounts/{{cardId}}/restore", "owner", status(200)),
    req("36. Activas", "GET", "accounts", "owner", status(200) + check("Dos", "b.filter(x => x.name === 'Visa').length === 2")),
]}
write(22, "Fijos semanales y tarjeta en dos monedas", "Gastos e ingresos que se repiten cada semana, y tarjetas con deuda en soles y en dólares.", [prep, weekly, card, pay, recent],
    ["runId", "ownerEmail", "ownerToken", "wsId", "bankId", "cardId", "usdId", "foodId", "ruleId", "payId", "today"], people=("owner",))
