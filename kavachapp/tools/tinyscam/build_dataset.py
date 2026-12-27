"""Builds data/tinyscam/{train,val,test,field}.jsonl. The same seed always gives the same files."""
import json, random, re, sys, collections, pathlib
import numpy as np
from scipy import sparse
import phrases_scam as scam, phrases_safe as safe, phrases_odd as odd, field

SEED = 20261226
OUT = pathlib.Path(__file__).resolve().parents[2] / 'data' / 'tinyscam'
SPLITS = ('train', 'val', 'test')
WANT = {'train': dict(safe=2300, odd=1150, scam=1950), 'val': dict(safe=490, odd=250, scam=420), 'test': dict(safe=490, odd=250, scam=420)}
LANG = {'en': 'en', 'ro': 'roman_ne', 'de': 'devanagari'}

WALLETS = ['eSewa', 'Khalti', 'IME Pay', 'Fonepay', 'connectIPS']
BANKS = ['Nabil Bank', 'NIC Asia', 'Global IME Bank', 'Kumari Bank', 'Sanima Bank', 'Everest Bank', 'Prabhu Bank', 'Himalayan Bank']
PEOPLE = ['Ram', 'Sita', 'Hari', 'Gita', 'Bikash', 'Anita', 'Suresh', 'Puja', 'Dipak', 'Maya']
ITEMS = {'en': ['iPhone', 'laptop', 'scooter', 'jacket', 'sofa', 'smart watch', 'fridge', 'camera'], 'de': ['आइफोन', 'ल्यापटप', 'स्कुटर', 'ज्याकेट', 'सोफा', 'घडी', 'फ्रिज', 'क्यामेरा']}
FIRMS = ['Himal Hydro', 'Sagarmatha Foods', 'Everest Cement', 'Lumbini Power', 'Kantipur Traders', 'Annapurna Stores', 'Koshi Agro']
TIMES = {'en': ['tonight', 'today', 'tomorrow', 'in 24 hours', 'this week'], 'ro': ['aaja rati', 'aaja', 'bholi', '24 ghanta bhitra', 'yo hapta'], 'de': ['आज राति', 'आज', 'भोलि', '२४ घण्टाभित्र', 'यो हप्ता']}
DAYS = {'en': ['Sunday', 'Friday', '14 Poush', '3 January', 'Monday'], 'ro': ['Aaitabar', 'Sukrabar', '14 Poush', 'Sombar', 'Mangalbar'], 'de': ['आइतबार', 'शुक्रबार', '१४ पुस', 'सोमबार', 'मंगलबार']}
OFFICIAL = 'https://esewa.com.np https://khalti.com https://www.daraz.com.np/sale https://fonepay.com/public https://connectips.com https://www.nabilbank.com https://meroshare.cdsc.com.np https://youtu.be/abc https://facebook.com/events https://meet.google.com/abc https://ncell.com.np/packs https://cyberbureau.nepalpolice.gov.np'.split()
# Names, words and endings of made-up scam sites are divided as well, so the exam has sites that were never seen.
BAD = {
    'train': (['esewa', 'khalti', 'daraz', 'fonepay', 'nabilbank', 'ncell', 'ipo', 'job', 'parcel', 'gift'], ['reward', 'bonus', 'login', 'verify', 'claim', 'free', 'offer', 'secure'], ['xyz', 'top', 'online', 'site', 'com', 'live']),
    'val': (['esewaa', 'khaltii', 'connectips', 'nicasia', 'loan'], ['update', 'kyc', 'win', 'cash'], ['club', 'info', 'shop']),
    'test': (['sdaraxz', 'khatli', 'es3wa', 'globalime', 'meroshare', 'prize'], ['refund', 'support', 'lucky', 'account'], ['click', 'icu', 'net', 'vip']),
}
ODD_SITES = {'train': ['photo-share.info', 'mypage-view.com', 'bit.ly/3kXy', 'survey-time.net', 'cutt.ly/abc', 'vote-now.org', 'newsclip.co', 'tinyurl.com/yy2'], 'val': ['friend-pics.net', 't.ly/Ab3', 'spin-wheel.com'], 'test': ['see-this.link', 'is.gd/Xy1', 'album-open.biz']}

