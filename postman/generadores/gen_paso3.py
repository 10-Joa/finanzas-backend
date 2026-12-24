import json

def js(s): return s.strip("\n").split("\n")
def ev(listen, script): return {"listen": listen, "script": {"type": "text/javascript", "exec": js(script)}}
def auth(who):
    if who is None: return {"type": "noauth"}
    return {"type": "bearer", "bearer": [{"key": "token", "value": "{{%sToken}}" % who, "type": "string"}]}

def req(name, method, path, who, tests, body=None, desc="", pre=None, ws="wsId"):
    hs = [{"key": "X-Request-Id", "value": "{{$guid}}", "description": "UUID de trazabilidad"}]
    if ws: hs.append({"key": "X-Workspace-Id", "value": "{{%s}}" % ws, "description": "Espacio activo (obligatorio en endpoints de negocio)"})
    if body is not None: hs.append({"key": "Content-Type", "value": "application/json"})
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

def register(who, label, first=False):
    pre = ("pm.collectionVariables.set('runId', Date.now());\n" if first else "") + \
          "pm.collectionVariables.set('%sEmail', '%s3.' + pm.collectionVariables.get('runId') + '@correo.com');" % (who, who)
    return req("Registrar a %s" % label, "POST", "auth/register", None, status(201) + """
const b = pm.response.json();
""" + setvar(who + "Token", "b.accessToken") + "\n" + setvar(who + "Id", "b.user.id"),
        body={"name": label, "email": "{{%sEmail}}" % who, "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"},
        pre=pre, ws=None)

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", True),
    register("viewer", "Beto Visualizador"),
    req("3. Ana crea el espacio «Hogar» (PEN)", "POST", "workspaces", "owner", status(201) + "\n" + setvar("wsId", "pm.response.json().id"),
        body={"name": "Hogar", "baseCurrency": "PEN", "timezone": "America/Lima"}, ws=None,
        desc="Al crearse se publica WorkspaceCreatedEvent y ledger siembra las categorías iniciales."),
    req("4. Ana invita a Beto como VIEWER (sin enviar correo)", "POST", "workspaces/{{wsId}}/invitations", "owner",
        status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"),
        body={"email": "{{viewerEmail}}", "role": "VIEWER", "sendEmail": False}, ws=None),
    req("5. Beto acepta la invitación", "POST", "invitations/accept", "viewer", status(200) + "\npm.test('rol VIEWER', () => pm.expect(pm.response.json().role).to.eql('VIEWER'));",
        body={"token": "{{inviteToken}}"}, ws=None),
    req("6. Ana crea el espacio «Negocio» (USD)", "POST", "workspaces", "owner", status(201) + "\n" + setvar("ws2Id", "pm.response.json().id"),
        body={"name": "Negocio", "baseCurrency": "USD", "timezone": "America/Lima"}, ws=None,
        desc="Un segundo espacio para probar que los datos de cada espacio son independientes."),
    req("7. Guardar el espacio personal de Beto", "GET", "workspaces", "viewer", status(200) + """
const own = pm.response.json().find(w => w.role === 'OWNER');
""" + setvar("viewerPersonalWsId", "own.id"), ws=None),
]}

