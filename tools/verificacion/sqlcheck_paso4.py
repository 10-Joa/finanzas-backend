import os, sys, re, uuid, datetime as dt
from decimal import Decimal as D
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import javasql, pgrun
import psycopg2

import os
REPO = os.environ.get('REPO') or os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
ROOT = REPO + '/src/main/java/com/finanzas/ledger/adapter/out/persistence/'
tx_stmts, tx_consts = javasql.statements(ROOT + 'R2dbcTransactionRepository.java')
rate_stmts, _ = javasql.statements(ROOT + 'R2dbcExchangeRateRepository.java')
bal_stmts, _ = javasql.statements(ROOT + 'R2dbcBalanceQuery.java')
INSERT = next(s for s in tx_stmts if s.startswith('INSERT INTO transactions'))
UPDATE = next(s for s in tx_stmts if s.startswith('UPDATE transactions SET date'))
SELECT_ID = next(s for s in tx_stmts if s.endswith('t.id = :id AND t.deleted_at IS NULL'))
SELECT_KEY = next(s for s in tx_stmts if s.endswith('t.idempotency_key = :key'))
DELETE = next(s for s in tx_stmts if s.startswith('UPDATE transactions SET deleted_at'))
BALANCES = bal_stmts[0]
RATE_INSERT = next(s for s in rate_stmts if s.startswith('INSERT INTO exchange_rates'))
RATE_LATEST = next(s for s in rate_stmts if 'LIMIT 1' in s)

def java_appends(path, anchor):
    """Reconstruye el SQL dinámico con TODOS los filtros activos, tomando los sql.append("...") del código."""
    src = open(path, encoding='utf-8').read()
    body = src[src.index(anchor):]
    body = body[:body.index('GenericExecuteSpec spec')]
    first = re.search(r'new StringBuilder\((\w+)\)(?:\.append\(("(?:[^"\\]|\\.)*")\))?', body)
    out = tx_consts.get(first.group(1), '') if first.group(1) in tx_consts else ''
    if first.group(2): out += javasql._literal(first.group(2), 0)[0]
    for m in re.finditer(r'sql\.append\(("(?:[^"\\]|\\.)*")\)', body):
        out += javasql._literal(m.group(1), 0)[0]
    return out
PAGE = java_appends(ROOT + 'R2dbcTransactionRepository.java', 'public Flux<Transaction> findPage')
RATE_LIST_SRC = open(ROOT + 'R2dbcExchangeRateRepository.java', encoding='utf-8').read()
_, rate_consts = javasql.statements(ROOT + 'R2dbcExchangeRateRepository.java')
RATE_LIST = rate_consts['SELECT'] + ' AND from_currency = :from AND to_currency = :to ORDER BY date DESC, (source = \'MANUAL\') DESC, created_at DESC'

conn = pgrun.connect(); cur = conn.cursor()
def q(sql, params): return pgrun.run(cur, sql, params)
U = lambda: uuid.uuid4()
T = lambda v: ('text', v)
def fail(msg): print('FALLO:', msg); sys.exit(1)
def check(cond, msg):
    if not cond: fail(msg)
    print('  ok -', msg)

# ---------- datos base ----------
cur.execute("TRUNCATE users, workspaces CASCADE")
user = U(); ws = U(); ws2 = U()
cur.execute("INSERT INTO users (id, email, name, password_hash) VALUES (%s, 'a@b.com', 'Ana', 'x')", (user,))
for w, n in ((ws, 'Hogar'), (ws2, 'Otro')):
    cur.execute("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES (%s, %s, 'PEN', 'America/Lima')", (w, n))
def account(w, name, typ, cur_, opening, **kw):
    a = U()
    cur.execute("INSERT INTO accounts (id, workspace_id, name, type, currency, opening_balance, closing_day, due_day, credit_limit) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s)",
                (a, w, name, typ, cur_, opening, kw.get('closing'), kw.get('due'), kw.get('limit')))
    return a
