import json

def js(s): return [l for l in s.strip("\n").split("\n")]

def ev(listen, script): return {"listen": listen, "script": {"type": "text/javascript", "exec": js(script)}}

def auth(who):
    if who is None: return {"type": "noauth"}
    return {"type": "bearer", "bearer": [{"key": "token", "value": "{{%sToken}}" % who, "type": "string"}]}

def req(name, method, path, who, tests, body=None, desc="", pre=None, headers=None):
    hs = [{"key": "X-Request-Id", "value": "{{$guid}}", "description": "UUID de trazabilidad; aparece en la respuesta y en los logs"}]
    if body is not None: hs.append({"key": "Content-Type", "value": "application/json"})
    for k, v in (headers or {}).items(): hs.append({"key": k, "value": v})
    parts = [p for p in path.split("/") if p]
    r = {"method": method, "header": hs,
         "url": {"raw": "{{baseUrl}}/" + path, "host": ["{{baseUrl}}"], "path": parts},
         "description": desc, "auth": auth(who)}
    if body is not None:
        r["body"] = {"mode": "raw", "raw": json.dumps(body, indent=2, ensure_ascii=False), "options": {"raw": {"language": "json"}}}
    events = []
    if pre: events.append(ev("prerequest", pre))
    events.append(ev("test", tests))
    return {"name": name, "event": events, "request": r}

def status(code): return "pm.test('Estado %d', () => pm.response.to.have.status(%d));" % (code, code)
def problem(code, err): return status(code) + "\npm.test('code %s', () => pm.expect(pm.response.json().code).to.eql('%s'));" % (err, err)

reg = lambda who, label, n: req("%s. Registrar %s" % (n, label), "POST", "auth/register", None, status(201) + """
const b = pm.response.json();
pm.collectionVariables.set('%sToken', b.accessToken);
pm.collectionVariables.set('%sId', b.user.id);
pm.collectionVariables.set('%sEmail', b.user.email);""" % (who, who, who),
    body={"name": label, "email": "{{%sEmail}}" % who, "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"},
    desc="Crea el usuario y su espacio propio. Guarda token, id y correo.",
    pre="" if who != "owner" else "pm.collectionVariables.set('runId', Date.now());\n" + "" ,)

def reg_with_email(who, label, n):
    r = reg(who, label, n)
    pre = ("pm.collectionVariables.set('runId', Date.now());\n" if who == "owner" else "") + \
          "pm.collectionVariables.set('%sEmail', '%s.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    r["event"].insert(0, ev("prerequest", pre))
    r["event"] = [e for e in r["event"] if not (e["listen"] == "prerequest" and e["script"]["exec"] == [""])]
    # quitar prerequest vacío duplicado
    seen = False; out = []
    for e in r["event"]:
        if e["listen"] == "prerequest":
            if "runId" in "".join(e["script"]["exec"]) or "Email" in "".join(e["script"]["exec"]):
                if seen: continue
                seen = True
        out.append(e)
    r["event"] = out
    return r

HDR = lambda var: {"X-Workspace-Id": "{{%s}}" % var}

prep = {"name": "00 · Preparación (3 personas)", "item": [
    reg_with_email("owner", "Ana Dueña", "1"),
    reg_with_email("guest", "Beto Invitado", "2"),
    reg_with_email("stranger", "Carla Ajena", "3"),
]}

