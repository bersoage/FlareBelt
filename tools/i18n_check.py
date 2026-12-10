"""Compara una traducción con values/strings.xml: mismos nombres, mismos placeholders,
apóstrofos escapados, plurales con las cantidades del idioma y XML válido.
Uso (desde la raíz del repo): python -I tools/i18n_check.py app/src/main/res/values-de/strings.xml"""
import re
import sys
import xml.etree.ElementTree as ET

PH = re.compile(r"%(\d+\$)?[sd]")
QTY = {"ru": {"one", "few", "many", "other"}, "ja": {"other"}, "ko": {"other"}, "zh": {"other"},
       "in": {"other"}}


def load(path):
    root = ET.parse(path).getroot()
    s, p = {}, {}
    for e in root:
        if e.get("translatable") == "false":
            continue
        if e.tag == "string":
            s[e.get("name")] = e.text or ""
        elif e.tag == "plurals":
            p[e.get("name")] = {i.get("quantity"): (i.text or "") for i in e}
    return s, p


def phs(t):
    return sorted(PH.findall(t))


def edge(t):
    return (t.startswith('" '), t.endswith(' "'))


def main(path):
    lang = re.search(r"values-([a-z]+)", path).group(1)
    es, ep = load("app/src/main/res/values/strings.xml")
    try:
        ts, tp = load(path)
    except ET.ParseError as e:
        print(f"{path}: XML roto: {e}")
        return 1
    errs = [f"falta {n}" for n in es.keys() - ts.keys()] + [f"sobra {n}" for n in ts.keys() - es.keys()]
    for n, txt in ts.items():
        if n not in es:
            continue
        if phs(txt) != phs(es[n]):
            errs.append(f"placeholders {n}: {phs(es[n])} vs {phs(txt)}")
        if re.search(r"(?<!\\)'", txt) and not (txt.startswith('"') and txt.endswith('"')):
            errs.append(f"apostrofo sin escapar {n}")
        if edge(txt) != edge(es[n]):
            errs.append(f"espacios en los bordes {n}")
    errs += [f"falta plural {n}" for n in ep.keys() - tp.keys()]
    need = QTY.get(lang)
    for n, items in tp.items():
        if n not in ep:
            errs.append(f"sobra plural {n}")
            continue
        if "other" not in items:
            errs.append(f"plural sin other {n}")
        if need and set(items) != need:
            errs.append(f"cantidades {n}: {sorted(items)}")
        ref = phs(ep[n]["other"])
        for q, txt in items.items():
            if q == "other" and phs(txt) != ref:
                errs.append(f"placeholders plural {n}/{q}")
            if re.search(r"(?<!\\)'", txt):
                errs.append(f"apostrofo sin escapar {n}/{q}")
    print(f"{path}: {len(ts)} textos, {len(tp)} plurales, {len(errs)} errores")
    for e in errs[:60]:
        print("  " + e)
    return 1 if errs else 0


if __name__ == "__main__":
    sys.exit(max(main(p) for p in sys.argv[1:]))
