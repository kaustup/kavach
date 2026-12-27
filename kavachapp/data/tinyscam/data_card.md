# TinyScam data card

Version 1.0, seed 20261226, built by `tools/tinyscam/build_dataset.py`.

**Every row is synthetic.** The team wrote the sentence patterns by hand and a script filled in names, amounts and addresses. There are no real chats, codes, accounts, phone numbers or people in it, and no outside dataset was used, so there is no licence to clear. Digits that could be a code or number are masked.

| File | Rows | Safe | Suspicious | Scam | What it is for |
|---|---|---|---|---|---|
| train.jsonl | 5,400 | 2,300 | 1,150 | 1,950 | Training |
| val.jsonl | 1,160 | 490 | 250 | 420 | Choosing the model and thresholds |
| test.jsonl | 1,160 | 490 | 250 | 420 | Never used for tuning |
| field.jsonl | 78 | | | | Messages written the way people really type. Its mistakes were used to improve the rules |
| final.jsonl | 44 | | | | Written last, after the rules were finished, and never tuned on |

Train, val and test hold 7,720 rows. No sentence pattern or scam address is shared between them, so a copy of a training sentence cannot turn up in the test.

- Language: Roman Nepali 3,389, English 1,808, Devanagari 1,706, mixed 817.
- Source: chat 3,615, SMS 1,818, poster text 1,757, QR 362, words said in a call 168.
- Safe rows include hard ones: official shop and bank messages, "do not share your OTP" notices, real deliveries, money between family, shop QR codes, honest jobs and IPO news.

## Fields

`id, source_type, language, sender_type, text_redacted, url, domain, qr_receiver, qr_amount, label (0 safe, 1 suspicious, 2 scam), scam_type, reasons, origin`

## Limits

- Synthetic sentences are tidier than real ones. Results on `final.jsonl` are clearly lower than on `test.jsonl`, and real messages may be lower still.
- `field.jsonl` and `final.jsonl` are small, so one message moves the result by several points.
- Only 168 rows are words from calls. Local languages other than Nepali are missing.