def cut(lines, split, rnd_key):
    """Which phrases belong to [split]. The same places in all three languages, so a translation gives nothing away."""
    n = len(lines); order = list(range(n)); random.Random(f'{SEED}{rnd_key}').shuffle(order)
    held = 2 if n >= 8 else 1
    part = {'test': order[:held], 'val': order[held:2 * held], 'train': order[2 * held:]}[split]
    return [lines[i] for i in sorted(part)]

def amount(r): return r.choice(['500', '1,000', '1500', '2,500', '5000', '10,000', '15000', '25,000', '50000', '1,00,000'])
def bad(r, split):
    names, words, ends = BAD[split]
    name, word, end = r.choice(names), r.choice(words), r.choice(ends)
    host = r.choice([f'{name}-{word}.{end}', f'{word}-{name}.{end}', f'{name}{word}.{end}', f'{name}.{word}.{end}', f'{name}.com.np.{word}-{r.choice(words)}.{end}'])
    return r.choice(['http://', 'https://', '', 'www.']) + host + r.choice(['', '/', '/login', '/claim?id=8'])
def nepali(text): return text.translate(str.maketrans('0123456789', '०१२३४५६७८९'))

def fill(text, lang, split, r):
    amt = amount(r)
    if lang == 'de' and r.random() < .6: amt = nepali(amt)
    item = r.choice(ITEMS['de' if lang == 'de' else 'en'])
    slots = dict(b=r.choice(WALLETS), k=r.choice(BANKS), a=amt, n=r.choice(PEOPLE), i=item, co=r.choice(FIRMS), t=r.choice(TIMES[lang]), d=r.choice(DAYS[lang]),
                 p=r.choice(['98XXXXXXXX', '97XXXXXXXX', '+97798XXXXXXXX']), u=bad(r, split), o=r.choice(OFFICIAL), q=r.choice(['http://', '']) + r.choice(ODD_SITES[split]))
    return re.sub(r'\{(\w+)\}', lambda m: slots[m[1]], text)

def join(parts, lang, r):
    end = '। ' if lang == 'de' else '. '
    parts = [p for p in parts if p]
    text = r.choice([end, '\n', ' ', end])
    out = text.join(parts)
    if r.random() < .15: out += r.choice(['!', '!!', ' 🙏', ' 🎁' ])
    if r.random() < .06 and lang != 'de': out = out.upper() if 'http' not in out and '.' not in out else out
    return out

def row(kind, split, r):
    lang = r.choice(['en', 'ro', 'ro', 'de'])
    second = lang if r.random() > .15 else r.choice(['en', 'ro', 'de'])
    if kind == 'scam':
        name = r.choice(list(scam.HOOKS)); modes, hooks = scam.HOOKS[name]
        mode = r.choice(modes.split())
        parts = [r.choice(cut(hooks[lang].splitlines(), split, name))]
        parts.append(r.choice(cut(scam.ASKS[mode][second].splitlines(), split, mode)))
        reasons = [name, 'asks_' + mode]
        if r.random() < .15: parts.reverse()
    else:
        source = safe if kind == 'safe' else odd
        name = r.choice(list(source.HOOKS)); mode = ''
        parts = [r.choice(cut(source.HOOKS[name][lang].splitlines(), split, name)), r.choice(source.TAILS[second]) if r.random() < .6 else '']
        reasons = [] if kind == 'safe' else [name]
        # People also write two or three things in one message.
        if kind == 'safe' and r.random() < .35: other = r.choice(list(safe.HOOKS)); parts.insert(1, r.choice(cut(safe.HOOKS[other][lang].splitlines(), split, other)))
    text = join([fill(p, lang if i == 0 else second, split, r) for i, p in enumerate(parts)], lang, r)
    link = re.search(r'(?:https?://)?(?:www\.)?((?:[a-z0-9-]+\.)+[a-z]{2,})(?:/\S*)?', text)
    sender = {'safe': ['known', 'known', 'business', 'unknown'], 'odd': ['unknown'], 'scam': ['unknown', 'unknown', 'unknown', 'known']}[kind]
    money = re.search(r'(?:Rs|रु) ([\d,०-९]+)', text)
    qr = mode == 'qr' or name == 'shop_qr'
    return dict(source_type='call_words' if name == 'otp_call' else 'qr' if qr else r.choice(['sms', 'chat', 'chat', 'poster']), language=LANG[lang] if lang == second else 'mixed', sender_type=r.choice(sender),
                text_redacted=text, url=link[0] if link else None, domain=link[1] if link else None, qr_receiver=r.choice(PEOPLE) if qr else None, qr_amount=money[1] if qr and money else None,
                label={'safe': 0, 'odd': 1, 'scam': 2}[kind], scam_type=name, reasons=reasons, origin='synthetic', split_key=f'{name}')