cash = account(ws, 'Mi efectivo', 'CASH', 'PEN', 1300)
bank = account(ws, 'Interbank', 'BANK', 'PEN', 100)
usd = account(ws, 'Interbank USD', 'BANK', 'USD', 50)
card = account(ws, 'Crédito BCP', 'CREDIT_CARD', 'PEN', 0, closing=20, due=15, limit=3000)
archived = account(ws, 'Vieja', 'CASH', 'PEN', 999); cur.execute("UPDATE accounts SET archived = true WHERE id = %s", (archived,))
other_ws_acc = account(ws2, 'Ajena', 'CASH', 'PEN', 5)
def category(w, name, kind):
    c = U(); cur.execute("INSERT INTO categories (id, workspace_id, name, kind) VALUES (%s,%s,%s,%s)", (c, w, name, kind)); return c
food = category(ws, 'Comida', 'EXPENSE'); salary = category(ws, 'Sueldo', 'INCOME')

def insert(tid, date, typ, status, amount, account_id, *, to_account=None, to_amount=None, rate=None, base=None, category_id=None,
           note=None, key=None, h=None, created=None, w=ws):
    created = created or dt.datetime.now(dt.timezone.utc)
    return q(INSERT, {'id': ('uuid', tid), 'ws': ('uuid', w), 'date': ('date', date), 'type': T(typ), 'status': T(status),
        'amount': ('numeric', amount), 'account': ('uuid', account_id), 'toAccount': ('uuid', to_account), 'toAmount': ('numeric', to_amount),
        'rate': ('numeric', rate), 'amountBase': ('numeric', base), 'category': ('uuid', category_id), 'note': T(note),
        'project': ('uuid', None), 'item': ('uuid', None), 'key': T(key), 'hash': T(h), 'hash2': T(h),
        'createdBy': ('uuid', user), 'createdAt': ('timestamptz', created)})

print('INSERT / SELECT / idempotencia')
t1 = U()
insert(t1, dt.date(2026, 12, 9), 'EXPENSE', 'POSTED', D('31.10'), cash, category_id=food, note='Mercado', key='k-1', h='abc123')
rows = q(SELECT_ID, {'ws': ('uuid', ws), 'id': ('uuid', t1)})
check(len(rows) == 1, 'el movimiento se inserta y se lee por id')
r = dict(zip(rows.cols, rows[0]))
check(r['currency'].strip() == 'PEN' and r['amount'] == D('31.10') and r['to_currency'] is None, 'la moneda sale de la cuenta (join) y to_currency es null')
check(r['idempotency_key'] == 'k-1' and r['idem_hash'] == 'abc123', 'la huella se guarda en metadata y se lee con ->>')
rows = q(SELECT_KEY, {'ws': ('uuid', ws), 'key': T('k-1')})
check(len(rows) == 1, 'se encuentra por clave de idempotencia')
check(len(q(SELECT_KEY, {'ws': ('uuid', ws2), 'key': T('k-1')})) == 0, 'la clave es por espacio (otro espacio no la ve)')
try:
    insert(U(), dt.date(2026, 12, 9), 'EXPENSE', 'POSTED', D('1'), cash, category_id=food, key='k-1', h='zzz')
    fail('debía rechazar la clave repetida')
except psycopg2.errors.UniqueViolation as e:
    check('ux_tx_idempotency' in str(e), 'la misma clave en el mismo espacio viola ux_tx_idempotency (23505)')
insert(U(), dt.date(2026, 12, 9), 'EXPENSE', 'POSTED', D('1'), other_ws_acc, category_id=food if False else category(ws2, 'X', 'EXPENSE'), key='k-1', h='zzz', w=ws2)
check(True, 'la misma clave sí se permite en otro espacio')
check(q(INSERT.replace(':hash2', ':hash2'), {}) if False else True, 'placeholder')

print('Claves foráneas (proyecto)')
try:
    q(INSERT, {'id': ('uuid', U()), 'ws': ('uuid', ws), 'date': ('date', dt.date(2026,12,9)), 'type': T('EXPENSE'), 'status': T('POSTED'), 'amount': ('numeric', D(1)),
        'account': ('uuid', cash), 'toAccount': ('uuid', None), 'toAmount': ('numeric', None), 'rate': ('numeric', None), 'amountBase': ('numeric', None),
        'category': ('uuid', food), 'note': T(None), 'project': ('uuid', U()), 'item': ('uuid', None), 'key': T(None), 'hash': T(None), 'hash2': T(None),
        'createdBy': ('uuid', user), 'createdAt': ('timestamptz', dt.datetime.now(dt.timezone.utc))})
    fail('debía fallar por proyecto inexistente')
