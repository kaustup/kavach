"""Text to numbers. TinyScam.kt does exactly the same on the phone; TinyScamTest compares the two."""
import re, unicodedata
import numpy as np
from scipy import sparse

BUCKETS = 1 << 16
OFFICIAL = ("esewa.com.np khalti.com connectips.com fonepay.com nepalpay.com.np cdsc.com.np nepalstock.com.np sebon.gov.np nabilbank.com nicasiabank.com globalimebank.com himalayanbank.com siddharthabank.com everestbankltd.com "
            "sanimabank.com laxmisunrise.com prabhubank.com kumaribank.com machbank.com ctznbank.com rbb.com.np nepalbank.com.np ncell.com.np ntc.net.np daraz.com.np daraz.com nagarikapp.gov.np nepalpolice.gov.np nrb.org.np worldlink.com.np "
            "imepay.com.np gov.np edu.np facebook.com facebook.net fbcdn.net messenger.com instagram.com cdninstagram.com whatsapp.com whatsapp.net wa.me google.com gstatic.com googleapis.com googleusercontent.com youtube.com youtu.be ytimg.com "
            "wikipedia.org github.com microsoft.com zoom.us pathao.com foodmandu.com onlinekhabar.com ekantipur.com setopati.com hamropatro.com").split()
NAMES = "esewa khalti connectips fonepay daraz imepay meroshare nabil nicasia globalime sanima ncell facebook instagram whatsapp google".split()
SHORT = "bit.ly tinyurl.com t.co goo.gl is.gd cutt.ly rb.gy ow.ly shorturl.at tiny.cc rebrand.ly t.ly s.id".split()
RISKY = "top xyz win click icu buzz cyou sbs vip loan gq cf tk ml ga work live online site shop club rest monster zip mov cfd lol support".split()
BAIT = "login signin verif kyc update secure account unlock reward gift bonus claim prize lucky refund free offer".split()
GROUPS = {
    'warn': "never share|do not share|not share it|never tell|never give|do not give|never ask|will never|nadinu|nabhannu|magdain|gopya rakh|beware|नदिनु|नभन्नु|माग्दै|गोप्य राख|सावधान|बच्नु",
    'secret': "otp|pin |mpin|password|verification code|digit code|cvv|ओटीपी|पासवर्ड|पिन |कोड|digit",
    'give': "send us|share the|tell me|reply with|read out|read me|give the|give me|forward the|provide your|pathaunu|pathai|bhannus|bhanidin|dinus|पठाउनु|पठाइदि|भन्नुहोस|दिनुहोस",
    'pay': "fee|charge|deposit|advance|tax|security|transfer|tirnu|halnus|jamma|shulka|sulka|शुल्क|धरौटी|पेश्की|तिर्नु|हाल्नु|जम्मा|कर ",
    'prize': "won|winner|reward|cashback|bonus|lucky|lottery|gift|prize|congrat|badhai|jitnu|paryo|chittha|upahar|बधाई|जित्नु|पुरस्कार|उपहार|चिट्ठा|लटरी|बोनस|पर्‍यो",
    'threat': "block|suspend|closed|locked|expire|police|arrest|warrant|court|legal|jail|banda huncha|case|karbahi|prahari|ब्लक|बन्द|रोक्का|प्रहरी|पक्राउ|मुद्दा|जेल|कारबाही",
    'hurry': "urgent|immediately|right now|today only|last date|within|24 h|hurry|turunta|ahile nai|aajai|aaja nai|chito|तुरुन्त|अहिले नै|आजै|छिटो|अन्तिम",
    'remote': "anydesk|any desk|teamviewer|quicksupport|remote access|screen shar|screen share|share your screen|स्क्रिन सेयर|रिमोट",
    'work': "daily|per day|part time|from home|no experience|visa|double|profit|invest|crypto|guarantee|dinko|dobbar|nafa|kamau|lagani|दिनको|दोब्बर|नाफा|लगानी|कमाउ|ग्यारेन्टी|भिसा",
    'chat': "telegram|whatsapp|viber|टेलिग्राम|वाट्सएप|भाइबर",
    'scan': "qr|scan|स्क्यान",
}
GROUPS = {k: v.replace('\u200d', '').split('|') for k, v in GROUPS.items()}
DENSE = ['link', 'all_official', 'strange', 'risky', 'short', 'ip', 'dashes', 'digits', 'length', 'brand', 'puny', 'deep', 'bait', 'app', 'http', 'code', 'money', 'phone', 'letters', 'marks', 'caps'] + list(GROUPS) + ['code_give', 'pay_prize', 'link_threat', 'link_prize']

LINK = re.compile(r"(?:https?://|www\.)[^\s<>\"']+|(?<![@a-z0-9_.\-])(?:[a-z0-9][a-z0-9\-]{0,62}\.){1,40}[a-z]{2,12}(?![a-z0-9_\-])(?:[/?#:][^\s<>\"']*)?", re.I)
PHONE = re.compile(r"(?:\+?977[- ]?)?9[678][0-9x]{8}(?![0-9x])|\+[0-9][0-9x]{8,14}")

def digit(c):
    return '0' if '0' <= c <= '9' or '०' <= c <= '९' else c

