"""Trains TinyScam and writes the model, its card and the error list. Run: python tools/train_tinyscam.py
Everything is seeded. The test set is looked at once, after model and thresholds were chosen on the validation set."""
import base64, collections, hashlib, json, pathlib, re, sys, time
import numpy as np, torch
from scipy import optimize, sparse
ROOT = pathlib.Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / 'tools' / 'tinyscam'))
import features as F
SEED, VERSION = 20261226, '1.0'
np.random.seed(SEED); torch.manual_seed(SEED)
DATA = ROOT / 'data' / 'tinyscam'; NAMES = ['safe', 'suspicious', 'scam']
load = lambda name: [json.loads(line) for line in open(DATA / f'{name}.jsonl', encoding='utf8')]

def soft(z): e = np.exp(z - z.max(1, keepdims=True)); return e / e.sum(1, keepdims=True)
def lbfgs(fun, n, turns=250): return optimize.minimize(fun, np.zeros(n), jac=True, method='L-BFGS-B', options=dict(maxiter=turns)).x
def logistic(X, y, C, K=3):
    n, d = X.shape; Y = np.eye(K)[y]; w = len(y) / (K * np.bincount(y, minlength=K))[y]
    def fun(v):
        W, b = v[:d * K].reshape(d, K), v[d * K:]; P = soft(X @ W + b)
        loss = -(w * np.log(P[np.arange(n), y] + 1e-12)).sum() * C / n + .5 * (W ** 2).sum() / n
        G = (P - Y) * w[:, None] * C / n
        return loss, np.concatenate([(X.T @ G + W / n).ravel(), G.sum(0)])
    v = lbfgs(fun, d * K + K); W, b = v[:d * K].reshape(d, K), v[d * K:]
    return lambda Z: Z @ W + b, (W, b)
def svm(X, y, C, K=3):
    n, d = X.shape; Ws, bs = [], []
    for k in range(K):
        t = np.where(y == k, 1., -1.)
        def fun(v):
            m = np.maximum(0, 1 - t * (X @ v[:-1] + v[-1])); g = -2 * C * t * m / n
            return C * (m ** 2).sum() / n + .5 * v[:-1] @ v[:-1] / n, np.append(X.T @ g + v[:-1] / n, g.sum())
        v = lbfgs(fun, d + 1); Ws.append(v[:-1]); bs.append(v[-1])
    W, b = np.stack(Ws, 1), np.array(bs); return lambda Z: Z @ W + b, (W, b)
def mlp(X, y, hidden=32, keep=8192):
    seen = np.asarray((X > 0).sum(0)).ravel(); pick = np.sort(np.argsort(-seen)[:keep]); dense = np.r_[pick[pick < F.BUCKETS], np.arange(F.BUCKETS, X.shape[1])]
    ten = lambda Z: torch.tensor(Z[:, dense].toarray(), dtype=torch.float32)
    net = torch.nn.Sequential(torch.nn.Linear(len(dense), hidden), torch.nn.ReLU(), torch.nn.Dropout(.4), torch.nn.Linear(hidden, 3))
    opt = torch.optim.AdamW(net.parameters(), 3e-3, weight_decay=.05); A, B = ten(X), torch.tensor(y)
    for _ in range(12):
        net.train()
        for part in torch.randperm(len(B)).split(64): opt.zero_grad(); torch.nn.functional.cross_entropy(net(A[part]), B[part]).backward(); opt.step()
    net.eval()
    def run(Z):
        with torch.no_grad(): return net(ten(Z)).numpy().astype(float)
    return run, sum(p.numel() for p in net.parameters()) * 4