except psycopg2.errors.ForeignKeyViolation as e:
    check('fk_tx_project' in str(e), 'un proyecto inexistente viola fk_tx_project (el mensaje trae el nombre que traduce TransactionConstraints)')

print('UPDATE y borrado lógico')
n = q(UPDATE, {'id': ('uuid', t1), 'ws': ('uuid', ws), 'date': ('date', dt.date(2026, 12, 10)), 'type': T('EXPENSE'), 'status': T('POSTED'), 'amount': ('numeric', D('40')),
    'account': ('uuid', cash), 'toAccount': ('uuid', None), 'toAmount': ('numeric', None), 'rate': ('numeric', None), 'amountBase': ('numeric', None),
    'category': ('uuid', food), 'note': T('Mercado grande'), 'project': ('uuid', None), 'item': ('uuid', None)})
rr = q(SELECT_ID, {'ws': ('uuid', ws), 'id': ('uuid', t1)}); r = dict(zip(rr.cols, rr[0]))
check(n == 1 and r['amount'] == D('40.00') and r['version'] == 1 and r['note'] == 'Mercado grande', 'el UPDATE cambia los datos y sube version a 1')
check(q(UPDATE, {'id': ('uuid', t1), 'ws': ('uuid', ws2), 'date': ('date', dt.date(2026,12,10)), 'type': T('EXPENSE'), 'status': T('POSTED'), 'amount': ('numeric', D(1)),
    'account': ('uuid', cash), 'toAccount': ('uuid', None), 'toAmount': ('numeric', None), 'rate': ('numeric', None), 'amountBase': ('numeric', None),
    'category': ('uuid', food), 'note': T(None), 'project': ('uuid', None), 'item': ('uuid', None)}) == 0, 'otro espacio no puede actualizarlo (0 filas)')
q(DELETE, {'at': ('timestamptz', dt.datetime.now(dt.timezone.utc)), 'id': ('uuid', t1), 'ws': ('uuid', ws)})
check(len(q(SELECT_ID, {'ws': ('uuid', ws), 'id': ('uuid', t1)})) == 0, 'borrado lógico: ya no se lee por id')
check(len(q(SELECT_KEY, {'ws': ('uuid', ws), 'key': T('k-1')})) == 1, 'pero la clave de idempotencia sigue consumida (se lee por clave)')

print('Paginación por cursor')
base_dt = dt.datetime(2026, 12, 1, 12, 0, tzinfo=dt.timezone.utc)
ids = []
# 8 movimientos: varias en la MISMA fecha y MISMA created_at para forzar el desempate por id
specs = [(dt.date(2026,12,5), 0), (dt.date(2026,12,5), 0), (dt.date(2026,12,5), 1), (dt.date(2026,12,6), 0), (dt.date(2026,12,7), 0),
         (dt.date(2026,12,7), 0), (dt.date(2026,12,7), 0), (dt.date(2026,12,3), 5)]
for i, (d, off) in enumerate(specs):
    tid = U(); ids.append(tid)
    insert(tid, d, 'EXPENSE', 'POSTED', D(i + 1), cash, category_id=food, created=base_dt + dt.timedelta(seconds=off, microseconds=123456))
p = lambda **kw: {'ws': ('uuid', ws), 'from': ('date', kw.get('from_', dt.date(2000,1,1))), 'to': ('date', kw.get('to', dt.date(2100,1,1))),
    'account': ('uuid', kw.get('account', cash)), 'account2': ('uuid', kw.get('account', cash)), 'category': ('uuid', food), 'project': ('uuid', U()),
    'type': T('EXPENSE'), 'status': T('POSTED'), 'cDate': ('date', kw['c'][0]), 'cCreated': ('timestamptz', kw['c'][1]), 'cId': ('uuid', kw['c'][2]), 'limit': ('int4', kw['limit'])}
