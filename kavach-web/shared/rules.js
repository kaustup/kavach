// Made by tools/sync-rules.py from the Android app. Do not edit by hand.
export default {
 "warningOff": "\\b(?:never|do not|don'?t|not to|avoid)\\s+(?:[a-z]+\\s+)?(?:send|shar|giv|tell|provid|forward|reply|enter|submit|install|download)[a-z]*|\\b(?:nadinu|nabhannu|napathau|nathich)[a-z]*|नदिनु|नभन्नु|नपठाउनु|नथिच्नु|(?<!not )(?<!don't )(?<!dont )\\bhang up|\\bphone katnus|फोन काट्नु|\\bnever asks?\\b|\\bmagdaina|माग्दैन|\\bdo not (?:pay|click)",
 "secret": "\\b(?:otp|m-?pin|pin|cvv|passcode|password|verification code|security code|(?:6|six)[- ]?digits?(?: ko)? (?:code|number))\\b|\\bthe code (?:that|which|you|on|from)\\b|\\b(?:aako|gako|gayeko) [a-z0-9 ]{0,20}(?:code|number)\\b|(?:आएको|गएको)[^।]{0,25}नम्बर|\\bcode\\b(?=[a-z ]{0,20}\\b(?:pathau|pathai|dinu|bhan|lekh))|ओटीपी|पासवर्ड|पिन नम्बर|कोड",
 "passOn": "\\b(?:send|share|give|tell|provide|forward|reply|bhannu[a-z]*|bhan[ai]?din[a-z]*|read (?:out|me)|lekhnus|dinu[a-z]*|pathau[a-z]*|pathaidinu[a-z]*|pathaideu[a-z]*)\\b|पठाउ|पठाइदे|दिनुहोस|दिनुस|भन्नुहोस|भन्नुस|भनिदिनु|लेख्नुहोस",
 "typeIn": "\\b(?:enter|confirm|submit)\\b",
 "asksForCode": {
  "points": 60,
  "title": "Asks secret code",
  "detail": "No bank, wallet or police officer needs your OTP, PIN or password. Whoever has it can empty your account."
 },
 "rules": [
  {
   "points": 50,
   "title": "PIN to receive",
   "detail": "Receiving money never needs your PIN. Scanning and entering it sends money out.",
   "excusable": true,
   "patterns": [
    "\\b(?:scan|enter|type|halnus|thichnus)\\b|स्क्यान|हाल्नु",
    "\\b(?:m-?pin|pin)\\b|पिन|\\bqr\\b|(?:approve|स्वीकृत)",
    "\\b(?:receive|get|claim|refund|cashback|come to you|enters? your|credited|(?:khata|kai|halnus)[a-z0-9 ,]{0,20}aau[a-z]*|aaucha|aauncha|lina|firta)\\b|पाउन|प्राप्त गर्न|आउँछ|फिर्ता"
   ]
  },
  {
   "points": 50,
   "title": "Wants phone control",
   "detail": "Screen-sharing apps let a stranger use your phone and read your codes.",
   "excusable": true,
   "patterns": [
    "\\b(any ?desk|team ?viewer|quick ?support|rust ?desk|screen ?shar[a-z]*|remote (?:access|control)|share your screen|screen dekhau[a-z]*)\\b|स्क्रिन (?:सेयर|देखाए)|रिमोट एक्सेस"
   ]
  },
  {
   "points": 50,
   "title": "Threatens you",
   "detail": "Police do not settle cases over the phone or for a transfer. Threats are there to stop you thinking.",
   "excusable": false,
   "patterns": [
    "\\b(arrest(?:ed)? (?:warrant|you)|digital arrest|warrant (?:against|in) you[a-z]*|leak (?:your|the) (?:photo|video|pic)[a-z]*|(?:your|ur) (?:private|nude) (?:photo|video|pic)[a-z]*|legal action against you)\\b|पक्राउ पुर्जी|भाइरल (?:गरिदिन्छु|गर्दिन्छु|बनाइदिन्छु)"
   ]
  },
  {
   "points": 35,
   "title": "Says you won something",
   "detail": "You cannot win a draw you never entered. The next step is always a fee.",
   "excusable": false,
   "patterns": [
    "\\b(you(?:'ve| have)? won|you are (?:the |a |our )?(?:lucky )?winner|lucky (?:draw|winner)|lottery|jackpot|prize money|chitthaa? paryo|jitnu ?bha[a-z]*)\\b|उपहार जित्नु|जित्नुभ|चिट्ठा",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 35,
   "title": "Wants money first",
   "detail": "Paying a fee to receive money, a parcel or a job is the oldest trick there is.",
   "excusable": false,
   "patterns": [
    "\\b((?:processing|registration|clearance|customs|delivery|release|activation|service|advance|security|visa|address update)[- ](?:fee|charge|deposit|payment)s?|pay (?:a |the )?(?:small )?(?:fee|tax|charge)|advance (?:pathau[a-z]*|tir[a-z]*))\\b|दस्तुर|अग्रिम भुक्तानी"
   ]
  },
  {
   "points": 35,
   "title": "Too much money",
   "detail": "Guaranteed profit does not exist. Real employers do not hire strangers by text.",
   "excusable": false,
   "patterns": [
    "\\b(guaranteed (?:profit|return|income|[a-z]+ visa|visa)s?|double your (?:money|investment)|(?:daily|weekly) (?:profit|income|earning)s?|earn (?:rs\\.?|npr|\\$|up ?to)? ?[0-9,]+|work from home|part[- ]?time job|like (?:and subscribe|youtube videos?)|no (?:experience|investment) (?:needed|required)|crypto (?:trading|investment)|ghar(?:mai|ma) basera)\\b|घरमै बसेर|दैनिक कमाइ|भिसा ग्यारेन्टी|ग्यारेन्टी (?:भिसा|नाफा|कमाइ)|पैसा दोब्बर"
   ]
  },
  {
   "points": 30,
   "title": "Account threat",
   "detail": "Fake KYC and blocked-account messages are among the scams the Cyber Bureau keeps making arrests for.",
   "excusable": false,
   "patterns": [
    "\\b(kyc|(?:account|wallet|card|sim|number|khata)[a-z0-9_ ]{0,30}(?:block|suspend|expire|deactivat|limit|clos|lock|band)[a-z]*|(?:block|suspend|deactivat|lock)[a-z]*[a-z0-9_ ]{0,20}(?:account|wallet|card|sim))\\b|खाता (?:बन्द|ब्लक|रोक्का)|केवाईसी"
   ]
  },
  {
   "points": 30,
   "title": "Friend needs money",
   "detail": "Call them on the number you already have before you send anything.",
   "excusable": false,
   "patterns": [
    "\\b((?:this is )?my new number|(?:i(?:'m| am)|he is|she is) (?:in|at) (?:the )?hospital|had an accident|send (?:me )?(?:some )?money|need money urgently|paisa (?:pathau[a-z]*|halidinu[a-z]*|chahiyo))\\b|पैसा पठाउ|दुर्घटना"
   ]
  },
  {
   "points": 25,
   "title": "Parcel fee",
   "detail": "Check with the courier using the number on its own website.",
   "excusable": false,
   "patterns": [
    "\\b((?:parcel|package|shipment|courier)[a-z0-9_ ,.']{0,40}(?:held|hold|stuck|pending|customs|undeliver[a-z]*|fail[a-z]*)|customs (?:office|department))\\b|भन्सार"
   ]
  },
  {
   "points": 15,
   "title": "Rushes you",
   "detail": "Hurry is a tool. A real organisation gives you time to check.",
   "excusable": false,
   "patterns": [
    "\\b(urgent(?:ly)?|immediately|right now|act now|within [0-9]+ ?(?:hour|hr|minute|min)s?|last chance|final (?:notice|warning)|today only|expires? (?:today|soon)|turunta?i?|ahile ?nai|chhito)\\b|तुरुन्त|छिटो|आजै"
   ]
  },
  {
   "points": 10,
   "title": "Moves the chat",
   "detail": "Scammers prefer WhatsApp and Telegram because they are harder to trace.",
   "excusable": false,
   "patterns": [
    "\\b((?:contact|message|text|add|join|chat|reply)[a-z0-9_ ]{0,25}(?:whats ?app|telegram|viber)|t\\.me/|wa\\.me/)"
   ]
  },
  {
   "points": 30,
   "title": "Says you won something",
   "detail": "You cannot win a draw you never entered. The next step is always a fee.",
   "excusable": true,
   "patterns": [
    "\\b(?:award|offer|free|draw|bonus|cashback|chittha|upahar|lottery|coupon|voucher|puraskar)\\b[^.\\n]{0,50}\\b(?:paryo|parnu ?bhayo|paunu ?bhayo|jityo|aako cha|diyo|tayar cha|chhanin?[iu][a-z]*|samma matra|lina baki)\\b|\\b(?:tapai|hajur)[^.\\n]{0,40}\\b(?:award|upahar|puraskar|cashback)\\b|\\byou (?:were|are|have been) (?:picked|chosen|selected) (?:in|to|for)\\b|\\b(?:bonus|reward|cashback|voucher|coupon|prize)\\b[^.\\n]{0,45}\\b(?:is waiting|is ready|was added|expires|customers only)|\\b(?:anniversary|festival) (?:gift|draw)|\\bfree for you\\b|(?:बोनस|उपहार|क्यासब्याक|कुपन|भाउचर|अफर|अवार्ड|लटरी|ड्र|पुरस्कार)[^।\\n]{0,50}(?:पर्यो|पर्नुभयो|पाउनुभयो|तयार छ|आएको छ|सम्म मात्र|लिन बाँकी|जितेको|जित्यो|जित्नु)|(?:सित्तैमा|फ्री)[^।\\n]{0,30}(?:दियो|पर्यो|छानिनु)|सित्तैमा[^।\\n]{0,30}तपाईं",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 35,
   "title": "Wants money first",
   "detail": "Paying a fee to receive money, a parcel or a job is the oldest trick there is.",
   "excusable": true,
   "patterns": [
    "\\b(?:send|pay|transfer|deposit) (?:only )?(?:rs|npr)\\.? ?[0-9,]+[^.\\n]{0,40}\\b(?:to release|first|to receive|to claim|as security|to stop|registration)|\\b(?:small|delivery|registration|processing|darta) (?:charge|fee|shulka|sulka)\\b|\\b(?:send|pay) (?:the |an )?advance\\b|\\bsecurity deposit\\b|\\badvance (?:rs|npr)|\\bwill be refunded\\b|\\bfor the paperwork|\\bkagaj banauna\\b[^.\\n]{0,30}\\b(?:lagcha|pathau)|\\bclear the (?:tax|duty)|\\bpay the (?:penalty|fine)|\\bdeposit to begin|\\bpaisa halera suru|कागजात बनाउन[^।\\n]{0,30}(?:लाग्छ|पठाउनु)|कर रु[^।\\n]{0,25}(?:मात्र|पछि)|पैसा हालेर सुरु|\\b(?:charge|fee|shulka|sulka|tax|deposit)\\b[^.\\n]{0,30}\\b(?:tirnu|halnu|pathau)|\\b(?:yo|[0-9x]{10,13}) ?(?:esewa |khalti )?(?:number |khata )?ma (?:chito )?(?:halnus|pathaunus|pathaide)|\\b(?:pathaunus|halnus|tirnus|tire ?pachi|tirepachi)\\b[^.\\n]{0,12}\\b(?:ani|pachi|matra)\\b[^.\\n]{0,15}\\b(?:paunu|firta|aaucha|huncha)|धरौटी|पेश्की|शुल्क[^।\\n]{0,30}(?:तिर्नु|पठाउनु|जम्मा|हाल्नु)|(?:यो (?:नम्बर|खाता)|[0-9०-९x]{10})\\s?मा[^।\\n]{0,12}(?:हाल्नु|पठाउनु|जम्मा)|सुरुमा[^।\\n]{0,30}(?:लगानी|बुझाउ|जम्मा)|दर्ता[^।\\n]{0,25}(?:पठाउनु|इसेवा गर्नु)",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 35,
   "title": "Too much money",
   "detail": "Guaranteed profit does not exist. Real employers do not hire strangers by text.",
   "excusable": true,
   "patterns": [
    "\\bdobbar\\b|\\b(?:get|becomes?|paisa) double\\b|\\bdouble (?:garne|your|ho)\\b|\\b(?:dinko|din ko|daily|hapta ko|harek (?:din|beluka))\\b[^.\\n]{0,20}(?:\\b(?:rs|npr)|[0-9,]{4})|(?:\\b(?:rs|npr)\\.? ?)[0-9,]{3,}[^.\\n]{0,12}\\b(?:a day|per day|each day|a week|daily|every (?:day|week|evening)|dinko|din ko)|\\bpaid every (?:day|evening)[^.\\n]{0,8}(?:rs|npr)|\\b(?:nafa|profit|returns?)\\b[^.\\n]{0,20}\\b(?:pakka|guarantee[a-z]*|certain)|\\bguarantee[a-z]*\\b[^.\\n]{0,15}\\b(?:nafa|visa|ipo|allotment)|\\bvisa (?:pakka|guarantee)|\\b(?:zero|no) risk\\b|\\brisk chaina|\\bpassive income|\\binside quota|\\bbhitri (?:quota|share)|\\bbhitra ko manche|\\bipo pakk?a|\\bbecomes? [0-9,]+[^.\\n]{0,20}\\b(?:week|days?)|\\bhapta pichhe|\\bwithout interview|\\binterview bina|\\bghar ?(?:mai )?(?:basera|baithi)|\\b100 ?(?:%|percent) (?:sure|pakka)|\\bhiring online workers|\\bonline kaam|दोब्बर|(?:दिनको|हप्ताको|हप्तैपिच्छे|हरेक (?:दिन|बेलुका))[^।\\n]{0,15}(?:रु|[0-9०-९,]{4}|हजार)|नाफा[^।\\n]{0,15}(?:पक्का|ग्यारेन्टी)|भित्री (?:कोटा|सेयर)|जोखिम छैन|आईपीओ पक्का|भिसा पक्का|मासिक[^।\\n]{0,20}कमाउ",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 50,
   "title": "Threatens you",
   "detail": "Police do not settle cases over the phone or for a transfer. Threats are there to stop you thinking.",
   "excusable": false,
   "patterns": [
    "\\b(?:your name|against you|tapai|naam ma)\\b[^.\\n]{0,30}\\bwarrant\\b|\\bwarrant\\b[^.\\n]{0,40}\\b(?:your name|tapai)|\\byou (?:will|can) be arrested|\\b(?:son|daughter|chhora|chora|chhori)\\b[^.\\n]{0,25}\\b(?:custody|thana)|\\bpakrau parnu|\\b(?:private|niji) (?:photo|video)[a-z]*\\b[^.\\n]{0,40}\\b(?:viral|post them|hami sanga|contacts)|\\bviral gar(?:chau|idinchu|chu)|\\b(?:sim|number)\\b[^.\\n]{0,30}\\b(?:crime|apradh)|\\bor go to jail|\\bnatire jail|वारेन्ट|पक्राउ पर्नु|(?:थाना|प्रहरी)[^।\\n]{0,20}(?:चुपचाप|मुद्दा छ)|जरिवाना नतिरे|भाइरल गर्छ|डिजिटल अरेस्ट|सिम अपराध|लागुऔषध",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 30,
   "title": "Account threat",
   "detail": "Fake KYC and blocked-account messages are among the scams the Cyber Bureau keeps making arrests for.",
   "excusable": false,
   "patterns": [
    "\\b(?:line|sim|number|account|page|id|meter)\\b[^.\\n]{0,40}\\b(?:katcha|katincha|banda (?:huncha|hudai)|rokiyo|delete huncha|lock huncha|(?:be|getting) (?:cut|deleted|blocked)|not registered|darta chaina|limited)\\b|(?:सिम|लाइन|नम्बर|खाता|वालेट|पेज|कार्ड|बैंकिङ)[^।\\n]{0,40}(?:ब्लक|बन्द हु|काटि|काट्छ|लक हु|मेटिन्छ|रोकियो|रोक्का|सीमित|जोखिम|म्याद सकि)",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 30,
   "title": "Friend needs money",
   "detail": "Call them on the number you already have before you send anything.",
   "excusable": true,
   "patterns": [
    "\\baccident bhayo|\\baccident ma paryo|\\bhospital ma (?:chu|admit)|\\bid (?:was )?hack|\\bnaya (?:esewa )?number (?:ho|bata)|\\bpaisa chahiyo|\\bbidesh ma phaseko|\\bphone nagarnus khali|\\bphone broke|\\bstuck abroad|\\btemporary number|अस्पतालमा छु|नयाँ नम्बर हो|आईडी ह्याक|विदेशमा फसेको|पैसा चाहियो",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 25,
   "title": "Parcel fee",
   "detail": "Check with the courier using the number on its own website.",
   "excusable": true,
   "patterns": [
    "\\bparcel\\b[^.\\n]{0,40}\\b(?:rokiy?[a-z]*|atkiy?[a-z]*|dina sakena|stuck)|\\bdelivery (?:bhayena|failed)|\\baddress (?:incomplete|milena|galat)|\\bcustoms is waiting|\\bunpaid duty|\\bcould not deliver your|\\bbhansar\\b|पार्सल[^।\\n]{0,40}(?:रोकि|अड्कि|दिन सकेन|भेटियो)|ठेगाना (?:मिलेन|गलत)|डेलिभरी भएन",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 30,
   "title": "Easy loan",
   "detail": "A real lender checks papers first and takes no money before giving any.",
   "excusable": true,
   "patterns": [
    "\\b(?:loan|rin)\\b[^.\\n]{0,40}\\b(?:without documents|no (?:documents|paper|guarantee)|approved?|pass bhayo|chahidaina|with only|file)\\b|\\b(?:kagaj bina|instant|low interest|kam byaj|youth|yuwa|bad credit)\\b[^.\\n]{0,40}\\b(?:loan|rin)\\b|\\b5 minute ma[^.\\n]{0,15}\\brin\\b|\\bjasto sukai[^.\\n]{0,12}rin|(?:कागज बिना|कम ब्याज|युवा|जोसुकै)[^।\\n]{0,30}ऋण|ऋण[^।\\n]{0,40}(?:पास भयो|धितो चाहिँदैन|फाइल तयार)|मिनेटमा[^।\\n]{0,15}ऋण",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 25,
   "title": "Refund trick",
   "detail": "Money sent by mistake or a surprise refund is a way to make you pay or scan.",
   "excusable": true,
   "patterns": [
    "\\b(?:sent|code|paid)\\b[^.\\n]{0,40}\\bby mistake|\\bmistakenly sent|\\bgalti le\\b[^.\\n]{0,40}\\b(?:pathay|code|gayo)|\\brefund\\b[^.\\n]{0,25}\\b(?:is ready|tayar cha)|\\bharayeko paisa|\\blost money|\\bgalat payment|\\bwrong (?:payment|transfer)|\\barmy (?:officer|ma chu)|\\bmerchant prize|\\bqr (?:was changed|feriyo|has a new name)|QR फेरि|गल्तीले[^।\\n]{0,40}(?:पठाए|कोड)|गलत भुक्तानी|हराएको पैसा|फिर्ता[^।\\n]{0,15}तयार छ|सेनामा छु|मर्चेन्ट पुरस्कार",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 15,
   "title": "Claims to be support",
   "detail": "Hang up and dial the number on the official website yourself.",
   "excusable": true,
   "patterns": [
    "\\b(?:head office|support|technical team|bank officer|office)(?: here| bata\\b)|\\bcalling from\\b|\\bbata bol[a-z]*|\\bbank ko officer|\\bhas a virus|\\bvirus cha\\b|(?:कार्यालय|सपोर्ट|टोली|बैंक)बाट ?(?:बोल|,)|बाट बोल|भाइरस छ",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  },
  {
   "points": 20,
   "title": "Moves the chat",
   "detail": "Scammers prefer WhatsApp and Telegram because they are harder to trace.",
   "excusable": true,
   "patterns": [
    "\\b(?:telegram|whats ?app|viber)\\b[^.\\n]{0,30}\\b(?:manager|agent|officer|channel|task|hr)\\b|\\b(?:manager|agent|officer|hr)\\b[^.\\n]{0,12}\\b(?:on |ma )?(?:telegram|whats ?app|viber)\\b|(?:टेलिग्राम|वाट्सएप|भाइबर)[^।\\n]{0,30}(?:म्यानेजर|एजेन्ट|अफिसर|च्यानल|काम)",
    "^(?!.*(?:\\bthag|ठग|नक्कली|\\bnakkali|\\bbeware|\\bfake\\b|\\bscam|\\bfraud|\\bpolice (?:arrested|said)|\\bpretend)).*"
   ]
  }
 ]
};