def trees(X, y, count=80, depth=16):
    """Extremely randomised trees on the hand-made signs and the 300 commonest n-grams."""
    seen = np.asarray((X[:, :F.BUCKETS] > 0).sum(0)).ravel(); cols = np.r_[np.sort(np.argsort(-seen)[:300]), np.arange(F.BUCKETS, X.shape[1])]
    A = X[:, cols].toarray(); r = np.random.RandomState(SEED); nodes = 0
    def grow(rows, d):
        nonlocal nodes; nodes += 1; n = np.bincount(y[rows], minlength=3)
        if d == 0 or n.max() == len(rows) or len(rows) < 4: return n / len(rows)
        best = None
        for c in r.choice(A.shape[1], 18, replace=False):
            v = A[rows, c]; lo, hi = v.min(), v.max()
            if hi <= lo: continue
            t = r.uniform(lo, hi); left = v <= t; nl = np.bincount(y[rows[left]], minlength=3); nr = n - nl
            s = (nl ** 2).sum() / max(1, nl.sum()) + (nr ** 2).sum() / max(1, nr.sum())
            if best is None or s > best[0]: best = s, c, t, left
        if best is None: return n / len(rows)
        _, c, t, left = best; return c, t, grow(rows[left], d - 1), grow(rows[~left], d - 1)
    forest = [grow(np.arange(len(y)), depth) for _ in range(count)]
    def one(tree, a):
        while isinstance(tree, tuple): tree = tree[2] if a[tree[0]] <= tree[1] else tree[3]
        return tree
    return lambda Z: np.log(np.array([np.mean([one(t, a) for t in forest], 0) for a in Z[:, cols].toarray()]) + 1e-3), nodes * 12

def temper(Z, y): return min(np.linspace(.2, 5, 97), key=lambda t: -np.log(soft(Z / t)[np.arange(len(y)), y] + 1e-12).mean())
def ece(P, y, bins=10):
    top, hit = P.max(1), P.argmax(1) == y; at = np.minimum((top * bins).astype(int), bins - 1)
    return float(sum(abs(top[at == b].mean() - hit[at == b].mean()) * (at == b).mean() for b in range(bins) if (at == b).any()))
def say(P, red, amber): return np.where(P[:, 2] >= red, 2, np.where(P[:, 1] + P[:, 2] >= amber, 1, 0))
def report(said, y):
    grid = [[int(((y == a) & (said == b)).sum()) for b in range(3)] for a in range(3)]; one = {}
    for k in range(3):
        tp = grid[k][k]; p = tp / max(1, sum(grid[a][k] for a in range(3))); rc = tp / max(1, sum(grid[k])); one[NAMES[k]] = dict(precision=round(p, 4), recall=round(rc, 4), f1=round(2 * p * rc / max(1e-9, p + rc), 4))
    return dict(n=len(y), scam_recall_red=round(float((said[y == 2] == 2).mean()), 4), scam_recall_red_or_amber=round(float((said[y == 2] > 0).mean()), 4), amber_red_recall=round(float((said[y > 0] > 0).mean()), 4),
                safe_false_alarm=round(float((said[y == 0] > 0).mean()), 4), safe_false_red=round(float((said[y == 0] == 2).mean()), 4), macro_f1=round(float(np.mean([v['f1'] for v in one.values()])), 4), per_class=one, confusion=grid)