ws = {"name": "01 · Espacios", "item": [
    req("1. Mis espacios: solo el propio (200)", "GET", "workspaces", "owner", status(200) + """
const b = pm.response.json();
pm.test('un espacio, el propio, con rol OWNER', () => { pm.expect(b).to.have.length(1); pm.expect(b[0].role).to.eql('OWNER'); });
pm.collectionVariables.set('personalWsId', b[0].id);""", desc="Lista los espacios de la persona con su rol. Recién registrada solo tiene el propio."),
    req("2. Crear espacio «Hogar» (201)", "POST", "workspaces", "owner", status(201) + """
const b = pm.response.json();
pm.collectionVariables.set('wsId', b.id);
pm.test('quien lo crea es OWNER y los opcionales toman su valor por defecto', () => {
  pm.expect(b.role).to.eql('OWNER'); pm.expect(b.name).to.eql('Hogar'); pm.expect(b.baseCurrency).to.eql('PEN');
  pm.expect(b.weekStartsOn).to.eql('MONDAY'); pm.expect(b.cardAccountingMode).to.eql('ON_PAYMENT');
  pm.expect(b.enabledModules).to.have.members(['INSTALLMENTS','SAVINGS','PROJECTS','REPORTS']);
});""", body={"name": "Hogar", "baseCurrency": "PEN", "timezone": "America/Lima"}),
    req("3. Crear con moneda inválida (400)", "POST", "workspaces", "owner", problem(400, "VALIDATION_ERROR"),
        body={"name": "X", "baseCurrency": "ZZZ9", "timezone": "America/Lima"}),
    req("4. Crear sin nombre (400)", "POST", "workspaces", "owner", problem(400, "VALIDATION_ERROR"),
        body={"baseCurrency": "PEN", "timezone": "America/Lima"}),
    req("5. Mis espacios: ahora dos (200)", "GET", "workspaces", "owner", status(200) + "\npm.test('dos espacios', () => pm.expect(pm.response.json()).to.have.length(2));"),
    req("6. Detalle (200)", "GET", "workspaces/{{wsId}}", "owner", status(200) + "\npm.test('es Hogar', () => pm.expect(pm.response.json().name).to.eql('Hogar'));"),
    req("7. Detalle de un espacio ajeno (403 NOT_A_MEMBER)", "GET", "workspaces/{{wsId}}", "stranger", problem(403, "NOT_A_MEMBER"),
        desc="Aislamiento: quien no es miembro no puede ni ver el detalle."),
    req("8. Cambiar ajustes parcialmente (200)", "PUT", "workspaces/{{wsId}}/settings", "owner", status(200) + """
const b = pm.response.json();
pm.test('cambió lo enviado y conservó lo demás', () => {
  pm.expect(b.name).to.eql('Hogar Torres'); pm.expect(b.weekStartsOn).to.eql('SUNDAY');
  pm.expect(b.enabledModules).to.have.members(['SAVINGS','REPORTS']);
  pm.expect(b.baseCurrency).to.eql('PEN'); pm.expect(b.timezone).to.eql('America/Lima');
});""", body={"name": "Hogar Torres", "weekStartsOn": "SUNDAY", "enabledModules": ["SAVINGS", "REPORTS"]}),
    req("9. Ajuste inválido (400)", "PUT", "workspaces/{{wsId}}/settings", "owner", problem(400, "VALIDATION_ERROR"),
        body={"weekStartsOn": "FRIDAY"}),
    req("10. Ajustes de un espacio ajeno (403 NOT_A_MEMBER)", "PUT", "workspaces/{{wsId}}/settings", "stranger", problem(403, "NOT_A_MEMBER"),
        body={"name": "Hack"}),
    req("11. Sin sesión (401)", "GET", "workspaces", None, status(401)),
]}

