from comun import *

D = "me/deletion"
def ask(n, label, who, tests, spaces=None, password="MiClave2026"):
    b = {"password": password}
    if spaces is not None: b["spaces"] = spaces
    return req("%s. %s" % (n, label), "POST", D, who, tests, body=b, ws=None)
def login(n, label, who): return req("%s. %s" % (n, label), "POST", "auth/login", None, status(200) + "\n" + setvar(who + "Token", "pm.response.json().accessToken"), body={"email": V(who + "Email"), "password": "MiClave2026"}, ws=None)
def give(to): return [{"workspaceId": V("wsId"), "action": "TRANSFER", "newOwnerId": V(to)}]
drop = [{"workspaceId": V("wsId"), "action": "DELETE"}]
planned = check("Trae la fecha, dentro de 14 días", "Math.abs(new Date(b.deletionAt) - Date.now() - 14 * 864e5) < 6e5")
def spaces(n, label, who, cond): return req("%s. %s" % (n, label), "GET", "workspaces", who, status(200) + check("Hogar", cond), ws=None)

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 17, True), register("viewer", "Beto Visualizador", 17), workspace(3),
    invite(4, "viewer", "Beto", "VIEWER"), accept(5, "viewer", "Beto"),
    req("6. Quién es Beto", "GET", "me", "viewer", status(200) + "\n" + setvar("viewerId", "pm.response.json().id") + check("Sin fecha", "!('deletionAt' in b)"), ws=None),
]}
errors = {"name": "01 · Lo que no se acepta", "item": [
    ask(1, "Otra contraseña", "owner", problem(422, "CURRENT_PASSWORD_INCORRECT"), drop, "OtraClave2026"),
    ask(2, "Sin contraseña", "owner", field("password"), drop, ""),
    ask(3, "Sin decidir sobre «Hogar», que tiene más miembros", "owner", problem(422, "SPACE_DECISION_REQUIRED")),
    ask(4, "Pasarlo a alguien que no es miembro", "owner", problem(404, "MEMBER_NOT_FOUND"), [{"workspaceId": V("wsId"), "action": "TRANSFER", "newOwnerId": "00000000-0000-4000-8000-000000000001"}]),
    ask(5, "Pasarlo sin decir a quién", "owner", field("spaces"), [{"workspaceId": V("wsId"), "action": "TRANSFER"}]),
    ask(6, "Beto decide sobre un espacio que no es suyo", "viewer", problem(403, "ROLE_INSUFFICIENT"), drop),
    req("7. Sin sesión", "POST", D, None, problem(401, "AUTH_TOKEN_INVALID"), body={"password": "MiClave2026"}, ws=None),
]}
plan = {"name": "02 · Pedirlo y arrepentirse", "item": [
    ask(1, "Eliminar la cuenta y «Hogar» para todos", "owner", status(200) + planned, drop),
    req("2. Su sesión se cerró", "GET", "me", "owner", problem(401, "AUTH_TOKEN_INVALID"), ws=None),
    login(3, "Vuelve a entrar", "owner"),
    req("4. Pero solo para recuperarla", "GET", "accounts", "owner", problem(403, "ACCOUNT_LEAVING")),
    spaces(5, "Beto ve cuándo se borra", "viewer", "'deletionAt' in b.find(w => w.name === 'Hogar') && b.filter(w => 'deletionAt' in w).length === 1"),
    ask(6, "Mejor pasárselo a Beto", "owner", status(200) + planned, give("viewerId")),
    spaces(7, "Beto ya no ve ninguna fecha", "viewer", "b.every(w => !('deletionAt' in w))"),
    ask(8, "Beto también elimina la suya", "viewer", status(200) + planned),
    spaces(9, "Ana ve que tiene que elegir a otra persona", "owner", "b.find(w => w.name === 'Hogar').deletionReason === 'NEW_OWNER_LEFT'"),
    ask(10, "Ya no se le puede pasar a Beto", "owner", problem(422, "NEW_OWNER_LEAVING"), give("viewerId")),
    login(11, "Beto vuelve a entrar", "viewer"),
    req("12. Beto recupera su cuenta", "DELETE", D, "viewer", status(200), ws=None),
    spaces(13, "Y vuelve a valer lo elegido", "owner", "!('deletionAt' in b.find(w => w.name === 'Hogar'))"),
    req("14. Recuperar la cuenta", "DELETE", D, "owner", status(200) + check("Sin fecha", "!('deletionAt' in b)"), ws=None),
    req("15. Otra vez no cambia nada", "DELETE", D, "owner", status(200), ws=None),
    spaces(16, "Ana sigue siendo la dueña", "owner", "b.find(w => w.name === 'Hogar').role === 'OWNER'"),
    req("17. El historial dice quién hizo cada cambio", "GET", "audit-log", "owner", status(200) + check("Con su nombre", "b.items.length > 0 && b.items.some(e => e.userName === 'Ana Dueña')")),
]}
def act(n, label, path, who, tests, method="POST", **extra):
    b = {"password": "MiClave2026", **extra} if method == "POST" else None
    return req("%s. %s" % (n, label), method, "workspaces/{{%s}}/%s" % ("wsId", path), who, tests, body=b, ws=None)