ROMAN = [('chha', 'cha'), ('cha', 'chha'), ('huncha', 'hunxa'), ('cha ', 'xa '), ('garnus', 'garnuhos'), ('garnus', 'garnu hola'), ('tapai', 'tapaai'), ('hajur', 'hjur'), ('pathaunus', 'pathaunu'), ('ahile', 'aile'), ('paisa', 'paisaa'), ('kholnus', 'kholnuhos')]
def augment(text, language, r):
    """Only for training: other spellings, slips of the finger, capitals, broken-up addresses."""
    if language in ('roman_ne', 'mixed'):
        for a, b in ROMAN:
            if r.random() < .3: text = text.replace(a, b)
    if language in ('devanagari', 'mixed') and r.random() < .5: text = text.replace('नुहोस्', r.choice(['नुस्', 'नुहोला', 'नु', 'नुहोस']))
    if r.random() < .5:
        t = list(text)
        for _ in range(max(1, len(t) // 60)):
            i = r.randrange(1, max(2, len(t) - 1))
            if i < len(t) - 1 and t[i].isalpha() and t[i].isascii(): t[i:i + 1] = r.choice([[], [t[i], t[i]], [r.choice('aeiounhr')]])
        text = ''.join(t)
    k = r.random()
    return text.lower() if k < .3 else text.replace('. ', ' ') if k < .5 else text

def main():
    import random
    r = random.Random(SEED); sets = {n: load(n) for n in ('train', 'val', 'test', 'field', 'final')}; y = {n: np.array([x['label'] for x in s]) for n, s in sets.items()}
    more = [(augment(x['text_redacted'], x['language'], r), x['label']) for x in sets['train'] for _ in range(2)]
    X, idf = F.matrix([x['text_redacted'] for x in sets['train']] + [t for t, _ in more]); Y = np.r_[y['train'], [l for _, l in more]]
    M = {n: F.matrix([x['text_redacted'] for x in sets[n]], idf)[0] for n in ('val', 'test', 'field', 'final')}
    print('features', X.shape, 'rows', len(Y)); tried, runs = [], {}
    for name, make in [(f'logistic C={c}', (lambda c=c: logistic(X, Y, c))) for c in (30, 300, 3000)] + [(f'linear SVM C={c}', (lambda c=c: svm(X, Y, c))) for c in (30, 300)] + [('small network', lambda: mlp(X, Y)), ('extra trees', lambda: trees(X, Y))]:
        start = time.time(); run, extra = make(); Z = run(M['val']); t = temper(Z, y['val']); P = soft(Z / t); nll = float(-np.log(P[np.arange(len(P)), y['val']] + 1e-12).mean())
        base = report(P.argmax(1), y['val']); size = extra if isinstance(extra, int) else 4 * F.BUCKETS + 3 * len(F.DENSE) * 4
        tried.append(dict(model=name, val_macro_f1=base['macro_f1'], val_scam_recall=base['scam_recall_red'], val_safe_false_alarm=base['safe_false_alarm'], val_log_loss=round(nll, 4), bytes=size)); runs[name] = run, t, extra
        print(tried[-1], f'{time.time() - start:.0f}s', flush=True)
    linear = [x for x in tried if x['model'][:3] in ('log', 'lin')]; best = min(linear, key=lambda x: x['val_log_loss']); top = max(tried, key=lambda x: x['val_macro_f1'])
    run, temp, (W, b) = runs[best['model']]
    # One byte for each weight, exactly as the phone will use them. From here on only this rounded model is measured.
    scale = np.abs(W[:F.BUCKETS]).max(0) / 127; small = np.round(W[:F.BUCKETS] / scale).astype(np.int8)
    W8 = np.vstack([small * scale, np.round(W[F.BUCKETS:], 5)]); b = np.round(b, 5); temp = float(round(temp, 3)); prob = lambda Z: soft((Z @ W8 + b) / temp)
    PV = prob(M['val']); picks = []
    for red in np.arange(.3, .96, .02):
        for amber in np.arange(.3, .96, .02):
            s = report(say(PV, red, amber), y['val'])
            if s['safe_false_alarm'] <= .02 and s['scam_recall_red'] >= .9: picks.append((s['amber_red_recall'] + s['macro_f1'], round(float(red), 2), round(float(amber), 2)))
    if not picks: picks = [max((report(say(PV, .5, a), y['val'])['macro_f1'], .5, round(float(a), 2)) for a in np.arange(.4, .95, .02))]
    _, red, amber = max(picks)
    result = {n: report(say(prob(M[n]), red, amber), y[n]) for n in ('val', 'test', 'field', 'final')}
    calibration = {n: round(ece(prob(M[n]), y[n]), 4) for n in ('val', 'test', 'field', 'final')}
    model = dict(name='TinyScam', version=VERSION, seed=SEED, kind=best['model'], buckets=F.BUCKETS, temperature=temp, red=red, amber=amber, idf_step=.04, idf=base64.b64encode(np.round(idf * 25).astype(np.uint8).tobytes()).decode(),
                 scale=[float(f'{s:.8g}') for s in scale], weights=base64.b64encode(small.T.tobytes()).decode(), bias=b.tolist(), dense=F.DENSE, dense_weights=W8[F.BUCKETS:].tolist(),
                 official=F.OFFICIAL, names=F.NAMES, short=F.SHORT, risky=F.RISKY, bait=F.BAIT, groups=F.GROUPS)
    out = ROOT / 'app' / 'src' / 'main' / 'resources' / 'tinyscam'; out.mkdir(parents=True, exist_ok=True)
    (out / 'tinyscam.json').write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf8', newline='\n'); sha = hashlib.sha256((out / 'tinyscam.json').read_bytes()).hexdigest()
    onnx_info = export(W8, b, temp, M['test'], prob(M['test'])); size = (out / 'tinyscam.json').stat().st_size
    start = time.perf_counter()
    for x in sets['test'][:300]: prob(F.matrix([x['text_redacted']], idf)[0])
    ms = (time.perf_counter() - start) / 300 * 1000
    # What the phone has to reproduce exactly.
    check = [dict(text=x['text_redacted'], p=[round(float(v), 5) for v in p]) for n in ('test', 'field') for x, p in list(zip(sets[n], prob(M[n])))[:(60 if n == 'test' else 78)]]
    (ROOT / 'app' / 'src' / 'test' / 'resources' / 'tinyscam').mkdir(parents=True, exist_ok=True); (ROOT / 'app' / 'src' / 'test' / 'resources' / 'tinyscam' / 'check.json').write_text(json.dumps(check, ensure_ascii=False), encoding='utf8')
    P = prob(M['test']); said = say(P, red, amber); wrong = []
    for want, title in ((lambda a, s: a == 0 and s > 0, 'false_alarm'), (lambda a, s: a > 0 and s == 0, 'missed')):
        rows = [i for i in range(len(said)) if want(y['test'][i], said[i])]
        for i in rows[:30]: wrong.append(dict(kind=title, total=len(rows), label=NAMES[y['test'][i]], said=NAMES[said[i]], p_scam=round(float(P[i, 2]), 3), type=sets['test'][i]['scam_type'], text=sets['test'][i]['text_redacted']))
    P = prob(M['field']); said = say(P, red, amber); wrong += [dict(kind='field', label=NAMES[y['field'][i]], said=NAMES[said[i]], p_scam=round(float(P[i, 2]), 3), text=sets['field'][i]['text_redacted']) for i in range(len(said)) if said[i] != y['field'][i]]
    metrics = dict(version=VERSION, seed=SEED, sha256=sha, json_bytes=size, onnx=onnx_info, chosen=best['model'], best_on_validation=top['model'], tried=tried, thresholds=dict(red=red, amber=amber, temperature=temp), calibration_error=calibration,
                   python_ms_per_message=round(ms, 2), rows={n: len(s) for n, s in sets.items()}, model_alone=result)
    (DATA / 'metrics.json').write_text(json.dumps(metrics, indent=1), encoding='utf8'); (DATA / 'errors.json').write_text(json.dumps(wrong, ensure_ascii=False, indent=1), encoding='utf8')
    print(json.dumps(dict(chosen=best['model'], red=red, amber=amber, sha=sha[:12], size=size, onnx=onnx_info, ece=calibration, ms=round(ms, 2)))); [print(n, {k: v for k, v in result[n].items() if k != 'per_class'}) for n in result]

def export(W, b, temp, X, P):
    import onnx, onnxruntime
    from onnx import helper as h, numpy_helper as nh, TensorProto as T
    w = (W / temp).astype(np.float32); step = np.abs(w).max(0) / 127; q = np.round(w / step).astype(np.int8)
    graph = h.make_graph([h.make_node('DequantizeLinear', ['q', 'step', 'zero'], ['w'], axis=1), h.make_node('Gemm', ['features', 'w', 'b'], ['logits']), h.make_node('Softmax', ['logits'], ['probabilities'], axis=1)], 'tinyscam',
        [h.make_tensor_value_info('features', T.FLOAT, [None, w.shape[0]])], [h.make_tensor_value_info('probabilities', T.FLOAT, [None, 3])],
        [nh.from_array(q, 'q'), nh.from_array(step.astype(np.float32), 'step'), nh.from_array(np.zeros(3, np.int8), 'zero'), nh.from_array((b / temp).astype(np.float32), 'b')])
    model = h.make_model(graph, opset_imports=[h.make_opsetid('', 13)]); model.ir_version = 8; onnx.checker.check_model(model); path = DATA / 'tinyscam.onnx'; onnx.save(model, path)
    got = np.vstack([onnxruntime.InferenceSession(str(path)).run(None, {'features': X[i:i + 64].toarray().astype(np.float32)})[0] for i in range(0, X.shape[0], 64)])
    return dict(bytes=path.stat().st_size, sha256=hashlib.sha256(path.read_bytes()).hexdigest(), largest_difference=round(float(np.abs(got - P).max()), 5), same_class=float((got.argmax(1) == P.argmax(1)).mean()))
if __name__ == '__main__': main()
