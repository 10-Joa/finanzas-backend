from comun import *

# Todos los correos llegan a tu buzón: tu+ana123@gmail.com y tu+beto123@gmail.com son la misma bandeja que tu@gmail.com.
def person(who, tag, first=False):
    pre = '''const mine = (pm.variables.get('myEmail') || '').trim();
if (!/^[^@\\s]+@[^@\\s]+$/.test(mine)) { throw new Error('Escribe tu correo en la variable myEmail de la colección (pestaña Variables) y guarda.'); }
'''
    if first: pre += "__NAMES__.forEach(name => pm.collectionVariables.set(name, ''));\npm.collectionVariables.set('verifyLink', '');\npm.collectionVariables.set('runId', Date.now());\n"
    return pre + "pm.collectionVariables.set('%sEmail', mine.replace('@', '+%s' + pm.collectionVariables.get('runId') + '@'));" % (who, tag)

def link(who): return '''const useLink = link => {
  const token = link.match(/(?:#token=|^)([\\w-]{20,})/);
  if (!token) { throw new Error('Copia el enlace del correo «Confirma tu correo» que llegó a ' + pm.collectionVariables.get('%s') + ' en la variable verifyLink de la colección y guarda.'); }
  pm.collectionVariables.set('verifyToken', token[1]);
};
pm.collectionVariables.set('verifyToken', '');
const mail = pm.variables.get('mailUrl');
const search = attempt => pm.sendRequest(mail + '/api/v1/search?query=' + encodeURIComponent('to:"' + pm.collectionVariables.get('%s') + '" subject:"Confirma"'), (error, list) => {
  const found = error ? [] : list.json().messages;
  if (found.length) { pm.sendRequest(mail + '/api/v1/message/' + found[0].ID, (failure, message) => useLink(failure ? '' : message.json().Text)); }
  else if (attempt < 20) { setTimeout(() => search(attempt + 1), 500); }
});
const pasted = (pm.variables.get('verifyLink') || '').trim();
if (pasted || !mail) { useLink(pasted); } else { search(1); }''' % (who + "Email", who + "Email")

def signup(name, who, label, tag, first=False):
    return req(name, "POST", "auth/register", None, status(201) + "\n" + setvar(who + "Token", "pm.response.json().accessToken") + check("Sin confirmar todavía", "b.user.emailVerified === false"),
        body={"name": label, "email": V(who + "Email"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, pre=person(who, tag, first), ws=None,
        desc="Llega el correo «Confirma tu correo». Copia su enlace en la variable `verifyLink` y guarda; se usa más adelante.")
def confirm(name, who): return req(name, "POST", "auth/verify-email", who, status(204) + "\n" + setvar("verifyLink", "''"), body={"token": V("verifyToken")}, ws=None, pre=link(who),
    desc="Antes, pega en `verifyLink` el enlace del correo más reciente. Al terminar bien, la variable se vacía sola.")
invitation = lambda name, tests, email: req(name, "POST", "workspaces/{{wsId}}/invitations", "owner", tests, body={"email": email, "role": "EDITOR", "sendEmail": False}, ws=None)
me = lambda name, who, value: req(name, "GET", "me", who, status(200) + check("emailVerified: %s" % value, "b.emailVerified === %s" % value), ws=None)

before = {"name": "00 · Sin confirmar", "item": [
    signup("1. Ana crea su cuenta", "owner", "Ana", "ana", True),
    req("2. Sus finanzas funcionan", "GET", "workspaces", "owner", status(200) + "\n" + setvar("wsId", "pm.response.json()[0].id"), ws=None),
    invitation("3. No puede invitar", problem(403, "EMAIL_NOT_VERIFIED"), "alguien@example.com"),
    req("4. Ni ver sus invitaciones", "GET", "me/invitations", "owner", problem(403, "EMAIL_NOT_VERIFIED"), ws=None),
]}
verify = {"name": "01 · Confirmar", "item": [
    req("1. Un enlace inventado no sirve", "POST", "auth/verify-email", "owner", problem(404, "TOKEN_INVALID_OR_EXPIRED"), body={"token": "un-token-inventado-que-no-existe"}, ws=None),
    req("2. Confirmar sin sesión", "POST", "auth/verify-email", None, problem(401, "AUTH_TOKEN_INVALID"), body={"token": "un-token-inventado-que-no-existe"}, ws=None),
    req("3. Pedir otro correo", "POST", "auth/resend-verification", "owner", status(200) + check("emailSent: true", "b.emailSent === true"), ws=None,
        desc="Hasta 5 al día por cuenta. `emailSent: false` significa que no salió: el motivo está en el log del API."),
    confirm("4. Ana confirma con el enlace del correo", "owner"),
    me("5. Ya está confirmada", "owner", "true"),
    req("6. Pulsar el enlace otra vez no molesta", "POST", "auth/verify-email", "owner", status(204), body={"token": V("verifyToken")}, ws=None),
    req("7. Pedir otro correo ya no envía nada", "POST", "auth/resend-verification", "owner", status(200) + check("emailSent: false", "b.emailSent === false"), ws=None),
]}
invited = {"name": "02 · La persona invitada", "item": [
    signup("1. Beto crea su cuenta", "guest", "Beto", "beto"),
    invitation("2. Ana ya puede invitarlo", status(201) + "\n" + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]"), V("guestEmail")),
    req("3. Beto no puede aceptar sin confirmar", "POST", "invitations/accept", "guest", problem(403, "EMAIL_NOT_VERIFIED"), body={"token": V("inviteToken")}, ws=None),
    confirm("4. Beto confirma con el enlace de su correo", "guest"),
    req("5. Ve su invitación", "GET", "me/invitations", "guest", status(200) + check("Una", "b.length === 1"), ws=None),
    req("6. La acepta", "POST", "invitations/accept", "guest", status(200) + check("Es editor", "b.role === 'EDITOR'"), body={"token": V("inviteToken")}, ws=None),
]}
write(16, "Confirmar el correo", "Comprueba qué se puede hacer antes y después de confirmar el correo.\n\n**Antes:** en `.env`, correo real configurado y `EMAIL_VERIFICATION=true` (o sin esa línea); reinicia el API y escribe tu correo en la variable `myEmail`. "
    "Las cuentas de prueba usan `tu+algo@gmail.com`, que llega a tu misma bandeja.\n\n", [before, verify, invited],
    ["runId", "ownerEmail", "ownerToken", "guestEmail", "guestToken", "wsId", "verifyToken", "inviteToken"], ("owner", "guest"))
path = "finanzas-paso16.postman_collection.json"
c = json.load(open(path, encoding="utf-8"))
c["variable"] = [{"key": "myEmail", "value": ""}, {"key": "verifyLink", "value": ""}] + c["variable"]
# Postman solo muestra un script previo por petición. En los registros, el correo lo pone su propio script
for item in [i for f in c["item"] for i in f["item"]]:
    pre = [e for e in item["event"] if e["listen"] == "prerequest"]
    if item["request"]["url"]["raw"].endswith("auth/register"): pre = pre[1:]
    lines = [line for e in pre for line in e["script"]["exec"]]
    item["event"] = [ev("prerequest", "\n".join(lines))] + [e for e in item["event"] if e["listen"] == "test"]
json.dump(c, open(path, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
