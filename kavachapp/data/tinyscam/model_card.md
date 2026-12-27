# TinyScam model card

Version 1.0. A small logistic regression (C=300) over letters, words, address and sender features. It runs on the phone, offline.

- Weights: JSON, 355,068 bytes, SHA-256 `ccc55c7a64b4b67e13c14d5db8925724cfbae7de735a47026abcd3e777daf308`. This is what the app uses.
- ONNX copy: 197,012 bytes, SHA-256 `e0748f053605ee1edc227857c80f67bf38971168b14bdfe1479267862d6a86d8`. Not used in the app.
- Thresholds: red 0.5, amber 0.5, temperature 1.9, all chosen on the validation file.
- Speed: rules and model together take 0.15 ms per message on a computer. **Not measured on a phone.**

## The rules decide

On scams the hand-written rules did better than the model alone, so **the rules are primary** and the model can only add a sign. Official addresses and hard rules always win over it.

| On the test file | Scam shown red | Scam warned (red or amber) | Suspicious or scam warned | Safe wrongly warned |
|---|---|---|---|---|
| Rules alone | 78.8% | 96.4% | 64.6% | 1.8% |
| Model alone | 75.2% | 80.0% | 84.3% | 13.1% |
| **Both (in the app)** | **87.6%** | **98.3%** | **65.8%** | **2.7%** |

| Both, on every file | Scam shown red | Scam warned | Suspicious or scam warned | Safe wrongly warned |
|---|---|---|---|---|
| val | 86.2% | 100% | 67.8% | 0.6% |
| test | 87.6% | 98.3% | 65.8% | 2.7% |
| field (78) | 75.0% | 100% | 75.0% | 0% |
| final (44) | 50.0% | 95.0% | 95.0% | 4.2% (1 of 24) |

No safe message was shown red in any file.

| Model alone, test | Precision | Recall | F1 |
|---|---|---|---|
| Safe | .802 | .869 | .835 |
| Suspicious | .758 | .916 | .830 |
| Scam | .966 | .752 | .846 |

## Targets

| Target | Result |
|---|---|
| Scam shown red in at least 90% | **Missed**: 87.6% on test, 50% on final |
| Scam and suspicious warned in at least 95% | **Missed on test**: 65.8%. For scams alone 98.3% |
| Safe wrongly warned in at most 3% | Met on test (2.7%), **missed on final** (4.2%, one message) |
| Official address popping up as fake | 0 |

Calibration error: val .037, test .041, field .066, final .105.

Also tried: logistic C=30 and C=3000, linear SVM, a small network and extra trees. None was better by enough to justify its size.

`errors.json` holds 30 false alarms, 30 misses and 11 mistakes from the field file, with numbers masked.

## Limits

- Trained only on synthetic sentences. See `data_card.md`.
- It gives signs, never proof. "No red flags" is not a guarantee.
- It reads words. It does not open links and does not know who really sent a message.

Rebuild with `python tools/train_tinyscam.py`.
