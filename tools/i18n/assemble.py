#!/usr/bin/env python3
"""Az androidos szotarak osszeallitasa: PC-s forditasok + kozeli egyezesek + sajat (tr/<lang>.tsv)."""
import json, re, os, sys

WS = re.compile(r'\s+')
T = os.path.dirname(os.path.abspath(__file__))
OUT = '/home/claude/ompoly-tecso3-android/app/src/main/assets/i18n'
pc = json.load(open(f'{T}/pc_dicts.json'))
keys = json.load(open(f'{T}/android_keys.json'))
near = json.load(open(f'{T}/near.json'))
final = {int(i): k for i, k in (l.split('\t', 1) for l in open(f'{T}/final.txt').read().split('\n') if l)}
PH = re.compile(r'\{\d+\}')
problems = 0
for lang, d in sorted(pc.items()):
    dn = {WS.sub(' ', k).strip(): v for k, v in d.items()}
    out = {}
    for k in keys:
        if k in dn:
            out[k] = dn[k]
        elif k in near and near[k] in dn:
            v = dn[near[k]]
            if k.isupper() or k == k.upper():
                v = v.upper()
            if not k.endswith('…') and v.endswith('…'):
                v = v[:-1]
            out[k] = v
    tsv = f'{T}/tr/{lang}.tsv'
    if os.path.exists(tsv):
        for line in open(tsv, encoding='utf-8').read().split('\n'):
            if not line.strip():
                continue
            i, v = line.split('\t', 1)
            k = final[int(i)]
            if lang == 'fr':
                # francia tipografia (mint a PC-n): NBSP a : ; ? ! % » elott es « utan
                v = re.sub(r' ([:;?!%»])', '\u00a0\\1', v).replace('« ', '«\u00a0')
            out[k] = v
            if sorted(PH.findall(k)) != sorted(PH.findall(v)):
                print(f'{lang}: helyorzo-elteres: {k!r} -> {v!r}'); problems += 1
        missing = [final[i] for i in final if final[i] not in out]
        if missing:
            print(f'{lang}: hianyzik {len(missing)}: {missing[:3]}'); problems += 1
    os.makedirs(OUT, exist_ok=True)
    json.dump(out, open(f'{OUT}/{lang}.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=0, sort_keys=True)
    print(lang, len(out), 'sajat' if os.path.exists(tsv) else 'CSAK PC')
sys.exit(1 if problems else 0)
