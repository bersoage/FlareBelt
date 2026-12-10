#!/usr/bin/env python3
"""Genera src/main/kotlin/app/flarebelt/I18nStub.kt desde app/src/main/res/values-es/strings.xml.
Los tests JVM no tienen Android: R, t(), tp() y Lang salen de acá y contestan en español neutro.
Correrlo de nuevo cada vez que cambian los textos: python3 i18n_stub.py"""
import re, os, html
here = os.path.dirname(os.path.abspath(__file__))
xml = open(os.path.join(here, '../../app/src/main/res/values-es/strings.xml'), encoding='utf-8').read()
def unesc(v):
    v = v.strip()
    if len(v) >= 2 and v[0] == '"' and v[-1] == '"': v = v[1:-1]
    v = html.unescape(v)
    return v.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n').replace('\\@', '@').replace('\\?', '?').replace('\\\\', '\\')
S = [(m.group(1), unesc(m.group(2))) for m in re.finditer(r'<string name="(\w+)"[^>]*>(.*?)</string>', xml, re.S)]
P = []
for m in re.finditer(r'<plurals name="(\w+)">(.*?)</plurals>', xml, re.S):
    items = dict((q, unesc(v)) for q, v in re.findall(r'<item quantity="(\w+)">(.*?)</item>', m.group(2), re.S))
    P.append((m.group(1), items.get('one', items['other']), items['other']))
k = lambda s: '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n').replace('$', '\\$') + '"'
out = ['// GENERADO por i18n_stub.py: no editar a mano.', 'package app.flarebelt', '',
       '@Suppress("ClassName", "ObjectPropertyName")', 'object R {', '    object string {']
out += [f'        const val {n} = {i}' for i, (n, _) in enumerate(S)]
out += ['    }', '    object plurals {']
out += [f'        const val {n} = {i}' for i, (n, _, _) in enumerate(P)]
out += ['    }', '    object drawable { const val ic_language = 0 }', '}', '',
        'private val STR = arrayOf(' + ', '.join(k(v) for _, v in S) + ')',
        'private val ONE = arrayOf(' + ', '.join(k(o) for _, o, _ in P) + ')',
        'private val OTHER = arrayOf(' + ', '.join(k(o) for _, _, o in P) + ')', '',
        'fun t(id: Int, vararg args: Any?): String = if (args.isEmpty()) STR[id] else String.format(Lang.locale(), STR[id], *args)',
        'fun tp(id: Int, n: Int, vararg args: Any?): String = String.format(Lang.locale(), if (n == 1) ONE[id] else OTHER[id], *args)', '',
        'object Lang {',
        '    private val ES = java.util.Locale.forLanguageTag("es")',
        '    fun locale(): java.util.Locale = ES',
        '    fun collator(): java.text.Collator = java.text.Collator.getInstance(ES).apply { strength = java.text.Collator.PRIMARY }',
        '}', '']
open(os.path.join(here, 'src/main/kotlin/app/flarebelt/I18nStub.kt'), 'w', encoding='utf-8').write('\n'.join(out))
print(len(S), 'strings', len(P), 'plurals')