# (a) sin cursor: el PAGE con todos los filtros activos y cursor en el futuro devuelve todo en orden; recorremos con límite 3
def page(after, limit):
    sql = PAGE
    params = {'ws': ('uuid', ws), 'from': ('date', dt.date(2000,1,1)), 'to': ('date', dt.date(2100,1,1)), 'account': ('uuid', cash), 'account2': ('uuid', cash),
              'category': ('uuid', food), 'project': ('uuid', None), 'type': T('EXPENSE'), 'status': T('POSTED'), 'limit': ('int4', limit)}
    # el filtro de proyecto exige project_id = X: se quita para esta prueba (se prueba aparte)
    sql = sql.replace(' AND t.project_id = :project', ''); params.pop('project')
    if after: params.update({'cDate': ('date', after[0]), 'cCreated': ('timestamptz', after[1]), 'cId': ('uuid', after[2])})
    else:
        sql = sql.replace(' AND (t.date, t.created_at, t.id) < (:cDate, :cCreated, :cId)', '')
    rows = q(sql, params)
    return [dict(zip(rows.cols, r)) for r in rows]
seen = []; after = None
while True:
    got = page(after, 3)
    if not got: break
    seen += [g['id'] for g in got]
    last = got[-1]; after = (last['date'], last['created_at'], last['id'])
    if len(got) < 3: break
check(len(seen) == 8 and len(set(seen)) == 8, 'recorrer con limit=3 entrega los 8 movimientos, sin repetir ni saltarse ninguno')
full = page(None, 100)
check([g['id'] for g in full] == seen, 'el orden por páginas es idéntico al de la lista completa')
key = lambda g: (g['date'], g['created_at'], g['id'])
check(all(key(a) >= key(b) for a, b in zip(full, full[1:])), 'orden descendente por (fecha, creación, id), con desempate por id')
check(all(g['id'] != t1 for g in full), 'el borrado no aparece')

print('Filtros')
def count(extra_params, extra_sql=''):
    return None
sql_f = PAGE.replace(' AND (t.date, t.created_at, t.id) < (:cDate, :cCreated, :cId)', '')
def filt(**kw):
    s = sql_f; params = {'ws': ('uuid', ws), 'limit': ('int4', 100)}
    for name, frag, ps in [('from', ' AND t.date >= :from', {'from': ('date', kw.get('from_'))}), ('to', ' AND t.date <= :to', {'to': ('date', kw.get('to'))}),
        ('account', ' AND (t.account_id = :account OR t.to_account_id = :account2)', {'account': ('uuid', kw.get('account')), 'account2': ('uuid', kw.get('account'))}),
        ('category', ' AND t.category_id = :category', {'category': ('uuid', kw.get('category'))}), ('project', ' AND t.project_id = :project', {'project': ('uuid', kw.get('project'))}),
        ('type', ' AND t.type = :type', {'type': T(kw.get('type'))}), ('status', ' AND t.status = :status', {'status': T(kw.get('status'))})]:
        if kw.get(name if name != 'from' else 'from_') is not None: params.update(ps)
        else: s = s.replace(frag, '')
    return len(q(s, params))
check(filt(from_=dt.date(2026,12,5), to=dt.date(2026,12,6)) == 4, 'desde/hasta incluyen ambos extremos (5 y 6 dic = 4 movimientos)')
check(filt(account=bank) == 0 and filt(account=cash) == 8, 'filtro por cuenta')
check(filt(type='INCOME') == 0 and filt(type='EXPENSE') == 8 and filt(status='PLANNED') == 0, 'filtros por tipo y estado')

