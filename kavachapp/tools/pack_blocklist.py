"""Packs the starter blocklist that comes with the app.
Usage: python tools/pack_blocklist.py phishing-domains-ACTIVE.txt TIME1 cert-domains.txt TIME2 out.kvl   (times in ms)
The rules are the same as in Blocklist.kt, and SafeModeTest reads the result with the app's own code."""
import hashlib, re, struct, sys
M = (1 << 64) - 1
kt = open('app/src/main/java/com/example/data/Blocklist.kt', encoding='utf8').read()
shared = set(' '.join(re.findall(r'"([^"]*)"', kt[kt.index('SHARED = '):kt.index('.split', kt.index('SHARED = '))])).split())
endings = set(re.search(r'ENDINGS = "([^"]*)"', kt).group(1).split())
nepal = open('app/src/main/java/com/example/data/Nepal.kt', encoding='utf8').read()
official = [d for m in re.finditer(r'org\("[^"]*", "[^"]*", "([^"]*)"\)', nepal) for d in m.group(1).split()]
NAME = re.compile(r'[a-z0-9_](?:[a-z0-9_-]*[a-z0-9_])?(?:\.[a-z0-9_](?:[a-z0-9_-]*[a-z0-9_])?)+')
def code(name):
    h = 0xcbf29ce484222325
    for c in name.encode(): h = ((h ^ c) * 0x100000001b3) & M
    h = ((h ^ (h >> 30)) * 0xbf58476d1ce4e5b9) & M
    h = ((h ^ (h >> 27)) * 0x94d049bb133111eb) & M
    return (h ^ (h >> 31)) >> 16
def name(line):
    n = line.split('#')[0].strip().rstrip('.').lower()
    if not 4 <= len(n) <= 253 or not NAME.fullmatch(n) or n in shared or n in endings or n[-1].isdigit(): return None
    if n.endswith('.gov.np') or any(n == o or n.endswith('.' + o) for o in official): return None
    return n
def listed(source, path, time):
    codes = sorted({code(n) for n in map(name, open(path, encoding='utf8', errors='replace')) if n})
    out = bytearray(struct.pack('>Bqi', source, time, len(codes))); last = 0
    for c in codes:
        step = c - last; last = c
        while step >= 128: out.append(step & 127 | 128); step >>= 7
        out.append(step)
    print(path, len(codes)); return bytes(out)
a = sys.argv
body = b'KVL1' + bytes([2]) + listed(1, a[1], int(a[2])) + listed(2, a[3], int(a[4]))
open(a[5], 'wb').write(body + hashlib.sha256(body).digest()); print(a[5], len(body) + 32)
