from comun import *

B = "limite-de-la-copia"
def part(name, value, extra=""): return '--%s\r\nContent-Disposition: form-data; name="%s"%s\r\n\r\n%s\r\n' % (B, name, extra, value)
def load(n, label, who, tests, file=V("backup"), **fields):
    """El archivo va dentro del cuerpo: así la colección no depende de ningún archivo del equipo."""
    r = req("%s. %s" % (n, label), "POST", "backups/restore", who, tests, ws=None, headers={"Content-Type": "multipart/form-data; boundary=" + B})
    body = part("file", file, '; filename="copia.finanzas"') if file is not None else ""
    r["request"]["body"] = {"mode": "raw", "raw": body + "".join(part(k, v) for k, v in fields.items()) + "--%s--\r\n" % B}
    return r
def download(n, label, who, tests, ws="wsId"): return req("%s. %s" % (n, label), "GET", "backups", who, tests, ws=ws)
def spaces(n, label, who, cond): return req("%s. %s" % (n, label), "GET", "workspaces", who, status(200) + check(label, cond), ws=None)
saved = status(201) + "\n" + setvar("copyId", "pm.response.json().id")

prep = {"name": "00 · Preparación", "item": [
    register("owner", "Ana Dueña", 18, True), register("viewer", "Beto Editor", 18), workspace(3),
    invite(4, "viewer", "Beto", "EDITOR"), accept(5, "viewer", "Beto"),
    account(6, "Ahorros", "savingsId", "SAVINGS"), category(7, "Sueldo de Ana", "salaryId", "INCOME"),
    req("8. Un ingreso", "POST", "transactions", "owner", status(201), body=tx("INCOME", "2026-12-01", 1500.5, "savingsId", categoryId=V("salaryId"), note="Diciembre")),
]}
copy = {"name": "01 · Descargar", "item": [
    download(1, "Un editor no puede", "viewer", problem(403, "ROLE_INSUFFICIENT")),
    download(2, "La copia de «Hogar»", "owner", status(200) + "\n" + setvar("backup", "pm.response.text()")
        + "\npm.test('Lleva su nombre', () => pm.expect(pm.response.headers.get('Content-Disposition')).to.match(/copia-hogar-.*\\.finanzas/));"
        + "\npm.test('Resume lo que tiene', () => pm.expect(JSON.parse(pm.response.text().split('\\n')[0]).counts.transactions).to.eql(1));"),
]}
restore = {"name": "02 · Cargar", "item": [
    load(1, "Sin archivo", "owner", field("file"), file=None, name="Nada"),
    load(2, "Un archivo que no es una copia", "owner", problem(422, "BACKUP_INVALID"), file="fecha,monto"),
    load(3, "Como un espacio nuevo", "owner", saved + check("Con el nombre pedido", "b.name === 'Hogar (copia)'"), name="Hogar (copia)"),
    req("4. El saldo es el mismo", "GET", "accounts/balances", "owner", status(200) + "\npm.test('1500.50', () => pm.expect(pm.response.text()).to.include('1500.5'));", ws="copyId"),
    spaces(5, "«Hogar» sigue ahí", "owner", "b.some(w => w.name === 'Hogar' && !('deletionAt' in w)) && b.some(w => w.name === 'Hogar (copia)')"),
    load(6, "Beto la carga y es suyo", "viewer", status(201) + check("Con el nombre de la copia", "b.name === 'Hogar'")),
]}
replace = {"name": "03 · Sustituir", "item": [
    load(1, "Sin contraseña", "owner", field("password"), replaceWorkspaceId=V("wsId")),
    load(2, "Con otra contraseña", "owner", problem(422, "CURRENT_PASSWORD_INCORRECT"), replaceWorkspaceId=V("wsId"), password="OtraClave2026"),
    load(3, "Beto no puede sustituir el de Ana", "viewer", problem(403, "ROLE_INSUFFICIENT"), replaceWorkspaceId=V("wsId"), password="MiClave2026"),
    load(4, "Sustituir «Hogar»", "owner", saved, replaceWorkspaceId=V("wsId"), password="MiClave2026"),
    spaces(5, "El anterior queda por eliminarse", "owner", "b.filter(w => w.name === 'Hogar').length === 2 && b.filter(w => w.deletionReason === 'SPACE').length === 1"),
    req("6. Se puede recuperar", "DELETE", "workspaces/{{wsId}}/deletion", "owner", status(200) + check("Sin fecha", "!('deletionAt' in b)"), ws=None),
]}
write(18, "Copia de seguridad", "Descarga un espacio en un archivo, lo carga como un espacio nuevo y sustituye al anterior, que se puede recuperar durante 14 días.",
    [prep, copy, restore, replace], ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId", "viewerInvite", "savingsId", "salaryId", "backup", "copyId"])
