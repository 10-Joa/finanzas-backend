from comun import *

# Los correos llegan a myEmail. En tu Postman lo escribes tú; en run-postman.sh llegan a Mailpit, y de ahí se lee el enlace.
MY_EMAIL = '''if (!/^[^@\\s]+@[^@\\s]+$/.test(pm.variables.get('myEmail') || '')) {
  throw new Error('Escribe tu correo en la variable myEmail de la colección (pestaña Variables) y guarda.');
}'''
RESET = '''const useLink = link => {
  const token = link.match(/(?:#token=|^)([\\w-]{20,})/);
  if (!token) { throw new Error('Copia el enlace del correo «Recupera tu contraseña» en la variable resetLink de la colección y guarda.'); }
  pm.collectionVariables.set('resetToken', token[1]);
};
pm.collectionVariables.set('resetToken', '');
const mail = pm.variables.get('mailUrl');
const search = attempt => pm.sendRequest(mail + '/api/v1/search?query=' + encodeURIComponent('to:"' + pm.variables.get('myEmail') + '" subject:"Recupera"'), (error, list) => {
  const found = error ? [] : list.json().messages;
  if (found.length) { pm.sendRequest(mail + '/api/v1/message/' + found[0].ID, (failure, message) => useLink(failure ? '' : message.json().Text)); }
  else if (attempt < 20) { setTimeout(() => search(attempt + 1), 500); }
});
const pasted = (pm.variables.get('resetLink') || '').trim();
if (pasted || !mail) { useLink(pasted); } else { search(1); }'''
sent = lambda value: check("emailSent: %s" % value, "b.emailSent === %s" % value)
login_body = {"email": V("myEmail"), "password": V("newPassword")}

invitations = {"name": "00 · Invitación por correo", "item": [
    register("owner", "Ana Dueña", 14, True), workspace(2),
    req("3. Ana invita a tu correo", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + "\n"
        + setvar("inviteToken", "pm.response.json().link.split('#token=')[1]") + sent("true"),
        body={"email": V("myEmail"), "role": "EDITOR"}, ws=None, pre=MY_EMAIL,
        desc="Revisa tu bandeja (y spam). `emailSent: false` significa que el correo no salió: el motivo está en el log del API."),
    req("4. El enlace es válido", "POST", "invitations/preview", None, status(200) + check("Es para tu correo", "b.workspaceName === 'Hogar' && b.role === 'EDITOR'"),
        body={"token": V("inviteToken")}, ws=None),
    req("5. Invitar sin enviar correo", "POST", "workspaces/{{wsId}}/invitations", "owner", status(201) + sent("false") + check("Trae el enlace", "b.link.includes('#token=')"),
        body={"email": "sin.correo@example.com", "role": "VIEWER", "sendEmail": False}, ws=None),
]}
reset = {"name": "01 · Recuperar contraseña", "item": [
    req("1. Crear tu cuenta (201, o 409 si ya existe)", "POST", "auth/register", None, "// Estado 201\npm.test('Estado 201 o 409', () => pm.expect(pm.response.code).to.be.oneOf([201, 409]));",
        body={"name": "Mi cuenta", "email": V("myEmail"), "password": "MiClave2026", "timezone": "America/Lima", "baseCurrency": "PEN"}, ws=None, pre=MY_EMAIL),
    req("2. Olvidé mi contraseña", "POST", "auth/forgot-password", None, status(202), body={"email": V("myEmail")}, ws=None, pre=MY_EMAIL,
        desc="Copia el enlace del correo en la variable `resetLink` y guarda. Como máximo 5 correos por hora a la misma dirección; a partir de ahí responde igual, pero no envía."),
    req("3. Un correo sin cuenta responde igual", "POST", "auth/forgot-password", None, status(202), body={"email": "nadie.{{runId}}@example.com"}, ws=None),
    req("4. Contraseña nueva con el enlace del correo", "POST", "auth/reset-password", None, status(204) + "\n" + setvar("resetLink", "''"),
        body={"token": V("resetToken"), "newPassword": V("newPassword")}, ws=None, pre=RESET),
    req("5. El enlace ya no sirve otra vez", "POST", "auth/reset-password", None, problem(404, "TOKEN_INVALID_OR_EXPIRED"),
        body={"token": V("resetToken"), "newPassword": V("newPassword")}, ws=None),
    req("6. Entrar con la contraseña nueva", "POST", "auth/login", None, status(200) + "\n" + setvar("myToken", "pm.response.json().accessToken"), body=login_body, ws=None),
    req("7. Aceptar la invitación", "POST", "invitations/accept", "my", status(200), body={"token": V("inviteToken")}, ws=None),
]}
write(14, "Correo real", "Envía de verdad una invitación y una recuperación de contraseña.\n\n**Antes:** configura `.env` (ver `.env.example`), reinicia el API y escribe tu correo en la variable `myEmail`. "
    "**Si ya tienes una cuenta con ese correo en tu base, su contraseña pasará a ser la de `newPassword`.**\n\n", [invitations, reset],
    ["runId", "ownerEmail", "ownerToken", "wsId", "inviteToken", "resetToken", "myToken"], ("owner",))
path = "finanzas-paso14.postman_collection.json"
c = json.load(open(path, encoding="utf-8"))
c["variable"] = [{"key": "myEmail", "value": ""}, {"key": "resetLink", "value": ""}, {"key": "newPassword", "value": "NuevaClave2026"}] + c["variable"]
c["item"][1]["item"][0]["name"] = "1. Crear tu cuenta (201, o 409 si ya existe)"
# Postman solo muestra un script previo por petición
for item in [i for f in c["item"] for i in f["item"]]:
    pre = [e for e in item["event"] if e["listen"] == "prerequest"]
    lines = [line for e in pre for line in e["script"]["exec"]]
    item["event"] = [ev("prerequest", "\n".join(lines))] + [e for e in item["event"] if e["listen"] == "test"]
json.dump(c, open(path, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