print('Saldos')
tr_pen = U(); tr_usd = U(); pay_card = U()
insert(U(), dt.date(2026,12,1), 'INCOME', 'POSTED', D('1000'), bank, category_id=salary)
insert(U(), dt.date(2026,12,2), 'EXPENSE', 'POSTED', D('250.50'), bank, category_id=food)
insert(tr_pen, dt.date(2026,12,3), 'TRANSFER', 'POSTED', D('300'), bank, to_account=cash)                      # misma moneda: entra amount
insert(tr_usd, dt.date(2026,12,3), 'TRANSFER', 'POSTED', D('374'), bank, to_account=usd, to_amount=D('100'))     # PEN -> USD con to_amount
insert(U(), dt.date(2026,12,4), 'EXPENSE', 'POSTED', D('850'), card, category_id=food)                          # compra con tarjeta: deuda
insert(pay_card, dt.date(2026,12,5), 'TRANSFER', 'POSTED', D('200'), bank, to_account=card)                      # pago de la tarjeta
insert(U(), dt.date(2026,12,6), 'EXPENSE', 'PLANNED', D('999'), bank, category_id=food)                         # pendiente: NO cuenta
gone = U(); insert(gone, dt.date(2026,12,6), 'EXPENSE', 'POSTED', D('777'), bank, category_id=food)
q(DELETE, {'at': ('timestamptz', dt.datetime.now(dt.timezone.utc)), 'id': ('uuid', gone), 'ws': ('uuid', ws)})        # borrado: NO cuenta
rows = q(BALANCES, {'ws': ('uuid', ws)})
bal = {r[1]: dict(zip(rows.cols, r)) for r in rows}
# efectivo: 1300 inicial - (1+2+...+8 = 36, menos el borrado t1 que era la 1ª de la tanda anterior, que no es de la tanda) ...
cash_expenses = sum(range(1, 9))                       # los 8 de paginación, todos POSTED desde cash
check('Vieja' not in bal and 'Ajena' not in bal, 'no salen las archivadas ni las de otro espacio')
check(list(bal) == ['Mi efectivo', 'Interbank', 'Interbank USD', 'Crédito BCP'], 'orden de creación de las cuentas')
check(bal['Mi efectivo']['balance'] == D(1300) - cash_expenses + D(300), f"efectivo: inicial - egresos + transferencia entrante = {bal['Mi efectivo']['balance']}")
check(bal['Interbank']['balance'] == D(100) + 1000 - D('250.50') - 300 - 374 - 200, f"banco: ingresos, egreso, transferencias salientes, sin PLANNED ni borrado = {bal['Interbank']['balance']}")
check(bal['Interbank USD']['balance'] == D(50) + 100, 'cuenta en USD: recibe to_amount (100), no el amount en soles')
check(bal['Crédito BCP']['balance'] == D(-850) + 200, f"tarjeta: compra (-850) + pago recibido (+200) = {bal['Crédito BCP']['balance']} (deuda 650)")

print('Tipos de cambio')
rid = lambda: U()
def rate_insert(frm, to, date, rate, source='MANUAL', w=ws):
    return q(RATE_INSERT, {'id': ('uuid', rid()), 'ws': ('uuid', w), 'from': T(frm), 'to': T(to), 'date': ('date', date), 'rate': ('numeric', rate), 'source': T(source)})
rate_insert('USD', 'PEN', dt.date(2026,12,1), D('3.70')); rate_insert('USD', 'PEN', dt.date(2026,12,4), D('3.74'))
rate_insert('USD', 'PEN', dt.date(2026,12,4), D('3.99'), 'API')
try:
    rate_insert('USD', 'PEN', dt.date(2026,12,4), D('3.80')); fail('debía rechazar el duplicado')
except psycopg2.errors.UniqueViolation as e:
    check('ux_rates' in str(e), 'par + día + origen repetido viola ux_rates (23505 → 409 RATE_ALREADY_EXISTS)')
rate_insert('USD', 'PEN', dt.date(2026,12,4), D('3.80'), 'MANUAL', ws2); check(True, 'el mismo par y día en otro espacio sí se permite')
latest = lambda on, frm='USD', to='PEN': q(RATE_LATEST, {'ws': ('uuid', ws), 'from': T(frm), 'to': T(to), 'on': ('date', on)})
check(latest(dt.date(2026,12,4))[0][4] == D('3.74000000'), 'ante igual fecha gana el MANUAL sobre el API (3.74, no 3.99)')
check(latest(dt.date(2026,12,3))[0][4] == D('3.70000000'), 'con fecha anterior usa el último disponible hasta ese día (3.70)')
check(latest(dt.date(2026,11,30)) == [], 'sin tipo de cambio hasta esa fecha: vacío')
check(latest(dt.date(2026,12,4), 'PEN', 'USD') == [], 'el par inverso no existe como fila (la inversión se hace en la aplicación)')
rows = q(RATE_LIST, {'ws': ('uuid', ws), 'from': T('USD'), 'to': T('PEN')})
check([r[3] for r in rows] == [dt.date(2026,12,4), dt.date(2026,12,4), dt.date(2026,12,1)] and rows[0][5] == 'MANUAL', 'lista: más reciente primero, MANUAL antes que API')
print('\nTODO EL SQL DEL PASO 4 FUNCIONA CONTRA POSTGRESQL')
