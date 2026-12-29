from comun import *

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 13, True), register("viewer", "Beto Visualizador", 13), register("editor", "Carla Editora", 13), workspace(4),
    invite(5, "viewer", "Beto", "VIEWER"), accept(6, "viewer", "Beto"), invite(7, "editor", "Carla", "EDITOR"), accept(8, "editor", "Carla"),
    req("9. Los miembros", "GET", "workspaces/{{wsId}}/members", "owner", status(200) + "\nconst members = pm.response.json();\nconst of = role => members.find(m => m.role === role).userId;\n"
        + setvar("ownerId", "of('OWNER')") + "\n" + setvar("viewerId", "of('VIEWER')") + "\n" + setvar("editorId", "of('EDITOR')"), ws=None),
]}
def login(n, label, device, token):
    return req("%s. %s" % (n, label), "POST", "auth/login", None, status(200) + "\n" + setvar(token, "pm.response.json().accessToken"),
        body={"email": V("viewerEmail"), "password": "MiClave2026"}, ws=None, headers={"User-Agent": device})
def me(n, label, method, path, tests, who="viewer"): return req("%s. %s" % (n, label), method, path, who, tests, ws=None)
sessions = {"name": "01 · Sesiones abiertas", "item": [
    login(1, "Beto entra desde el celular", "Celular de Beto", "phoneToken"),
    login(2, "Y desde una tableta", "Tableta de Beto", "tabletToken"),
    me(3, "Beto ve tres sesiones", "GET", "me/sessions", status(200)
        + "\npm.response.json().filter(s => s.device === 'Celular de Beto').forEach(s => pm.collectionVariables.set('phoneSessionId', s.id));"
        + check("Tres, la más reciente primero", "b.length === 3 && b[0].device === 'Tableta de Beto' && b[1].device === 'Celular de Beto'")
        + check("La actual es la del registro", "b.filter(s => s.current).length === 1 && b[2].current")),
    me(4, "Ana no puede cerrar la de Beto", "DELETE", "me/sessions/{{phoneSessionId}}", problem(404, "NOT_FOUND"), "owner"),
    me(5, "Cerrar la del celular", "DELETE", "me/sessions/{{phoneSessionId}}", status(204)),
    me(6, "El celular quedó fuera", "GET", "me", status(401), "phone"),
    me(7, "La tableta sigue", "GET", "me", status(200), "tablet"),
    me(8, "Cerrar todas las demás", "DELETE", "me/sessions", status(204)),
    me(9, "La tableta quedó fuera", "GET", "me", status(401), "tablet"),
    me(10, "Queda solo la actual", "GET", "me/sessions", status(200) + check("Una", "b.length === 1 && b[0].current")),
]}
def member(n, label, who, target, tests): return req("%s. %s" % (n, label), "DELETE", "workspaces/{{wsId}}/members/{{%sId}}" % target, who, tests, ws=None)
leave = {"name": "02 · Salir de un espacio", "item": [
    member(1, "Beto no puede quitar a Carla", "viewer", "editor", problem(403, "ROLE_INSUFFICIENT")),
    member(2, "Beto sale del espacio", "viewer", "viewer", status(204)),
    req("3. Ya no lo ve", "GET", "accounts", "viewer", problem(403, "NOT_A_MEMBER")),
    member(4, "La dueña no puede salir", "owner", "owner", problem(422, "CANNOT_REMOVE_OWNER")),
]}
def server(n, label, method, path, tests, headers=None):
    r = req("%s. %s" % (n, label), method, "x", None, tests, ws=None, headers=headers)
    r["request"]["url"] = {"raw": "{{serverUrl}}/" + path, "host": ["{{serverUrl}}"], "path": path.split("/")}
    return r
def header(name, value): return "\npm.test('%s', () => pm.expect(pm.response.headers.get('%s')).to.eql('%s'));" % (name, name, value)
PREFLIGHT = {"Access-Control-Request-Method": "POST", "Access-Control-Request-Headers": "authorization,x-workspace-id"}
security = {"name": "03 · Seguridad del servidor", "item": [
    server(1, "Salud y cabeceras de seguridad", "GET", "actuator/health/readiness", status(200) + header("X-Content-Type-Options", "nosniff") + header("X-Frame-Options", "DENY") + header("Referrer-Policy", "no-referrer")),
    server(2, "Las métricas no son públicas", "GET", "actuator/prometheus", status(401)),
    server(3, "El frontend puede llamar al API", "OPTIONS", "api/v1/transactions", status(200) + header("Access-Control-Allow-Origin", "http://localhost:4200"), {"Origin": "http://localhost:4200", **PREFLIGHT}),
    server(4, "Otra página web no", "OPTIONS", "api/v1/transactions", status(403), {"Origin": "https://otra-pagina.com", **PREFLIGHT}),
]}
write(13, "Cierre del backend", "Comprueba las sesiones abiertas, salir de un espacio y las protecciones del servidor.", [prep, sessions, leave, security],
    ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "editorEmail", "editorToken", "wsId", "viewerInvite", "editorInvite", "ownerId", "viewerId", "editorId", "phoneToken", "tabletToken", "phoneSessionId"], ("owner", "viewer", "editor"))
