"""Piezas comunes de los generadores de colecciones (desde el paso 11). Cada generador se ejecuta dentro de postman/."""
import json, re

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


def register(who, label, step, first=False):
    pre = "names.forEach(name => pm.collectionVariables.set(name, ''));\npm.collectionVariables.set('runId', Date.now());\n" if first else ""
    if first: pre = "// Una corrida nueva no reutiliza nada de la anterior\nconst names = __NAMES__;\n" + pre
    pre += "pm.collectionVariables.set('%sEmail', '%s%s.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who, step)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + "\nconst b = pm.response.json();\n" + setvar(who + "Token", "b.accessToken"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=pre, ws=None)

def account(n, label, var, typ, currency="PEN"):
    return req("%s. Cuenta «%s» (%s)" % (n, label, currency), "POST", "accounts", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"),
        body={"name": label, "type": typ, "currency": currency})

def category(n, label, var, kind="EXPENSE"):
    return req("%s. Categoría «%s»" % (n, label), "POST", "categories", "owner", status(201) + "\n" + setvar(var, "pm.response.json().id"), body={"name": label, "kind": kind})

def check(label, cond): return "\npm.test('%s', () => { const b = pm.response.json(); pm.expect(%s).to.be.true; });" % (label, cond)
def field(name): return problem(400, "VALIDATION_ERROR") + check("Señala el campo " + name, "b.errors.some(e => e.field === '%s')" % name)

def workspace(n):
    return req("%s. Crear el espacio «Hogar»" % n, "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Hogar", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None)

def invite(n, who, label, role):
    return req("%s. Ana invita a %s (%s)" % (n, label, role), "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar(who + "Invite", "pm.response.json().link.split('#token=')[1]"), body={"email": V(who + "Email"), "role": role, "sendEmail": False}, ws=None)

def accept(n, who, label): return req("%s. %s acepta" % (n, label), "POST", "invitations/accept", who, status(200), body={"token": V(who + "Invite")}, ws=None)

# Si falta un dato, dice qué petición lo guarda en vez de recibir un 400 sin explicación
def needs_script(needs): return '''(function () {
  const source = %s;
  const missing = Object.keys(source).filter(name => !pm.collectionVariables.get(name));
  if (missing.length) { throw new Error('Antes envía: ' + missing.map(name => source[name]).join('; ')); }
})();''' % json.dumps(needs, ensure_ascii=False)

# El token dura 15 minutos: si venció, inicia sesión otra vez y sigue con los mismos datos
def token_script(who): return '''(function () {
  const payload = JSON.parse(atob(pm.collectionVariables.get('%s').split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
  if (payload.exp * 1000 > Date.now() + 5000) { return; }
  pm.sendRequest({
    url: pm.variables.get('baseUrl') + '/auth/login', method: 'POST', header: { 'Content-Type': 'application/json' },
    body: { mode: 'raw', raw: JSON.stringify({ email: pm.collectionVariables.get('%s'), password: 'MiClave2026' }) }
  }, (error, response) => {
    if (error || response.code !== 200) { throw new Error('No se pudo renovar la sesión; empieza de nuevo desde la carpeta 00.'); }
    pm.collectionVariables.set('%s', response.json().accessToken);
  });
})();''' % (who + "Token", who + "Email", who + "Token")

def write(step, title, description, folders, names, people=("owner", "viewer")):
    """Añade a cada título el código esperado y a cada petición lo que necesita, y guarda la colección."""
    sources = {}
    for f in folders:
        for item in f["item"]:
            tests = "\n".join(line for e in item["event"] if e["listen"] == "test" for line in e["script"]["exec"])
            code = re.search(r"Estado (\d+)", tests).group(1)
            if "(%s)" % code not in item["name"]: item["name"] += " (%s)" % code
            for name in re.findall(r"collectionVariables\.set\('(\w+)'", tests):
                sources.setdefault(name, "«%s» de la carpeta %s" % (item["name"], f["name"][:2]))
    for f in folders:
        for item in f["item"]:
            if item["name"].startswith("Registrar a "): continue
            used = set(re.findall(r"\{\{(\w+)\}\}", json.dumps(item["request"])))
            scripts = [needs_script({n: sources[n] for n in names if n in used and n in sources})]
            scripts += [token_script(who) for who in people if who + "Token" in used]
            item["event"].insert(0, ev("prerequest", "\n".join(scripts)))
    for e in folders[0]["item"][0]["event"]:
        e["script"]["exec"] = [line.replace("__NAMES__", json.dumps(names)) for line in e["script"]["exec"]]
    coll = {
        "info": {"name": "Finanzas API · Paso %s: %s" % (step, title),
                 "description": description + " Ejecútala EN ORDEN, con el Collection Runner o enviando las peticiones una a una. El número entre paréntesis de cada título es la respuesta esperada. Si el token vence, se renueva solo.\n\nRequisitos: PostgreSQL y el API corriendo.",
                 "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
        "variable": [{"key": k, "value": ""} for k in names] + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}, {"key": "serverUrl", "value": "http://localhost:8080"}],
        "item": folders,
    }
    json.dump(coll, open("finanzas-paso%s.postman_collection.json" % step, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    print("requests:", sum(len(f["item"]) for f in folders))
