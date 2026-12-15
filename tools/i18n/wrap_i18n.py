#!/usr/bin/env python3
"""Kotlin string literalok becsomagolasa tr()-be (magyar kulcs, {0} helyorzok).

Hasznalat: wrap_i18n.py [--dry] [--all] fajl.kt ...
  --all : ekezet nelkuli literalokat is jeloltnek tekint (csak listazas, --dry-vel)
A becsomagolando literalok: ekezetes betut tartalmazok, vagy amelyek az EXTRA listaban vannak.
Kihagyja: komment, import/package, mar tr( utani, annotacio, Log., require-on kivuli kulcsok (SKIP).
"""
import re, sys

ACC = re.compile(r'[áéíóöőúüűÁÉÍÓÖŐÚÜŰ]')
EXTRA = {'Ki','Be','♫ Zene','Zene','Vissza','Szkreccs karakter','Soha','Senki','SOR','Mindig','Mindenki','Marad','Keylock (KEY gomb)','Kedvencek','Igen','Hiba:','HOSSZ','Feszes','Felszabadult:','Automatikusan','5 mp','10 mp','15 mp','20 mp','Ompoly hiba'}
SKIP_CTX = ('Log.', 'putString(', 'getString(', 'putInt(', 'getInt(', 'putBoolean(', 'getBoolean(',
            'getSharedPreferences(', 'Regex(', 'setDataSource(', '@Suppress', 'appendText(')


def parse_literal(src, i):
    """i: a nyito " helye. Vissza: (vege_index_utan, parts) ahol parts: [('s', szoveg) | ('e', kifejezes)]"""
    j = i + 1
    parts = []
    buf = ''
    while j < len(src):
        ch = src[j]
        if ch == '\\':
            buf += src[j:j + 2]
            j += 2
            continue
        if ch == '"':
            if buf:
                parts.append(('s', buf))
            return j + 1, parts
        if ch == '$':
            if j + 1 < len(src) and src[j + 1] == '{':
                depth = 0
                k = j + 1
                while k < len(src):
                    if src[k] == '{':
                        depth += 1
                    elif src[k] == '}':
                        depth -= 1
                        if depth == 0:
                            break
                    elif src[k] == '"':
                        # beagyazott literal a kifejezesben
                        k, _ = parse_literal(src, k)
                        continue
                    k += 1
                if buf:
                    parts.append(('s', buf)); buf = ''
                parts.append(('e', src[j + 2:k]))
                j = k + 1
                continue
            m = re.match(r'\$([A-Za-z_][A-Za-z0-9_]*)', src[j:])
            if m:
                if buf:
                    parts.append(('s', buf)); buf = ''
                parts.append(('e', m.group(1)))
                j += len(m.group(0))
                continue
        buf += ch
        j += 1
    raise ValueError('nyitott literal')


def process(path, dry, show_all):
    src = open(path, encoding='utf-8').read()
    # "a" +\n "b" osszefuzesek egy literalla (igy egy kulcs lesz egy mondat)
    prev = None
    while prev != src:
        prev = src
        src = re.sub(r'"((?:[^"\\$\n]|\\.)*)"\s*\+\s*\n\s*"', r'"\1', src)
    out = []
    i = 0
    n = len(src)
    changes = []
    while i < n:
        # kommentek
        if src.startswith('//', i):
            k = src.find('\n', i)
            k = n if k < 0 else k
            out.append(src[i:k]); i = k; continue
        if src.startswith('/*', i):
            k = src.find('*/', i) + 2
            out.append(src[i:k]); i = k; continue
        if src[i] == "'":
            m = re.match(r"'(\\.|[^\\'])'", src[i:])
            if m:
                out.append(m.group(0)); i += len(m.group(0)); continue
        if src[i] == '"':
            end, parts = parse_literal(src, i)
            lit = src[i:end]
            text = ''.join(p[1] for p in parts if p[0] == 's')
            line_start = src.rfind('\n', 0, i) + 1
            line = src[line_start:src.find('\n', i)]
            before = src[max(0, i - 4):i]
            is_ui = bool(ACC.search(text)) or text.strip() in EXTRA
            skip = (before.endswith('tr(') or line.lstrip().startswith(('import ', 'package '))
                    or any(c in line for c in SKIP_CTX))
            if is_ui and not skip:
                exprs = []
                key = ''
                for kind, v in parts:
                    if kind == 's':
                        key += v
                    else:
                        key += '{%d}' % len(exprs)
                        exprs.append(v)
                new = 'tr("' + key + '"' + ''.join(', ' + e for e in exprs) + ')'
                changes.append((src.count('\n', 0, i) + 1, lit, new))
                out.append(new)
            else:
                if show_all and text.strip() and re.search(r'[A-Za-z]{2}', text) and not skip:
                    changes.append((src.count('\n', 0, i) + 1, lit, '(?)'))
                out.append(lit)
            i = end
            continue
        out.append(src[i]); i += 1
    res = ''.join(out)
    for ln, a, b in changes:
        print(f'{path}:{ln}: {a}  ->  {b}')
    if not dry and res != src:
        if 'tr(' in res and 'import hu.ompolytecso.android.i18n.tr' not in res:
            res = re.sub(r'^(package [^\n]+\n)', r'\1\nimport hu.ompolytecso.android.i18n.tr\n', res, count=1)
        open(path, 'w', encoding='utf-8').write(res)


if __name__ == '__main__':
    args = sys.argv[1:]
    dry = '--dry' in args
    show_all = '--all' in args
    for p in [a for a in args if not a.startswith('--')]:
        process(p, dry, show_all)