def fnv(text, seed):
    h = 2166136261 ^ seed
    for c in text: h = ((h ^ ord(c)) * 16777619) & 0xffffffff
    return h % BUCKETS

def split(raw):
    text = unicodedata.normalize('NFKC', raw)
    text = ''.join(c for c in text if not ('\u200b' <= c <= '\u200f' or c in '\u2060\ufeff'))
    links = LINK.findall(text)
    caps = sum('A' <= c <= 'Z' for c in LINK.sub(' ', text)); small = sum('a' <= c <= 'z' for c in LINK.sub(' ', text))
    body = LINK.sub(' ~ ', text).lower()
    body = PHONE.sub(' # ', body)
    body = ''.join(digit(c) for c in body)
    marks = body.count('!')
    clean = ''.join(c if 'a' <= c <= 'z' or c in '0*~#' or '\u0900' <= c <= '\u097f' and c not in '।॥' else ' ' for c in body)
    return links, ' '.join(clean.split()), marks, caps > 10 and caps > small

def dense(links, clean, marks, caps):
    f = dict.fromkeys(DENSE, 0.0)
    strange = 0
    for raw in links:
        low = raw.lower(); http = low.startswith('http://')
        rest = low.split('://', 1)[-1]; at = min([rest.find(c) for c in '/?#' if c in rest] or [len(rest)])
        host = rest[:at].split('@')[-1].split(':')[0]
        if host.startswith('www.'): host = host[4:]
        host = host.rstrip('.,!)')
        f['link'] = 1.0
        if any(host == o or host.endswith('.' + o) for o in OFFICIAL): continue
        strange += 1
        parts = host.split('.'); joined = host.replace('.', '').replace('-', '')
        swapped = joined.replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's').replace('4', 'a').replace('rn', 'm').replace('vv', 'w')
        f['strange'] = 1.0
        f['risky'] = max(f['risky'], float(parts[-1] in RISKY)); f['short'] = max(f['short'], float(host in SHORT))
        f['ip'] = max(f['ip'], float(len(parts) == 4 and all(p.isdigit() for p in parts)))
        f['dashes'] = max(f['dashes'], min(3, host.count('-')) / 3); f['digits'] = max(f['digits'], min(4, sum('0' <= c <= '9' for c in host)) / 4)
        f['length'] = max(f['length'], min(40, len(host)) / 40)
        f['brand'] = max(f['brand'], float(any(n in joined or n in swapped for n in NAMES)))
        f['puny'] = max(f['puny'], float('xn--' in host)); f['deep'] = max(f['deep'], float(len(parts) > 3))
        f['bait'] = max(f['bait'], float(any(b in low for b in BAIT))); f['app'] = max(f['app'], float('.apk' in low)); f['http'] = max(f['http'], float(http))
    f['all_official'] = float(bool(links) and strange == 0)
    f['code'] = float('****' in clean); f['phone'] = float('#' in clean)
    f['money'] = float(re.search(r'(?:rs|npr|रु) ?0', clean) is not None)
    f['letters'] = min(300, len(clean)) / 300; f['marks'] = min(3, marks) / 3; f['caps'] = float(caps)
    padded = clean + ' '
    for name, words in GROUPS.items(): f[name] = min(3, sum(w in padded for w in words)) / 3
    f['code_give'] = float(f['secret'] > 0 and f['give'] > 0 and f['warn'] == 0); f['pay_prize'] = float(f['pay'] > 0 and f['prize'] > 0)
    f['link_threat'] = float(strange > 0 and f['threat'] > 0); f['link_prize'] = float(strange > 0 and f['prize'] > 0)
    return [f[k] for k in DENSE]

def counts(clean):
    found = {}
    def add(b): found[b] = found.get(b, 0) + 1
    words = clean.split(' ') if clean else []
    for w in words: add(fnv(w, 1))
    for a, b in zip(words, words[1:]): add(fnv(a + ' ' + b, 2))
    padded = f' {clean} '
    for n in (3, 4, 5):
        for i in range(len(padded) - n + 1): add(fnv(padded[i:i + n], n))
    return found

def matrix(texts, idf=None):
    """Rows of [log-weighted, length-normalised n-grams | hand-made signs]."""
    rows, cols, vals, signs = [], [], [], []
    for i, raw in enumerate(texts):
        links, clean, marks, caps = split(raw); signs.append(dense(links, clean, marks, caps))
        for b, n in counts(clean).items(): rows.append(i); cols.append(b); vals.append(1 + np.log(n))
    X = sparse.csr_matrix((np.array(vals, np.float64), (rows, cols)), (len(texts), BUCKETS))
    if idf is None:
        seen = np.bincount(X.indices, minlength=BUCKETS); idf = np.where(seen >= 2, np.log((1 + len(texts)) / (1 + seen)) + 1, 0.0)
        idf = np.round(idf * 25) / 25  # As it is stored: one byte each.
    X = X @ sparse.diags(idf); size = np.sqrt(X.multiply(X).sum(1)); size = np.asarray(size).ravel(); size[size == 0] = 1
    return sparse.hstack([sparse.diags(1 / size) @ X, sparse.csr_matrix(np.array(signs))]).tocsr(), idf