cat = {"name": "01 · Categorías", "item": [
    req("1. Categorías iniciales del espacio nuevo (Beto, VIEWER)", "GET", "categories", "viewer", status(200) + """
const b = pm.response.json();
pm.test('16 categorías iniciales, empezando por Comida', () => { pm.expect(b).to.have.length(16); pm.expect(b[0].name).to.eql('Comida'); });
pm.test('trae Proyectos e Intereses y comisiones (las usarán los pasos siguientes)', () => {
  const names = b.map(c => c.name); pm.expect(names).to.include.members(['Proyectos', 'Intereses y comisiones']);
});
pm.test('ninguna archivada ni con padre', () => pm.expect(b.every(c => !c.archived && c.parentId === undefined)).to.eql(true));
""" + setvar("comidaId", "b.find(c => c.name === 'Comida').id")),
    req("2. Solo ingresos (200)", "GET", "categories?kind=INCOME", "viewer", status(200) + "\npm.test('4 de ingresos', () => { const b = pm.response.json(); pm.expect(b).to.have.length(4); pm.expect(b.every(c => c.kind === 'INCOME')).to.eql(true); });"),
    req("3. Tipo inválido (400)", "GET", "categories?kind=OTRO", "viewer", problem(400, "VALIDATION_ERROR")),
    req("4. Crear «Gym» (201)", "POST", "categories", "owner", status(201) + "\n" + setvar("gymId", "pm.response.json().id") + "\npm.test('EXPENSE de primer nivel', () => { const b = pm.response.json(); pm.expect(b.kind).to.eql('EXPENSE'); pm.expect(b.archived).to.eql(false); });",
        body={"name": "Gym", "kind": "EXPENSE"}),
    req("5. Mismo nombre sin distinguir mayúsculas (422 CATEGORY_NAME_TAKEN)", "POST", "categories", "owner", problem(422, "CATEGORY_NAME_TAKEN"), body={"name": "GYM", "kind": "EXPENSE"}),
    req("6. Subcategoría «Desayuno» bajo Comida (201)", "POST", "categories", "owner", status(201) + "\n" + setvar("desayunoId", "pm.response.json().id") + "\npm.test('cuelga de Comida', () => pm.expect(pm.response.json().parentId).to.eql(pm.collectionVariables.get('comidaId')));",
        body={"name": "Desayuno", "kind": "EXPENSE", "parentId": "{{comidaId}}"}),
    req("7. Subcategoría de otro tipo (422 CATEGORY_KIND_MISMATCH)", "POST", "categories", "owner", problem(422, "CATEGORY_KIND_MISMATCH"),
        body={"name": "Extra", "kind": "INCOME", "parentId": "{{comidaId}}"}),
    req("8. Subcategoría de una subcategoría (400)", "POST", "categories", "owner", problem(400, "VALIDATION_ERROR"),
        body={"name": "Pan", "kind": "EXPENSE", "parentId": "{{desayunoId}}"}, desc="Solo se admite un nivel de subcategorías."),
    req("9. Renombrar «Gym» a «Gimnasio» (200)", "PUT", "categories/{{gymId}}", "owner", status(200) + "\npm.test('renombrada', () => pm.expect(pm.response.json().name).to.eql('Gimnasio'));",
        body={"name": "Gimnasio", "kind": "EXPENSE"}),
    req("10. Renombrar con el nombre de otra (422 CATEGORY_NAME_TAKEN)", "PUT", "categories/{{gymId}}", "owner", problem(422, "CATEGORY_NAME_TAKEN"), body={"name": "salud", "kind": "EXPENSE"}),
    req("11. Beto (VIEWER) intenta crear (403 ROLE_INSUFFICIENT)", "POST", "categories", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"name": "Hack", "kind": "EXPENSE"}),
    req("12. Borrar «Gimnasio» sin movimientos (204)", "DELETE", "categories/{{gymId}}", "owner", status(204)),
    req("13. Borrar «Comida» se lleva a «Desayuno» (204)", "DELETE", "categories/{{comidaId}}", "owner", status(204)),
    req("14. Ya no aparecen (200)", "GET", "categories", "viewer", status(200) + """
const list = pm.response.json();
const names = list.map(c => c.name);
pm.test('Gimnasio, Comida y Desayuno ya no están', () => {
  pm.expect(names).to.not.include('Gimnasio');
  pm.expect(names).to.not.include('Comida');
  pm.expect(names).to.not.include('Desayuno');
});
pm.test('quedan las 15 iniciales restantes (16 menos Comida)', () => pm.expect(list).to.have.length(15));"""),
    req("15. Borrar una que no existe (404)", "DELETE", "categories/00000000-0000-4000-8000-000000000000", "owner", problem(404, "NOT_FOUND")),
]}

