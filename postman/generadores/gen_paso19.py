from comun import *

def color(n, label, value, tests, who="owner"): return req("%s. %s" % (n, label), "PUT", "me/appearance", who, tests, body={} if value is None else {"accentColor": value}, ws=None)
def me(n, label, who, wanted): return req("%s. %s" % (n, label), "GET", "me", who, status(200) + check("Color " + wanted, "b.accentColor === '%s'" % wanted), ws=None)

prep = {"name": "00 · Preparación", "item": [register("owner", "Ana Dueña", 19, True), register("viewer", "Beto", 19)]}
colors = {"name": "01 · Color de la app", "item": [
    me(1, "Una cuenta nueva empieza en verde", "owner", "GREEN"),
    color(2, "Sin color", None, field("accentColor")),
    color(3, "Un color que no existe", "#1f4f8f", field("accentColor")),
    color(4, "Sin sesión", "BLUE", problem(401, "AUTH_TOKEN_INVALID"), who=None),
    color(5, "Azul", "BLUE", status(200) + check("Devuelve el nuevo", "b.accentColor === 'BLUE'") + check("El nombre no cambia", "b.name === 'Ana Dueña'")),
    me(6, "Queda guardado", "owner", "BLUE"),
    req("7. En otro equipo también", "POST", "auth/login", None, status(200) + check("Llega al entrar", "b.user.accentColor === 'BLUE'"), body={"email": V("ownerEmail"), "password": "MiClave2026"}, ws=None),
    me(8, "El de Beto no cambia", "viewer", "GREEN"),
]}
write(19, "Color de la app", "Cada persona elige el color con el que ve la app. Se guarda en su cuenta y no cambia lo que ven los demás.", [prep, colors],
    ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken"])
