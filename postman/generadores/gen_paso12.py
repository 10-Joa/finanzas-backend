from comun import *

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 12, True), register("editor", "Beto Editor", 12), workspace(3),
    invite(4, "editor", "Beto", "EDITOR"), accept(5, "editor", "Beto"),
    req("6. Espacio personal de Beto", "GET", "workspaces", "editor", status(200) + "\n" + setvar("editorPersonalWsId", "pm.response.json().find(w => w.role === 'OWNER').id"), ws=None),
    category("7", "Comidas fuera", "foodId"),
]}
A = "accounts/{{bankId}}"
changes = {"name": "01 · Hacer cambios", "item": [
    req("1. Beto crea la cuenta «Banco»", "POST", "accounts", "editor", status(201) + "\n" + setvar("bankId", "pm.response.json().id") + "\n" + setvar("createRequestId", "pm.response.headers.get('X-Request-Id')"),
        body={"name": "Banco", "type": "SAVINGS", "currency": "PEN"}),
    req("2. Ana le cambia el nombre", "PUT", A, "owner", status(200), body={"name": "Banco sueldo", "type": "SAVINGS", "currency": "PEN"}),
    req("3. Guardarla igual no es un cambio", "PUT", A, "owner", status(200), body={"name": "Banco sueldo", "type": "SAVINGS", "currency": "PEN"}),
    req("4. Un gasto de 25", "POST", "transactions", "owner", status(201) + "\n" + setvar("txId", "pm.response.json().id"), body=tx("EXPENSE", "2025-04-01", 25, "bankId", categoryId=V("foodId"))),
    req("5. Corregir su monto", "PUT", "transactions/{{txId}}", "owner", status(200), body=tx("EXPENSE", "2025-04-01", 30, "bankId", categoryId=V("foodId"))),
    req("6. Ana cambia su nombre", "PUT", "me", "owner", status(200) + check("Sin espacios sobrantes", "b.name === 'Ana Torres'"), body={"name": " Ana Torres "}, ws=None),
    req("7. Los demás la ven con él", "GET", "workspaces/{{wsId}}/members", "editor", status(200) + check("Ana Torres", "b.some(m => m.name === 'Ana Torres' && m.role === 'OWNER')"), ws=None),
    req("8. Borrar el gasto", "DELETE", "transactions/{{txId}}", "owner", status(204)),
]}
WAIT = "setTimeout(() => {}, 700);   // el historial se guarda un instante después del cambio"
def log(n, label, query, *checks, tests=None, who="owner", ws="wsId", pre=None):
    return req("%s. %s" % (n, label), "GET", "audit-log" + query, who, tests or status(200) + "".join(check(*c) for c in checks), ws=ws, pre=pre)
history = {"name": "02 · Historial", "item": [
    log(1, "Los cambios de la cuenta", "?entity=account",
        ("Crear y editar, el último primero", "b.items.map(e => e.action).join() === 'UPDATE,CREATE'"),
        ("Qué cambió", "Object.keys(b.items[0].changes).join() === 'name' && b.items[0].changes.name.before === 'Banco' && b.items[0].changes.name.after === 'Banco sueldo'"),
        ("Quién y en qué petición", "b.items[0].userId !== b.items[1].userId && b.items[1].requestId === pm.collectionVariables.get('createRequestId') && b.items[1].entityId === pm.collectionVariables.get('bankId')"), pre=WAIT),
    log(2, "Los del movimiento", "?entity=transaction", ("Crear, corregir y borrar", "b.items.map(e => e.action).join() === 'DELETE,UPDATE,CREATE'"),
        ("Qué se corrigió, y de cuál se trata", "(c => c.amount.before === 25 && c.amount.after === 30 && c.date.before === '2025-04-01' && c.accountId.after === pm.collectionVariables.get('bankId'))(b.items[1].changes)")),
    log(3, "Quién entró al espacio", "?entity=member", ("Beto", "b.items.length === 1 && b.items[0].changes.role.after === 'EDITOR'")),
    log(4, "Todo, sin datos sensibles", "", ("Hay de varios tipos", "new Set(b.items.map(e => e.entity)).size >= 5"),
        ("Ni correos completos, ni enlaces, ni contraseñas", "!pm.response.text().includes(pm.collectionVariables.get('editorEmail')) && !/token|password|hash/i.test(pm.response.text())")),
    req("5. De dos en dos", "GET", "audit-log?limit=2", "owner", status(200) + "\n" + setvar("cursor", "pm.response.json().nextCursor") + "\n" + setvar("lastId", "pm.response.json().items[1].id") + check("Dos y hay más", "b.items.length === 2 && !!b.nextCursor")),
    log(6, "La página siguiente", "?limit=2&cursor={{cursor}}", ("Sigue donde quedó", "b.items.length === 2 && b.items[0].id < Number(pm.collectionVariables.get('lastId'))")),
]}
errors = {"name": "03 · Errores", "item": [
    log(1, "Solo el dueño lo ve", "", tests=problem(403, "ROLE_INSUFFICIENT"), who="editor"),
    log(2, "Cero por página", "?limit=0", tests=field("limit")),
    log(3, "Un cursor inventado", "?cursor=abc", tests=field("cursor")),
    log(4, "Cada espacio ve lo suyo", "?entity=account", ("Vacío", "b.items.length === 0"), who="editor", ws="editorPersonalWsId"),
    log(5, "Sin sesión", "", tests=status(401), who=None),
    req("6. Un nombre vacío", "PUT", "me", "owner", field("name"), body={"name": "  "}, ws=None),
    req("7. Cambiar el nombre sin sesión", "PUT", "me", None, problem(401, "AUTH_TOKEN_INVALID"), body={"name": "Ana"}, ws=None),
]}
write(12, "Historial de cambios", "Comprueba que cada cambio queda en el historial del espacio, quién lo hizo y que solo el dueño lo ve.", [prep, changes, history, errors],
    ["runId", "ownerEmail", "ownerToken", "editorEmail", "editorToken", "wsId", "editorInvite", "editorPersonalWsId", "foodId", "bankId", "createRequestId", "txId", "cursor", "lastId"], ("owner", "editor"))