acc = {"name": "02 · Cuentas", "item": [
    req("1. Crear «Mi efectivo» (201)", "POST", "accounts", "owner", status(201) + """
const b = pm.response.json();
""" + setvar("cashId", "b.id") + """
pm.test('datos correctos', () => { pm.expect(b.type).to.eql('CASH'); pm.expect(b.currency).to.eql('PEN'); pm.expect(b.openingBalance).to.eql(1300); pm.expect(b.archived).to.eql(false); pm.expect(b.closingDay).to.be.undefined; });""",
        body={"name": "Mi efectivo", "type": "CASH", "currency": "PEN", "openingBalance": 1300}),
    req("2. Mismo nombre (422 ACCOUNT_NAME_TAKEN)", "POST", "accounts", "owner", problem(422, "ACCOUNT_NAME_TAKEN"), body={"name": "MI EFECTIVO", "type": "CASH", "currency": "PEN"}),
    req("3. Efectivo con día de corte (422 CARD_FIELDS_NOT_ALLOWED)", "POST", "accounts", "owner", problem(422, "CARD_FIELDS_NOT_ALLOWED"),
        body={"name": "Raro", "type": "CASH", "currency": "PEN", "closingDay": 20}),
    req("4. Crear la tarjeta «Crédito BCP» (201)", "POST", "accounts", "owner", status(201) + """
const b = pm.response.json();
""" + setvar("cardId", "b.id") + """
pm.test('con corte, pago, límite y enlace', () => { pm.expect(b.type).to.eql('CREDIT_CARD'); pm.expect(b.closingDay).to.eql(20); pm.expect(b.dueDay).to.eql(15); pm.expect(b.creditLimit).to.eql(3000); pm.expect(b.paymentUrl).to.eql('https://www.bcp.com.pe'); });""",
        body={"name": "Crédito BCP", "type": "CREDIT_CARD", "currency": "PEN", "closingDay": 20, "dueDay": 15, "creditLimit": 3000, "paymentUrl": "https://www.bcp.com.pe"}),
    req("5. Enlace peligroso javascript: (400)", "POST", "accounts", "owner", problem(400, "VALIDATION_ERROR"),
        body={"name": "Mala", "type": "SAVINGS", "currency": "PEN", "paymentUrl": "javascript:alert(1)"}, desc="Solo se admiten enlaces http/https: el enlace se muestra como botón «Abrir banco»."),
    req("6. Moneda inválida (400)", "POST", "accounts", "owner", problem(400, "VALIDATION_ERROR"), body={"name": "X", "type": "SAVINGS", "currency": "ZZZ"}),
    req("7. Nombre de 81 caracteres (400)", "POST", "accounts", "owner", problem(400, "VALIDATION_ERROR"), body={"name": "x" * 81, "type": "SAVINGS", "currency": "PEN"}),
    req("8. Saldo con 3 decimales (400)", "POST", "accounts", "owner", problem(400, "VALIDATION_ERROR"), body={"name": "Y", "type": "SAVINGS", "currency": "PEN", "openingBalance": 10.005}),
    req("9. Listar en el orden de creación (200)", "GET", "accounts", "viewer", status(200) + "\npm.test('Mi efectivo y Crédito BCP', () => pm.expect(pm.response.json().map(a => a.name)).to.eql(['Mi efectivo', 'Crédito BCP']));"),
    req("10. Detalle (200)", "GET", "accounts/{{cashId}}", "viewer", status(200) + "\npm.test('es Mi efectivo', () => pm.expect(pm.response.json().name).to.eql('Mi efectivo'));"),
    req("11. Detalle inexistente (404)", "GET", "accounts/00000000-0000-4000-8000-000000000000", "viewer", problem(404, "NOT_FOUND")),
    req("12. Editar sin enviar saldo: se conserva (200)", "PUT", "accounts/{{cashId}}", "owner", status(200) + "\npm.test('renombrada y saldo intacto', () => { const b = pm.response.json(); pm.expect(b.name).to.eql('Efectivo'); pm.expect(b.openingBalance).to.eql(1300); });",
        body={"name": "Efectivo", "type": "CASH", "currency": "PEN"}),
    req("13. El nombre de la tarjeta vale en una cuenta de otro tipo (200)", "PUT", "accounts/{{cashId}}", "owner", status(200), body={"name": "crédito bcp", "type": "CASH", "currency": "PEN"}),
    req("14. Beto (VIEWER) intenta crear (403 ROLE_INSUFFICIENT)", "POST", "accounts", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"name": "Hack", "type": "CASH", "currency": "PEN"}),
    req("15. Mismo nombre en el espacio «Negocio» (201)", "POST", "accounts", "owner", status(201) + "\n" + setvar("ws2AccountId", "pm.response.json().id"),
        body={"name": "Efectivo", "type": "CASH", "currency": "USD"}, ws="ws2Id", desc="El nombre solo debe ser único dentro de cada espacio."),
    req("16. La cuenta de «Hogar» no existe en «Negocio» (404)", "GET", "accounts/{{cashId}}", "owner", problem(404, "NOT_FOUND"), ws="ws2Id",
        desc="Aislamiento: con otro espacio activo, el id de una cuenta de Hogar no se encuentra."),
    req("17. Borrar la cuenta sin movimientos (204)", "DELETE", "accounts/{{cashId}}", "owner", status(204)),
    req("18. Ya no aparece ni se puede consultar (404)", "GET", "accounts/{{cashId}}", "owner", problem(404, "NOT_FOUND")),
]}

