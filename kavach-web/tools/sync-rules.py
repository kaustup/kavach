"""Copies the scam rules and the official addresses from the Android app, so the website answers the same.
Usage: python tools/sync-rules.py C:/path/to/kavachapp"""
import json, re, sys
base = sys.argv[1] + '/app/src/main/java/com/example/data/'
scan = open(base + 'Scanner.kt', encoding='utf8').read().replace('\u200d', '')
nepal = open(base + 'Nepal.kt', encoding='utf8').read()

def raw(name):
    return re.search(r'val ' + name + r' = rx\("""(.*?)"""\)', scan, re.S).group(1)
news = re.search(r'const val NO_NEWS = """(.*?)"""', scan).group(1)
text = r'T\("((?:[^"\\]|\\.)*)", "(?:[^"\\]|\\.)*"\)'
say = lambda s: s.replace('\\"', '"')
rules, titles = [], {}
block = scan[scan.index('private val RULES = listOf('):scan.index('private val MORE = listOf(')]
for m in re.finditer(r'^        Rule\((\d+), ' + text + ', ' + text + r', (true|false), (.*)\),$', block, re.M):
    parts = re.findall(r'rx\("""(.*?)"""\)', m[5]) + ([news] if 'NO_NEWS' in m[5] else [])
    rules.append(dict(points=int(m[1]), title=say(m[2]), detail=say(m[3]), excusable=m[4] == 'true', patterns=parts))
    titles[say(m[2])] = say(m[3])
for m in re.finditer(r'"([^"]+)" to \(' + text + ' to ' + text, scan): titles[m[1]] = say(m[3])
more = scan[scan.index('private val MORE = listOf('):scan.index('private val ADVICE')]
for m in re.finditer(r'^        "([^"]+)" to (\d+) to """(.*?)""",$', more, re.M):
    rules.append(dict(points=int(m[2]), title=m[1], detail=titles[m[1]], excusable=m[1] not in ('Threatens you', 'Account threat'), patterns=[m[3], news]))
ask = re.search(r'ASKS_FOR_CODE = Rule\((\d+), ' + text + ', ' + text, scan)
out = dict(
    warningOff=raw('WARNING_OFF'), secret=raw('SECRET'), passOn=raw('PASS_ON'), typeIn=raw('TYPE_IN'),
    asksForCode=dict(points=int(ask[1]), title=say(ask[2]), detail=say(ask[3])), rules=rules)
assert len(rules) == block.count('\n        Rule(') + more.count(' to """'), len(rules)
head = '/* Made by tools/sync-rules.py from the Android app. Do not edit by hand. */\n'
open('shared/rules.js', 'w', encoding='utf8', newline='\n').write(head + 'export default ' + json.dumps(out, ensure_ascii=False, indent=1) + ';\n')
orgs = [dict(name=m[1], words=m[2].split(), domains=m[3].split(), **({'global': True} if m[4] else {}))
        for m in re.finditer(r'^    org\("([^"]+)", "([^"]+)", "([^"]+)"(, true)?\)', nepal, re.M)]
shared = re.search(r'SHARED_OFFICIAL = "([^"]+)"', nepal).group(1).split()
open('shared/organisations.js', 'w', encoding='utf8', newline='\n').write(head + 'export const ORGANISATIONS = ' + json.dumps(orgs, ensure_ascii=False, indent=1) + ';\n\n/** Belongs to one of these companies, but strangers can put things there. Never a copy, never called official. */\nexport const SHARED_OFFICIAL = ' + json.dumps(shared) + ';\n')
print(len(rules), 'rules,', len(orgs), 'organisations')