space = {"name": "03 · Eliminar, pasar y salir de un espacio", "item": [
    act(1, "Beto no puede eliminarlo", "deletion", "viewer", problem(403, "ROLE_INSUFFICIENT")),
    act(2, "Con otra contraseña", "deletion", "owner", problem(422, "CURRENT_PASSWORD_INCORRECT"), password="OtraClave2026"),
    act(3, "Eliminar «Hogar»", "deletion", "owner", status(200) + planned + check("Con el motivo", "b.deletionReason === 'SPACE'")),
    spaces(4, "Beto ve la fecha", "viewer", "'deletionAt' in b.find(w => w.name === 'Hogar')"),
    req("5. Ya no se puede invitar", "POST", "workspaces/{{wsId}}/invitations", "owner", problem(409, "DELETION_SCHEDULED"), body={"email": "nadie@example.com", "role": "VIEWER", "sendEmail": False}, ws=None),
    act(6, "Conservarlo", "deletion", "owner", status(200) + check("Sin fecha", "!('deletionAt' in b)"), "DELETE"),
    act(7, "La dueña no puede salir", "leave", "owner", problem(422, "CANNOT_REMOVE_OWNER")),
    act(8, "Pasárselo a Beto", "transfer", "owner", status(204), newOwnerId=V("viewerId")),
    spaces(9, "Beto es el dueño", "viewer", "b.find(w => w.name === 'Hogar').role === 'OWNER'"),
    req("10. Ana ya no lo ve", "GET", "workspaces", "owner", status(200) + check("Sin «Hogar»", "b.length === 1 && b[0].name !== 'Hogar'") + "\n" + setvar("lastId", "pm.response.json()[0].id"), ws=None),
    req("11. Su único espacio no se elimina", "POST", "workspaces/{{lastId}}/deletion", "owner", problem(422, "LAST_WORKSPACE"), body={"password": "MiClave2026"}, ws=None),
]}
free = {"name": "04 · Cuenta sin espacio por defecto", "item": [
    req("1. Registrarse sin espacio", "POST", "auth/register", None, status(201) + "\n" + setvar("freeToken", "pm.response.json().accessToken"), body={"name": "Luis", "email": "libre17-{{runId}}@example.com", "password": "MiClave2026", "createWorkspace": False}, ws=None),
    req("2. No tiene ninguno", "GET", "workspaces", "free", status(200) + check("Lista vacía", "b.length === 0"), ws=None),
]}
def outsider(n, label, who, tests, email, **extra):
    return req("%s. %s" % (n, label), "POST", "workspaces/{{giftId}}/invitations", who, tests, body={"email": email, "role": "OWNER", "sendEmail": False, **extra}, ws=None)
gift = {"name": "05 · Pasar un espacio a alguien de fuera", "item": [
    req("1. Beto crea «Regalo»", "POST", "workspaces", "viewer", status(201) + "\n" + setvar("giftId", "pm.response.json().id"), body={"name": "Regalo", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None),
    outsider(2, "Sin contraseña", "viewer", field("password"), V("ownerEmail")),
    outsider(3, "Con otra contraseña", "viewer", problem(422, "CURRENT_PASSWORD_INCORRECT"), V("ownerEmail"), password="OtraClave2026"),
    outsider(4, "Invitar a Ana a ser la dueña", "viewer", status(201) + check("Con el rol", "b.role === 'OWNER'") + "\n" + setvar("giftToken", "pm.response.json().link.split('#token=')[1]"), V("ownerEmail"), password="MiClave2026"),
    req("5. Sigue siendo de Beto", "GET", "workspaces", "viewer", status(200) + check("Dueño", "b.find(w => w.name === 'Regalo').role === 'OWNER'"), ws=None),
    req("6. Ana ve qué le ofrecen", "POST", "invitations/preview", None, status(200) + check("Sería suyo al aceptar", "b.role === 'OWNER' && !('handoverAt' in b)"), body={"token": V("giftToken")}, ws=None),
    req("7. Ana acepta", "POST", "invitations/accept", "owner", status(200) + check("Ya es la dueña", "b.role === 'OWNER'"), body={"token": V("giftToken")}, ws=None),
    req("8. Beto ya no lo ve", "GET", "workspaces", "viewer", status(200) + check("Sin «Regalo»", "b.every(w => w.name !== 'Regalo')"), ws=None),
    ask(9, "Ana elimina su cuenta e invita a quien ya es ella misma", "owner", problem(409, "ALREADY_MEMBER"), [{"workspaceId": V("giftId"), "action": "INVITE", "email": V("ownerEmail")}]),
    ask(10, "Invitar sin decir el correo", "owner", field("email"), [{"workspaceId": V("giftId"), "action": "INVITE"}]),
    ask(11, "Invitar a alguien de fuera al eliminar su cuenta", "owner", status(200) + planned, [{"workspaceId": V("giftId"), "action": "INVITE", "email": "fuera17-{{runId}}@example.com"}]),
    login(12, "Ana vuelve a entrar", "owner"),
    spaces(13, "«Regalo» espera a que esa persona acepte", "owner", "b.find(w => w.name === 'Regalo').deletionReason === 'NEW_OWNER_PENDING'"),
    req("14. Recuperar la cuenta anula la invitación", "DELETE", D, "owner", status(200), ws=None),
    req("15. Ya no hay ninguna pendiente", "GET", "workspaces/{{giftId}}/invitations", "owner", status(200) + check("Lista vacía", "b.length === 0"), ws=None),
]}
write(17, "Eliminar mi cuenta o un espacio", "Comprueba que se pide con la contraseña, que cada espacio compartido exige una decisión y que se puede dar marcha atrás. Nada se elimina: el plazo es de 14 días.",
    [prep, errors, plan, space, free, gift], ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerInvite", "viewerId", "lastId", "freeToken", "giftId", "giftToken"])
