#!/usr/bin/env python3
"""Builds ui/PageKeys.kt (request 299): for each settings page, the main settings (Settings → their names in the setup
file) that the page itself changes — found in its code and the composables it calls (every `s.copy(name = …)` /
`set(…copy(name = …))` on the Settings). Used by the per-page Export / Import buttons, so a page's file holds just that
page's settings and lands on that page. Run again after changing settings pages (as tools/gen_settings_index.py)."""
import re, os, sys
ROOT = os.path.join(os.path.dirname(__file__), '..', 'app/src/main/java/app/prj007')
UI = os.path.join(ROOT, 'ui')
src = {f: open(os.path.join(UI, f)).read() for f in os.listdir(UI) if f.endswith('.kt') and f not in ('SettingsIndex.kt', 'PageKeys.kt')}
models = open(os.path.join(ROOT, 'data/Models.kt')).read()

# Settings fields and their names in the file (toJson): .put("key", field …)
i = models.index('data class Settings('); j = models.index('fun toJson(passwordTransform', i)
fields = set(re.findall(r'\n\s*(?:@\w+\s+)?va[lr] (\w+)\s*:', models[i:j]))
k = models.index('companion object', j)
tojson = models[j:k]
key_of, secret = {}, set()
for m in re.finditer(r'\.put\("(\w+)",\s*(passwordTransform\()?(?:(?:org\.json\.)?JSONArray\()?(?:(?:org\.json\.)?JSONObject\()?(\w+)', tojson):
    key, pw, f = m.group(1), m.group(2), m.group(3)
    if f in fields:
        key_of.setdefault(f, key)
        if pw: secret.add(f)

alarm = open(os.path.join(ROOT, 'alarm/AlarmModel.kt')).read()
i = alarm.index('data class AlarmGlobal('); j = alarm.index('fun toJson()', i)
gfields = set(re.findall(r'\n\s*va[lr] (\w+)\s*:', alarm[i:j]))
gk = alarm.index('companion object', j)
gkey_of = {}
for m in re.finditer(r'\.put\("(\w+)",\s*(?:(?:org\.json\.)?JSONArray\()?(\w+)', alarm[j:gk]):
    if m.group(2) in gfields: gkey_of.setdefault(m.group(2), m.group(1))

def block(s, j):
    depth = 0
    for k in range(j, len(s)):
        if s[k] == '{': depth += 1
        elif s[k] == '}':
            depth -= 1
            if depth == 0: return s[j:k]
    return s[j:]
def body_of(fname, start_pat):
    s = src[fname]; i = s.find(start_pat)
    if i < 0: sys.exit('missing ' + start_pat)
    return block(s, s.find('{', s.find(')', i)))
def branch(name):
    s = src['SettingsScreens.kt']; i = s.find('fun ColumnScope.SettingsGroupBody')
    j = s.find('"%s" -> {' % name, i)
    return block(s, s.find('{', j))

funcs = {}
for f, s in src.items():
    for m in re.finditer(r'\n(?:private |internal )?fun (?:ColumnScope\.|RowScope\.)?([A-Z]\w*)\(', s):
        funcs.setdefault(m.group(1), (f, m.group(0).strip()))
SKIP = {'Text', 'Divider', 'HelperDialog', 'BackHeader', 'Pill', 'ThinSlider', 'Field', 'STextButton', 'AppSwitch',
        'CardBox', 'SectionTitle', 'ToggleRow', 'ValueRow', 'SettingsLink', 'SoundSettings'}

def copied(code, recv=r'(?:s|st|settings|cur|set0|ss)'):
    """Names set in a .copy( … ) whose receiver is [recv] (the settings by default)."""
    out = set()
    for m in re.finditer(r'\b' + recv + r'\.copy\(', code):
        p = m.end(); depth = 1; q = p
        while q < len(code) and depth:
            if code[q] == '(': depth += 1
            elif code[q] == ')': depth -= 1
            q += 1
        inner = code[p:q - 1]
        # top-level "name =" only
        d = 0; tok = ''
        for ch in inner:
            if ch in '([{': d += 1
            elif ch in ')]}': d -= 1
            tok += ch
            if ch == ',' and d == 0:
                mm = re.match(r'\s*(\w+)\s*=', tok); tok = ''
                if mm: out.add(mm.group(1))
        mm = re.match(r'\s*(\w+)\s*=', tok)
        if mm: out.add(mm.group(1))
    return out

def walk(code, seen, follow_sound, recv=r'(?:s|st|settings|cur|set0|ss)'):
    names = copied(code, recv)
    for m in re.finditer(r'\b([A-Z]\w*)\(', code):
        n = m.group(1)
        if n in funcs and n not in seen and (n not in SKIP or (n == 'SoundSettings' and follow_sound)):
            seen.add(n); f, start = funcs[n]
            names |= walk(body_of(f, start), seen, follow_sound, recv)
    return names

pages = [('main', 'Settings', body_of('SettingsScreens.kt', 'fun SettingsScreen('), False)] + \
    [(g, n, branch(g), g == 'audio') for g, n in [('audio', 'Audio'), ('playback', 'Playback & gestures'), ('video', 'Video'), ('subs', 'Subtitles'),
     ('radio', 'Radio'), ('look', 'Look'), ('library', 'Library & files'), ('network', 'Network, NAS and VPN'), ('logs', 'Logs'),
     ('helpers', 'Helpers')]] + [('alarm', 'Alarm clock', body_of('AlarmScreens.kt', 'fun ColumnScope.AlarmSettingsBody('), False)]
lines = []; glines = []
for pid, pname, code, snd in pages:
    names = sorted(n for n in walk(code, set(), snd) if n in fields and n in key_of and n not in secret)
    keys = [key_of[n] for n in names]
    lines.append('    "%s" to listOf(%s),' % (pid, ', '.join('"%s"' % k for k in keys)))
    # The alarm clock's settings (AlarmGlobal) a page changes: g.copy( / global.copy(
    gn = sorted(n for n in walk(code, set(), snd, r'(?:g|global|gl)') if n in gfields and n in gkey_of)
    gn = [n for n in gn if n not in ('calSync', 'calId', 'calName', 'systemOn')]   # this phone's calendar and the system switch stay
    glines.append('    "%s" to listOf(%s),' % (pid, ', '.join('"%s"' % gkey_of[n] for n in gn)))
    print(pid, len(keys), len(gn))
kt = '''package app.prj007.ui

// Generated by tools/gen_page_keys.py — do not edit by hand; run it again after changing settings pages.

/** Each settings page's own main settings, by their names in the setup file (request 299: per-page Export / Import). */
val PAGE_KEYS: Map<String, List<String>> = mapOf(
%s
)

/** Each settings page's own alarm-clock settings (AlarmGlobal), by their names in the file. */
val PAGE_GLOBAL_KEYS: Map<String, List<String>> = mapOf(
%s
)
''' % ('\n'.join(lines), '\n'.join(glines))
open(os.path.join(UI, 'PageKeys.kt'), 'w').write(kt)
