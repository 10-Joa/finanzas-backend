"""Ejecuta SQL con parámetros nombrados (:name) emulando el binding TIPADO de R2DBC (PREPARE con tipos + EXECUTE)."""
import re, uuid, itertools
import psycopg2, psycopg2.extras
psycopg2.extras.register_uuid()
_ids = itertools.count(1)

class Rows(list):
    cols = []


def connect():
    c = psycopg2.connect(host='localhost', user='claude', password='x', dbname='finanzas'); c.autocommit = True; return c

def run(cur, sql, params):
    """params: nombre -> (tipo_pg, valor). Cada nombre debe aparecer UNA sola vez en el SQL (así lo exige el código)."""
    names = [m.group(1) for m in re.finditer(r'(?<!:):([A-Za-z_]\w*)', sql)]
    dup = {n for n in names if names.count(n) > 1}
    assert not dup, f"parámetro nombrado repetido: {dup}"
    missing = [n for n in names if n not in params]; assert not missing, f"faltan parámetros: {missing}"
    extra = [n for n in params if n not in names]; assert not extra, f"parámetros que sobran: {extra}"
    order = names
    pg_sql = re.sub(r'(?<!:):([A-Za-z_]\w*)', lambda m: f'${order.index(m.group(1)) + 1}', sql)
    name = f's{next(_ids)}'
    cur.execute(f"PREPARE {name}({', '.join(params[n][0] for n in order)}) AS {pg_sql}")
    try:
        cur.execute(f"EXECUTE {name}({', '.join(['%s'] * len(order))})", [params[n][1] for n in order])
        if cur.description:
            rows = Rows(cur.fetchall()); rows.cols = [d.name for d in cur.description]; return rows
        return cur.rowcount
    finally:
        cur.execute(f"DEALLOCATE {name}")
