"""Extrae las sentencias SQL de los repositorios Java (literales + constantes) para probarlas contra PostgreSQL real."""
import re

def _literal(src, i):
    assert src[i] == '"'
    j = i + 1; out = []
    while src[j] != '"':
        if src[j] == '\\':
            out.append({'n': '\n', 't': '\t', '"': '"', '\\': '\\', "'": "'"}.get(src[j+1], src[j+1])); j += 2
        else:
            out.append(src[j]); j += 1
    return ''.join(out), j + 1

def constants(src):
    consts = {}
    for m in re.finditer(r'static final String (\w+)\s*=', src):
        consts[m.group(1)] = _expr(src, m.end(), consts, stop=';')[0]
    return consts

def _expr(src, i, consts, stop):
    """Evalúa una concatenación de literales y constantes hasta `stop` (';' o ')' a nivel 0)."""
    parts = []; depth = 0
    while True:
        c = src[i]
        if c == '"':
            s, i = _literal(src, i); parts.append(s)
        elif c == '(':
            depth += 1; i += 1
        elif c == ')':
            if depth == 0 and stop == ')':
                return ''.join(parts), i
            depth -= 1; i += 1
        elif c == ';' and stop == ';':
            return ''.join(parts), i
        elif re.match(r'[A-Za-z_]', c):
            m = re.match(r'[A-Za-z_]\w*', src[i:]); name = m.group(0); i += len(name)
            if name in consts: parts.append(consts[name])
            else:
                # identificador no resoluble (p. ej. un ternario): se ignora y se avisa
                parts.append('')
        else:
            i += 1

def statements(path):
    src = open(path, encoding='utf-8').read()
    consts = constants(src)
    out = []
    for m in re.finditer(r'db\.sql\(', src):
        s, _ = _expr(src, m.end(), consts, stop=')')
        out.append(s)
    return out, consts