def plain(text): return re.sub(r'\s+', ' ', re.sub(r'[\d०-९]', '0', text.lower()))
def grams(texts, size=2**18):
    rows, cols = [], []
    for i, text in enumerate(texts):
        text = plain(text)
        for g in {hash_(text[j:j + 5]) % size for j in range(max(1, len(text) - 4))}: rows.append(i); cols.append(g)
    return sparse.csr_matrix((np.ones(len(rows), np.float32), (rows, cols)), (len(texts), size))
def hash_(s):
    h = 2166136261
    for c in s: h = ((h ^ ord(c)) * 16777619) & 0xffffffff
    return h
def closest(a, b):
    """The highest Jaccard likeness of each text in a to any text in b."""
    A, B = grams(a), grams(b); both = (A @ B.T).toarray(); na, nb = A.sum(1).A1 if hasattr(A.sum(1), 'A1') else np.asarray(A.sum(1)).ravel(), np.asarray(B.sum(1)).ravel()
    return (both / (na[:, None] + nb[None] - both)).max(1)

def main():
    OUT.mkdir(parents=True, exist_ok=True); done = {}
    for split in SPLITS:
        r = random.Random(f'{SEED}{split}'); rows, seen = [], set()
        for kind, want in WANT[split].items():
            got = tries = 0
            while got < want and tries < want * 60:
                tries += 1; one = row(kind, split, r); key = plain(one['text_redacted'])
                if key in seen: continue
                seen.add(key); rows.append(one); got += 1
            print(split, kind, got, 'after', tries)
        r.shuffle(rows); done[split] = rows
    train = [x['text_redacted'] for x in done['train']]
    for split in ('val', 'test'):
        like = closest([x['text_redacted'] for x in done[split]], train)
        print(split, 'likeness to train: median %.2f, 95%% %.2f, max %.2f' % (np.median(like), np.quantile(like, .95), like.max()), 'dropped', int((like >= .8).sum()))
        done[split] = [x for x, near in zip(done[split], like) if near < .8]
    done['field'] = [dict(source_type='chat', language={'ro': 'roman_ne', 'de': 'devanagari'}.get(l, l), sender_type='unknown', text_redacted=t, url=None, domain=None, qr_receiver=None, qr_amount=None, label=label, scam_type='', reasons=[], origin='written by hand')
                     for label, block in ((0, field.SAFE), (1, field.ODD), (2, field.SCAM)) for l, t in (line.split('|', 1) for line in block.splitlines())]
    done['final'] = [{**done['field'][0], 'language': {'ro': 'roman_ne', 'de': 'devanagari'}.get(l, l), 'text_redacted': t, 'label': label} for label, block in ((0, field.FINAL_SAFE), (2, field.FINAL_SCAM)) for l, t in (line.split('|', 1) for line in block.splitlines())]
    for split, rows in done.items():
        for i, one in enumerate(rows): one.pop('split_key', None); rows[i] = {'id': f'{split}-{i}', **one}
        (OUT / f'{split}.jsonl').write_text(''.join(json.dumps(x, ensure_ascii=False) + '\n' for x in rows), encoding='utf8', newline='\n')
        print(split, len(rows), dict(sorted(collections.Counter(x['label'] for x in rows).items())), dict(collections.Counter(x['language'] for x in rows)))
if __name__ == '__main__': main()
