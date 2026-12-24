from comun import *

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 11, True), register("viewer", "Beto Visualizador", 11), workspace(3),
    invite(4, "viewer", "Beto", "VIEWER"), accept(5, "viewer", "Beto"),
    req("6. Espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + "\n" + setvar("viewerPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    account("7", "Banco", "bankId", "SAVINGS"), account("8", "Ahorros", "savingsId", "SAVINGS"), account("9", "Dólares", "usdId", "SAVINGS", "USD"),
    category("10", "Comidas fuera", "foodId"), category("11", "Honorarios", "incomeId", "INCOME"),
]}

def budget(n, label, tests, who="owner", **changes):
    body = {"categoryId": V("foodId"), "month": "2026-12", "limitAmount": 800}; body.update(changes)
    return req("%s. %s" % (n, label), "POST", "budgets", who, tests, body={k: v for k, v in body.items() if v is not None})
def lst(n, label, month, *checks): return req("%s. %s" % (n, label), "GET", "budgets?month=" + month, "viewer", status(200) + "".join(check(*c) for c in checks))

budgets = {"name": "01 · Presupuestos", "item": [
    budget(1, "800 al mes para comidas", status(201) + "\n" + setvar("budgetId", "pm.response.json().id") + check("Límite", "b.limitAmount === 800 && b.month === '2026-12'")),
    budget(2, "Subirlo a 900: es el mismo presupuesto", status(201) + check("Mismo id", "b.id === pm.collectionVariables.get('budgetId') && b.limitAmount === 900"), limitAmount=900),
    lst(3, "Diciembre tiene uno", "2026-12", ("Uno de 900", "b.length === 1 && b[0].limitAmount === 900")),
    lst(4, "Enero no tiene", "2027-01", ("Vacío", "b.length === 0")),
    req("5. Sin mes", "GET", "budgets", "viewer", field("month")),
    budget(6, "En una categoría de ingresos", problem(422, "CATEGORY_KIND_MISMATCH"), categoryId=V("incomeId")),
    budget(7, "Un límite negativo", field("limitAmount"), limitAmount=-1),
    budget(8, "Un mes que no existe", field("month"), month="2026-13"),
    budget(9, "VIEWER no lo cambia", problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    req("10. Desde otro espacio no existe", "DELETE", "budgets/{{budgetId}}", "viewer", problem(404, "NOT_FOUND"), ws="viewerPersonalWsId"),
    req("11. Borrarlo", "DELETE", "budgets/{{budgetId}}", "owner", status(204)),
    req("12. Otra vez", "DELETE", "budgets/{{budgetId}}", "owner", problem(404, "NOT_FOUND")),
]}

def upload(n, label, content, tests, who="owner", part="file", name="movimientos.csv"):
    r = req("%s. %s" % (n, label), "POST", "imports", who, tests)
    r["request"]["header"].append({"key": "Content-Type", "value": "multipart/form-data; boundary=limite-csv"})
    r["request"]["body"] = {"mode": "raw", "raw": "--limite-csv\r\nContent-Disposition: form-data; name=\"%s\"; filename=\"%s\"\r\nContent-Type: text/csv\r\n\r\n%s\r\n--limite-csv--\r\n" % (part, name, content)}
    return r
def counts(total, ok, dup, err): return check("%d filas: %d bien, %d repetidas, %d con error" % (total, ok, dup, err),
    "b.totalRows === %d && b.okRows === %d && b.duplicateRows === %d && b.errorRows === %d" % (total, ok, dup, err))
CSV = "\r\n".join(["fecha;tipo;cuenta;categoría;monto;moneda;nota;cuenta destino",
    "2025-03-01;Egreso;Banco;Comidas fuera;36,50;PEN;Almuerzo;", "02/03/2025;egreso;BANCO;comidas FUERA;1.234,50;;Cena;",
    "2025-03-03;Transferencia;Banco;;200;PEN;;Ahorros", "2025-03-04;Ingreso;Banco;Honorarios;500;PEN;Ya estaba;",
    "2025-03-05;Egreso;No existe;Comidas fuera;10;PEN;;", "2025-02-30;Egreso;Banco;Comidas fuera;10;PEN;;", "2025-03-06;Egreso;Dólares;Comidas fuera;10;PEN;;"])
def march(n, label, *checks): return req("%s. %s" % (n, label), "GET", "transactions?from=2025-03-01&to=2025-03-31", "viewer", status(200) + "".join(check(*c) for c in checks))
def batch(n, label, method, suffix, tests, who="owner", ws="wsId"): return req("%s. %s" % (n, label), method, "imports/{{batchId}}" + suffix, who, tests, ws=ws)

imports = {"name": "02 · Importar un CSV", "item": [
    req("1. Un movimiento que ya estaba", "POST", "transactions", "owner", status(201), body=tx("INCOME", "2025-03-04", 500, "bankId", categoryId=V("incomeId"), note="Ya estaba")),
    upload(2, "Subir 7 filas", CSV, status(201) + "\n" + setvar("batchId", "pm.response.json().id") + check("Previsualizado", "b.status === 'PREVIEWED' && b.fileName === 'movimientos.csv'") + counts(7, 3, 1, 3)),
    batch(3, "Ver fila por fila", "GET", "", status(200)
        + check("Estados", "b.rows.map(r => r.status).join() === 'OK,OK,OK,DUPLICATE,ERROR,ERROR,ERROR'")
        + check("Cada error dice el motivo", "b.rows[4].error.includes('No existe') && b.rows[5].error.includes('Fecha') && b.rows[6].error.includes('USD')")
        + check("Lo leído del archivo", "b.rows[0].index === 1 && b.rows[0].data.amount === '36,50' && b.rows[0].data.note === 'Almuerzo'"), who="viewer"),
    march(4, "Todavía no se creó nada", ("Solo el que ya estaba", "b.items.length === 1")),
    batch(5, "VIEWER no confirma", "POST", "/confirm", problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
    batch(6, "Desde otro espacio no existe", "GET", "", problem(404, "NOT_FOUND"), who="viewer", ws="viewerPersonalWsId"),
    batch(7, "Confirmar", "POST", "/confirm", status(200) + check("Confirmado", "b.status === 'CONFIRMED'") + counts(7, 3, 1, 3)),
    batch(8, "Confirmar otra vez", "POST", "/confirm", problem(409, "IMPORT_INVALID_STATE")),
    march(9, "Se crearon los 3 buenos", ("Cuatro en total", "b.items.length === 4"), ("1.234,50 son mil doscientos", "b.items.some(t => t.amount === 1234.5 && t.date === '2025-03-02')"),
        ("La transferencia", "b.items.some(t => t.type === 'TRANSFER' && t.amount === 200)")),
    req("10. Guardar el id de uno importado", "GET", "transactions?from=2025-03-01&to=2025-03-01", "owner", status(200) + "\n" + setvar("importedId", "pm.response.json().items[0].id")),
    upload(11, "Subir lo mismo: todo está repetido", CSV, status(201) + "\n" + setvar("secondBatchId", "pm.response.json().id") + counts(7, 0, 4, 3)),
    req("12. Descartarlo sin confirmar", "DELETE", "imports/{{secondBatchId}}", "owner", status(204)),
    batch(13, "Deshacer el primero", "DELETE", "", status(204)),
    batch(14, "Deshacer otra vez", "DELETE", "", problem(409, "IMPORT_INVALID_STATE")),
    march(15, "Queda solo el que ya estaba", ("Uno", "b.items.length === 1")),
]}

files = {"name": "03 · Archivos que no sirven", "item": [
    upload(1, "Sin el campo file", CSV, field("file"), part="otro"),
    upload(2, "Sin la columna cuenta", "fecha,monto\r\n2025-03-01,5", field("file") + check("Dice cuál falta", "JSON.stringify(b).includes('cuenta')")),
    upload(3, "Solo la cabecera", "fecha,monto,cuenta", field("file")),
    upload(4, "Un PDF con nombre .csv", "%PDF-1.7\x00\x01\x02", problem(422, "FILE_TYPE_NOT_ALLOWED")),
    upload(5, "VIEWER no importa", CSV, problem(403, "ROLE_INSUFFICIENT"), who="viewer"),
]}

T = "transactions/{{txId}}"
restore = {"name": "04 · Deshacer el borrado de un movimiento", "item": [
    req("1. Un gasto de 25", "POST", "transactions", "owner", status(201) + "\n" + setvar("txId", "pm.response.json().id"), body=tx("EXPENSE", "2025-04-01", 25, "bankId", categoryId=V("foodId"), note="Pan")),
    req("2. Sin borrar no hay nada que restaurar", "POST", T + "/restore", "owner", problem(404, "NOT_FOUND")),
    req("3. Borrarlo", "DELETE", T, "owner", status(204)),
    req("4. VIEWER no lo restaura", "POST", T + "/restore", "viewer", problem(403, "ROLE_INSUFFICIENT")),
    req("5. Restaurarlo", "POST", T + "/restore", "owner", status(200) + check("Tal como estaba", "b.id === pm.collectionVariables.get('txId') && b.amount === 25 && b.note === 'Pan'")),
    req("6. Vuelve a estar", "GET", T, "viewer", status(200)),
    req("7. Uno de una importación deshecha no se restaura suelto", "POST", "transactions/{{importedId}}/restore", "owner", problem(409, "TRANSACTION_NOT_RESTORABLE")),
]}

write(11, "Presupuestos e importación", "Comprueba los presupuestos, la importación de movimientos desde un CSV y restaurar un movimiento borrado.", [prep, budgets, imports, files, restore],
    ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerInvite", "viewerPersonalWsId", "bankId", "savingsId", "usdId",
     "foodId", "incomeId", "budgetId", "batchId", "secondBatchId", "importedId", "txId"])