inv = {"name": "02 · Invitaciones (lado del dueño y del invitado)", "item": [
    req("1. Invitar a Beto como VIEWER (201)", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + """
const b = pm.response.json();
pm.test('lleva el enlace con el token, vigencia y rol', () => {
  pm.expect(b.link).to.include('/invitations#token=');
  pm.expect(b.role).to.eql('VIEWER'); pm.expect(b.email).to.eql(pm.collectionVariables.get('guestEmail'));
  pm.expect(b.acceptedAt).to.be.undefined; pm.expect(b.revokedAt).to.be.undefined;
});
pm.collectionVariables.set('invitationId', b.id);
pm.collectionVariables.set('inviteToken', b.link.split('#token=')[1]);""", body={"email": "{{guestEmail}}", "role": "VIEWER"},
        desc="Con MAIL_ENABLED=false el correo sale en el log («[CORREO SIMULADO]»); el enlace también viene en la respuesta."),
    req("2. Invitar al mismo correo otra vez (409 INVITATION_PENDING)", "POST", "workspaces/{{wsId}}/invitations", "owner", problem(409, "INVITATION_PENDING"),
        body={"email": "{{guestEmail}}", "role": "EDITOR"}),
    req("3. Invitar al dueño (409 ALREADY_MEMBER)", "POST", "workspaces/{{wsId}}/invitations", "owner", problem(409, "ALREADY_MEMBER"),
        body={"email": "{{ownerEmail}}", "role": "EDITOR"}),
    req("4. Invitar como OWNER (400)", "POST", "workspaces/{{wsId}}/invitations", "owner", problem(400, "VALIDATION_ERROR"),
        body={"email": "otra@correo.com", "role": "OWNER"}),
    req("5. Invitar siendo ajeno al espacio (403 NOT_A_MEMBER)", "POST", "workspaces/{{wsId}}/invitations", "stranger", problem(403, "NOT_A_MEMBER"),
        body={"email": "otra@correo.com", "role": "VIEWER"}),
    req("6. Invitaciones pendientes (200)", "GET", "workspaces/{{wsId}}/invitations", "owner", status(200) + """
const b = pm.response.json();
pm.test('está la de Beto y NO trae el enlace', () => {
  pm.expect(b).to.have.length(1); pm.expect(b[0].id).to.eql(pm.collectionVariables.get('invitationId')); pm.expect(b[0].link).to.be.undefined;
});"""),
    req("7. Vista previa pública, sin sesión (200)", "POST", "invitations/preview", None, status(200) + """
const b = pm.response.json();
pm.test('muestra espacio, quien invita, rol y que el correo ya tiene cuenta', () => {
  pm.expect(b.workspaceName).to.eql('Hogar Torres'); pm.expect(b.invitedBy).to.eql('Ana Dueña');
  pm.expect(b.role).to.eql('VIEWER'); pm.expect(b.hasAccount).to.eql(true);
});""", body={"token": "{{inviteToken}}"}),
    req("8. Vista previa con token falso (404 TOKEN_INVALID_OR_EXPIRED)", "POST", "invitations/preview", None, problem(404, "TOKEN_INVALID_OR_EXPIRED"),
        body={"token": "token-que-no-existe"}),
    req("9. Mis invitaciones (Beto, 200)", "GET", "me/invitations", "guest", status(200) + """
const b = pm.response.json();
pm.test('ve la invitación de Hogar Torres', () => pm.expect(b.map(i => i.workspaceName)).to.include('Hogar Torres'));""",
        desc="Informativo: este listado no trae el token; se acepta con el enlace del correo."),
    req("10. Aceptar con la cuenta equivocada (403 INVITATION_EMAIL_MISMATCH)", "POST", "invitations/accept", "stranger", problem(403, "INVITATION_EMAIL_MISMATCH"),
        body={"token": "{{inviteToken}}"}, desc="El token por sí solo no basta: la cuenta debe tener el correo invitado."),
    req("11. Aceptar sin sesión (401)", "POST", "invitations/accept", None, status(401), body={"token": "{{inviteToken}}"}),
    req("12. Aceptar con la cuenta correcta (200)", "POST", "invitations/accept", "guest", status(200) + """
const b = pm.response.json();
pm.test('devuelve el espacio con el rol obtenido', () => { pm.expect(b.id).to.eql(pm.collectionVariables.get('wsId')); pm.expect(b.role).to.eql('VIEWER'); });""",
        body={"token": "{{inviteToken}}"}),
    req("13. Aceptar otra vez: el token ya se usó (404)", "POST", "invitations/accept", "guest", problem(404, "TOKEN_INVALID_OR_EXPIRED"), body={"token": "{{inviteToken}}"}),
    req("14. Mis invitaciones: ya no hay pendientes (200)", "GET", "me/invitations", "guest", status(200) + "\npm.test('vacío', () => pm.expect(pm.response.json()).to.have.length(0));"),
]}