st = {"name": "03 · Estados de tarjeta", "item": [
    req("1. Guardar el estado de 2026-12 (200)", "PUT", "accounts/{{cardId}}/statements/2026-12", "owner", status(200) + """
const b = pm.response.json();
pm.test('fechas y montos', () => { pm.expect(b.period).to.eql('2026-12'); pm.expect(b.closingDate).to.eql('2026-12-20'); pm.expect(b.dueDate).to.eql('2027-01-15'); pm.expect(b.statementAmount).to.eql(850); pm.expect(b.minimumPayment).to.eql(120); pm.expect(b.paidAt).to.be.undefined; });""",
        body={"closingDate": "2026-12-20", "dueDate": "2027-01-15", "statementAmount": 850, "minimumPayment": 120}),
    req("2. Volver a guardar el mismo mes: se actualiza (200)", "PUT", "accounts/{{cardId}}/statements/2026-12", "owner", status(200) + "\npm.test('monto nuevo', () => pm.expect(pm.response.json().statementAmount).to.eql(900));",
        body={"closingDate": "2026-12-22", "dueDate": "2027-01-17", "statementAmount": 900}),
    req("3. Un solo estado para ese mes (200)", "GET", "accounts/{{cardId}}/statements", "viewer", status(200) + "\npm.test('1 estado con el monto 900', () => { const b = pm.response.json(); pm.expect(b).to.have.length(1); pm.expect(b[0].statementAmount).to.eql(900); });"),
    req("4. Guardar 2026-11 (200)", "PUT", "accounts/{{cardId}}/statements/2026-11", "owner", status(200),
        body={"closingDate": "2026-11-20", "dueDate": "2026-12-15"}),
    req("5. El más reciente primero (200)", "GET", "accounts/{{cardId}}/statements", "viewer", status(200) + "\npm.test('2026-12 luego 2026-11', () => pm.expect(pm.response.json().map(s => s.period)).to.eql(['2026-12', '2026-11']));"),
    req("6. Periodo inválido (400)", "PUT", "accounts/{{cardId}}/statements/2026-13", "owner", problem(400, "VALIDATION_ERROR"), body={"closingDate": "2026-12-20", "dueDate": "2027-01-15"}),
    req("7. Pago antes del corte (400)", "PUT", "accounts/{{cardId}}/statements/2027-01", "owner", problem(400, "VALIDATION_ERROR"), body={"closingDate": "2027-01-20", "dueDate": "2027-01-10"}),
    req("8. Crear una cuenta de efectivo «Billetera» (201)", "POST", "accounts", "owner", status(201) + "\n" + setvar("walletId", "pm.response.json().id"),
        body={"name": "Billetera", "type": "CASH", "currency": "PEN", "openingBalance": 27.3}),
    req("9. Estado en una cuenta que no es tarjeta (422 NOT_A_CREDIT_CARD)", "PUT", "accounts/{{walletId}}/statements/2026-12", "owner", problem(422, "NOT_A_CREDIT_CARD"),
        body={"closingDate": "2026-12-20", "dueDate": "2027-01-15"}),
    req("10. Listar estados de una cuenta que no es tarjeta (422)", "GET", "accounts/{{walletId}}/statements", "owner", problem(422, "NOT_A_CREDIT_CARD")),
    req("11. Beto (VIEWER) intenta guardar (403 ROLE_INSUFFICIENT)", "PUT", "accounts/{{cardId}}/statements/2026-12", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"closingDate": "2026-12-20", "dueDate": "2027-01-15"}),
    req("12. Los estados de Hogar no existen en «Negocio» (404)", "GET", "accounts/{{cardId}}/statements", "owner", problem(404, "NOT_FOUND"), ws="ws2Id"),
]}

