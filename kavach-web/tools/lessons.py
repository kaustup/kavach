"""Copies the single-choice questions of the app's lessons to the website. Run: python tools/lessons.py <folder with Units1to2.kt ...>"""
import json, sys
SENDER = {'?': ['Unknown number', 'Nachineko number', 'नचिनेको नम्बर'], 'bank': ['Your bank', 'Timro bank', 'तपाईंको बैंक'], 'app': ['Your wallet app', 'Timro wallet app', 'तपाईंको वालेट एप']}


def three(text):
    parts = [part.strip() for part in text.split(' | ')]
    return parts if len(parts) == 3 else text


units, now = [], None


def done():
    global now
    if now and now['k'] in 'VRALYN':
        units[-1]['questions'].append(now)
    now = None


for name in ('Units1to2', 'Units3to4', 'Units5to6', 'Units7to8'):
    for line in open(f'{sys.argv[1]}/{name}.kt', encoding='utf8').read().split('"""')[1].strip().split('\n'):
        kind, text = line[0], line[2:]
        if kind == 'U':
            done()
            units.append({'title': three(text), 'questions': []})
        elif kind in '#*':
            done()
        elif kind in '-@>=':
            if now is None:
                continue
            if kind == '-':
                now.setdefault('options', []).append(three(text))
            else:
                now[{'@': 'from', '>': 'note', '=': 'why'}[kind]] = SENDER.get(text, three(text))
        else:
            done()
            now = {'k': kind}
            if text:
                now['ask'] = three(text)
done()
out = json.dumps(units, ensure_ascii=False, separators=(',', ':'))
open('src/home/learn/questions.json', 'w', encoding='utf8').write(out)
print(len(units), 'units,', sum(len(unit['questions']) for unit in units), 'questions,', len(out.encode()), 'bytes')