mem = {"name": "03 · Miembros, roles y aislamiento", "item": [
    req("1. Beto (VIEWER) lista los miembros (200)", "GET", "workspaces/{{wsId}}/members", "guest", status(200) + """
const b = pm.response.json();
pm.test('dos miembros, el dueño primero', () => { pm.expect(b).to.have.length(2); pm.expect(b[0].role).to.eql('OWNER'); pm.expect(b[0].userId).to.eql(pm.collectionVariables.get('ownerId')); pm.expect(b[1].role).to.eql('VIEWER'); });"""),
    req("2. Ajeno intenta listar (403 NOT_A_MEMBER)", "GET", "workspaces/{{wsId}}/members", "stranger", problem(403, "NOT_A_MEMBER")),
    req("3. VIEWER cambia ajustes (403 ROLE_INSUFFICIENT)", "PUT", "workspaces/{{wsId}}/settings", "guest", problem(403, "ROLE_INSUFFICIENT"), body={"name": "Hack"}),
    req("4. VIEWER invita (403 ROLE_INSUFFICIENT)", "POST", "workspaces/{{wsId}}/invitations", "guest", problem(403, "ROLE_INSUFFICIENT"), body={"email": "x@correo.com", "role": "VIEWER"}),
    req("5. VIEWER cambia roles (403 ROLE_INSUFFICIENT)", "PUT", "workspaces/{{wsId}}/members/{{ownerId}}/role", "guest", problem(403, "ROLE_INSUFFICIENT"), body={"role": "EDITOR"}),
    req("6. Dueño sube a Beto a EDITOR (200)", "PUT", "workspaces/{{wsId}}/members/{{guestId}}/role", "owner", status(200) + "\npm.test('ahora EDITOR', () => pm.expect(pm.response.json().role).to.eql('EDITOR'));", body={"role": "EDITOR"}),
    req("7. Beto ve su nuevo rol en el detalle (200)", "GET", "workspaces/{{wsId}}", "guest", status(200) + "\npm.test('EDITOR', () => pm.expect(pm.response.json().role).to.eql('EDITOR'));"),
    req("8. Cambiar el rol del dueño (422 CANNOT_CHANGE_OWNER)", "PUT", "workspaces/{{wsId}}/members/{{ownerId}}/role", "owner", problem(422, "CANNOT_CHANGE_OWNER"), body={"role": "EDITOR"}),
    req("9. Asignar OWNER (400)", "PUT", "workspaces/{{wsId}}/members/{{guestId}}/role", "owner", problem(400, "VALIDATION_ERROR"), body={"role": "OWNER"}),
    req("10. Rol de quien no es miembro (404 MEMBER_NOT_FOUND)", "PUT", "workspaces/{{wsId}}/members/{{strangerId}}/role", "owner", problem(404, "MEMBER_NOT_FOUND"), body={"role": "VIEWER"}),
    req("11. Ruta de negocio sin X-Workspace-Id (400 WORKSPACE_HEADER_REQUIRED)", "GET", "accounts", "guest", problem(400, "WORKSPACE_HEADER_REQUIRED"),
        desc="El filtro actúa antes de que exista el controlador de cuentas (paso 3): una ruta de negocio exige la cabecera."),
    req("12. Beto con el espacio de OTRA persona (403 NOT_A_MEMBER)", "GET", "accounts", "guest", problem(403, "NOT_A_MEMBER"), headers=HDR("personalWsId"),
        desc="Aislamiento entre espacios: Beto manda el id del espacio personal de Ana. (Aquí personalWsId es el de Ana.)"),
    req("13. Beto con SU espacio: pasa el filtro (no 400 ni 403)", "GET", "accounts", "guest", """
pm.test('el filtro dejó pasar la petición (hoy llega a un 404 porque /accounts aún no existe; en el paso 3 será 200)', () => pm.expect([400, 403]).to.not.include(pm.response.code));""", headers=HDR("wsId")),
    req("14. Quitar al dueño (422 CANNOT_REMOVE_OWNER)", "DELETE", "workspaces/{{wsId}}/members/{{ownerId}}", "owner", problem(422, "CANNOT_REMOVE_OWNER")),
    req("15. Quitar a quien no es miembro (404 MEMBER_NOT_FOUND)", "DELETE", "workspaces/{{wsId}}/members/{{strangerId}}", "owner", problem(404, "MEMBER_NOT_FOUND")),
    req("16. Beto (EDITOR) intenta quitar (403 ROLE_INSUFFICIENT)", "DELETE", "workspaces/{{wsId}}/members/{{ownerId}}", "guest", problem(403, "ROLE_INSUFFICIENT")),
    req("17. Dueño quita a Beto (204)", "DELETE", "workspaces/{{wsId}}/members/{{guestId}}", "owner", status(204)),
    req("18. Beto ya no entra al espacio (403 NOT_A_MEMBER)", "GET", "workspaces/{{wsId}}", "guest", problem(403, "NOT_A_MEMBER")),
    req("19. Beto ya no pasa el filtro de negocio (403 NOT_A_MEMBER)", "GET", "accounts", "guest", problem(403, "NOT_A_MEMBER"), headers=HDR("wsId")),
]}