types = {"name": "04 · Tipos de cuenta propios", "item": [
    req("1. Crear el tipo «Inversión» (201)", "POST", "account-types", "owner", status(201) + "\n" + setvar("typeId", "pm.response.json().id"), body={"name": "Inversión"}),
    req("2. Un tipo con el nombre de uno de la app (422 ACCOUNT_TYPE_NAME_TAKEN)", "POST", "account-types", "owner", problem(422, "ACCOUNT_TYPE_NAME_TAKEN"), body={"name": "efectivo"}),
    req("3. Beto (VIEWER) intenta crear (403 ROLE_INSUFFICIENT)", "POST", "account-types", "viewer", problem(403, "ROLE_INSUFFICIENT"), body={"name": "Hack"}),
    req("4. Otra «Billetera», de tipo «Inversión» (201)", "POST", "accounts", "owner", status(201) + "\n" + setvar("ownTypeAccountId", "pm.response.json().id"),
        body={"name": "Billetera", "type": "CUSTOM", "customTypeId": "{{typeId}}", "currency": "PEN"}, desc="Dos cuentas pueden llamarse igual si cambia el tipo o la moneda."),
    req("5. Pasarla a efectivo choca con la otra «Billetera» (422 ACCOUNT_NAME_TAKEN)", "PUT", "accounts/{{ownTypeAccountId}}", "owner", problem(422, "ACCOUNT_NAME_TAKEN"),
        body={"name": "billetera", "type": "CASH", "currency": "PEN"}),
    req("6. El tipo «BANK» ya no existe (400)", "POST", "accounts", "owner", problem(400, "VALIDATION_ERROR"), body={"name": "Banco", "type": "BANK", "currency": "PEN"}),
    req("7. Renombrar el tipo (200)", "PUT", "account-types/{{typeId}}", "owner", status(200), body={"name": "Inversiones"}),
    req("8. Listar los tipos (200)", "GET", "account-types", "viewer", status(200) + "\npm.test('solo Inversiones', () => pm.expect(pm.response.json().map(t => t.name)).to.eql(['Inversiones']));"),
    req("9. Borrar un tipo en uso (409 ACCOUNT_TYPE_IN_USE)", "DELETE", "account-types/{{typeId}}", "owner", problem(409, "ACCOUNT_TYPE_IN_USE")),
    req("10. Borrar la cuenta que lo usa (204)", "DELETE", "accounts/{{ownTypeAccountId}}", "owner", status(204)),
    req("11. Ahora el tipo se borra (204)", "DELETE", "account-types/{{typeId}}", "owner", status(204)),
]}

iso = {"name": "05 · Cabecera y aislamiento", "item": [
    req("1. Sin X-Workspace-Id (400 WORKSPACE_HEADER_REQUIRED)", "GET", "accounts", "owner", problem(400, "WORKSPACE_HEADER_REQUIRED"), ws=None),
    req("2. Con el espacio personal de Beto, siendo Ana (403 NOT_A_MEMBER)", "GET", "accounts", "owner", problem(403, "NOT_A_MEMBER"), ws="viewerPersonalWsId",
        desc="Ana manda el id de un espacio al que no pertenece."),
    req("3. Beto con el espacio de Hogar (200)", "GET", "accounts", "viewer", status(200)),
    req("4. Sin sesión (401)", "GET", "accounts", None, status(401)),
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

coll = {
  "info": {"name": "Finanzas API · Paso 3: Cuentas, estados de tarjeta y categorías",
           "description": "Prueba de los 15 endpoints de Accounts y Categories del módulo ledger. Ejecuta la colección COMPLETA y EN ORDEN con el Collection Runner: cada carpeta depende de las anteriores.\n\nRequisitos: PostgreSQL con las tablas creadas y el API corriendo. Cada corrida registra 2 personas nuevas (Ana dueña y Beto visualizador) y crea dos espacios, así que se puede repetir.",
           "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
  "variable": [{"key": k, "value": ""} for k in ["runId", "ownerEmail", "ownerToken", "ownerId", "viewerEmail", "viewerToken", "viewerId",
      "wsId", "ws2Id", "viewerPersonalWsId", "inviteToken", "comidaId", "gymId", "desayunoId", "cashId", "cardId", "walletId", "ws2AccountId", "typeId", "ownTypeAccountId"]]
      + [{"key": "baseUrl", "value": "http://localhost:8080/api/v1"}],
  "item": [prep, cat, acc, st, types, iso],
  "event": [ev("prerequest", GUARD)],
}
json.dump(coll, open("finanzas-paso3.postman_collection.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("requests:", sum(len(f["item"]) for f in coll["item"]))
