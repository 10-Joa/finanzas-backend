from comun import *

EN, ES = {"Accept-Language": "en-US,en;q=0.9"}, {"Accept-Language": "es-PE"}
def language(n, label, value, tests, who="owner", headers=None): return req("%s. %s" % (n, label), "PUT", "me/language", who, tests, body={} if value is None else {"language": value}, ws=None, headers=headers)
def me(n, label, who, wanted): return req("%s. %s" % (n, label), "GET", "me", who, status(200) + check("Idioma " + wanted, "b.locale === '%s'" % wanted), ws=None)
def detail(text): return check("Dice " + text, "b.detail === '%s'" % text)

login = {"email": V("ownerEmail"), "password": "OtraClave2026"}
prep = {"name": "00 · Preparación", "item": [register("owner", "Ana Dueña", 20, True), register("viewer", "Beto", 20)]}
account = {"name": "01 · El idioma de la cuenta", "item": [
    me(1, "Una cuenta nueva empieza en español", "owner", "es-PE"),
    language(2, "Sin idioma", None, field("language")),
    language(3, "Un idioma que no hay", "fr", field("language")),
    language(4, "Sin sesión", "en", problem(401, "AUTH_TOKEN_INVALID"), who=None),
    language(5, "Inglés", "en", status(200) + check("Devuelve el nuevo", "b.locale === 'en-US'") + check("El nombre no cambia", "b.name === 'Ana Dueña'")),
    me(6, "Queda guardado", "owner", "en-US"),
    me(7, "El de Beto no cambia", "viewer", "es-PE"),
]}
errors = {"name": "02 · Los errores", "item": [
    req("8. En inglés", "POST", "auth/login", None, problem(401, "AUTH_INVALID_CREDENTIALS") + detail("Incorrect email or password"), body=login, ws=None, headers=EN),
    req("9. En español, el mismo código", "POST", "auth/login", None, problem(401, "AUTH_INVALID_CREDENTIALS") + detail("Correo o contraseña incorrectos"), body=login, ws=None, headers=ES),
    req("10. Sin decirlo, en español", "POST", "auth/login", None, problem(401, "AUTH_INVALID_CREDENTIALS") + detail("Correo o contraseña incorrectos"), body=login, ws=None),
    language(11, "Un campo, en inglés", "fr", field("language") + detail("The language must be es or en"), headers=EN),
]}
HEADERS = {"es": "fecha,tipo,estado,cuenta,categoría,monto,moneda,tipo de cambio,monto en moneda base,nota,proyecto,cuenta destino",
           "en": "date,type,status,account,category,amount,currency,exchange rate,amount in base currency,note,project,to account"}
def csv(n, label, lang, name): return req("%s. %s" % (n, label), "GET", "reports/export.csv?from=2023-01-01&to=2023-01-31", "owner", status(200) + """
pm.test('Cabecera', () => pm.expect(pm.response.text().replace(/^\\uFEFF/, '').trim()).to.eql('%s'));
pm.test('Nombre', () => pm.expect(pm.response.headers.get('Content-Disposition')).to.include('%s_2023-01-01'));""" % (HEADERS[lang], name), headers={"Accept-Language": lang})
space = req("12. Mi espacio", "GET", "workspaces", "owner", status(200) + "\n" + setvar("wsId", "pm.response.json()[0].id"), ws=None)
export = {"name": "03 · El CSV", "item": [space, csv(13, "En inglés", "en", "transactions"), csv(14, "En español", "es", "movimientos")]}
write(20, "Idioma", "Cada persona elige español o inglés. El idioma de los errores y del CSV lo decide Accept-Language en cada petición.", [prep, account, errors, export],
    ["runId", "ownerEmail", "ownerToken", "viewerEmail", "viewerToken", "wsId"])