rev = {"name": "04 · Revocar y rechazar", "item": [
    req("1. Invitar a Beto otra vez (201)", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + """
const b = pm.response.json();
pm.collectionVariables.set('invitationId', b.id); pm.collectionVariables.set('inviteToken', b.link.split('#token=')[1]);""",
        body={"email": "{{guestEmail}}", "role": "EDITOR"}, desc="Beto ya no es miembro, así que se le puede invitar de nuevo."),
    req("2. Revocar la invitación (204)", "DELETE", "workspaces/{{wsId}}/invitations/{{invitationId}}", "owner", status(204)),
    req("3. El token revocado ya no sirve (404)", "POST", "invitations/preview", None, problem(404, "TOKEN_INVALID_OR_EXPIRED"), body={"token": "{{inviteToken}}"}),
    req("4. Revocar otra vez (404 NOT_FOUND)", "DELETE", "workspaces/{{wsId}}/invitations/{{invitationId}}", "owner", problem(404, "NOT_FOUND")),
    req("5. Revocar con un id que no existe (404 NOT_FOUND)", "DELETE", "workspaces/{{wsId}}/invitations/00000000-0000-4000-8000-000000000000", "owner", problem(404, "NOT_FOUND")),
    req("6. Invitar de nuevo (201)", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + """
const b = pm.response.json();
pm.collectionVariables.set('invitationId', b.id); pm.collectionVariables.set('inviteToken', b.link.split('#token=')[1]);""",
        body={"email": "{{guestEmail}}", "role": "VIEWER"}),
    req("7. Rechazar sin sesión (204)", "POST", "invitations/decline", None, status(204), body={"token": "{{inviteToken}}"}),
    req("8. Rechazar otra vez (404)", "POST", "invitations/decline", None, problem(404, "TOKEN_INVALID_OR_EXPIRED"), body={"token": "{{inviteToken}}"}),
    req("9. Aceptar lo rechazado (404)", "POST", "invitations/accept", "guest", problem(404, "TOKEN_INVALID_OR_EXPIRED"), body={"token": "{{inviteToken}}"}),
    req("10. No quedan invitaciones pendientes (200)", "GET", "workspaces/{{wsId}}/invitations", "owner", status(200) + "\npm.test('vacío', () => pm.expect(pm.response.json()).to.have.length(0));"),
    req("11. Invitar sin enviar correo: sendEmail=false (201)", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + """
const b = pm.response.json();
pm.test('devuelve el enlace para WhatsApp o copiar', () => pm.expect(b.link).to.include('/invitations#token='));
pm.collectionVariables.set('invitationId', b.id);""", body={"email": "{{guestEmail}}", "role": "VIEWER", "sendEmail": False},
        desc="Para «Enviar por WhatsApp» y «Copiar enlace»: la invitación se crea y NO se envía correo. Verifica que en el log no aparece «[CORREO SIMULADO]» para esta petición."),
    req("12. Revocar para dejar todo limpio (204)", "DELETE", "workspaces/{{wsId}}/invitations/{{invitationId}}", "owner", status(204)),
]}

# El caso 12 de la carpeta 03 usa el espacio personal de ANA, no el de Beto: se arma con una variable propia.
for it in mem["item"]:
    if it["name"].startswith("12."):
        for h in it["request"]["header"]:
            if h["key"] == "X-Workspace-Id": h["value"] = "{{personalWsId}}"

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
    if (payload.exp * 1000 < Date.now() + 5000) {
      throw new Error('EXPIRED');
    }
  } catch (e) {
    if (e.message === 'EXPIRED') {
      throw new Error('El token de la corrida venció (dura ~15 min). Vuelve a ejecutar desde la carpeta «00 · Preparación».');
    }
  }
})();
'''

coll = {
  "info": {"name": "Finanzas API · Paso 2: Espacios, miembros e invitaciones",
           "description": "Prueba de los 14 endpoints de Workspaces, Members e Invitations y del filtro X-Workspace-Id. Ejecuta las carpetas EN ORDEN (Collection Runner): cada una depende de las anteriores.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo (`./gradlew bootRun`). Cada corrida registra 3 personas nuevas (Ana dueña, Beto invitado, Carla ajena), así que se puede repetir.\n\nCon MAIL_ENABLED=false el correo de invitación sale en el log («[CORREO SIMULADO]»); el enlace además viene en la respuesta al invitar.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": v} for k, v in [
      ("serverUrl", "http://localhost:8080"), ("baseUrl", "http://localhost:8080/api/v1"), ("runId", ""),
      ("ownerEmail", ""), ("ownerToken", ""), ("ownerId", ""), ("guestEmail", ""), ("guestToken", ""), ("guestId", ""),
      ("strangerEmail", ""), ("strangerToken", ""), ("strangerId", ""), ("personalWsId", ""), ("wsId", ""),
      ("invitationId", ""), ("inviteToken", "")]],
  "item": [prep, ws, inv, mem, rev],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso2.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
