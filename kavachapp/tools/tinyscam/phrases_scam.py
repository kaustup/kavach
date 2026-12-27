"""Scam sentences, written by hand for this project. Nothing here was copied from a real person's messages.
Every line is one phrase. Lines are divided between train, val and test, so a test sentence was never seen in training."""

# What the scammer wants. A hook below names which of these fit.
ASKS = {
    'link': {
        'en': """Claim it here: {u}
Tap the link to confirm: {u}
Log in now at {u}
Open {u} and enter your details
Verify yourself on {u} before {t}
Fill the form at {u}
Visit {u} to continue
Complete the process: {u}""",
        'ro': """Yo link ma click garnus {u}
{u} ma gayera form bharnus
Ahile nai {u} kholnus
Link thichera login garnus: {u}
Yaha bata linus {u}
{u} ma details halnus
Verify garna {u} ma janus
Tala ko link kholera confirm garnus {u}""",
        'de': """यो लिंकमा थिच्नुहोस् {u}
{u} मा गएर फारम भर्नुहोस्
अहिले नै {u} खोल्नुहोस्
लिंक खोलेर लगइन गर्नुहोस्: {u}
यहाँबाट लिनुहोस् {u}
{u} मा आफ्नो विवरण हाल्नुहोस्
प्रमाणित गर्न {u} मा जानुहोस्
तलको लिंकबाट पुष्टि गर्नुहोस् {u}""",
    },
    'otp': {
        'en': """Send us the OTP you just received
Share the 6 digit code to finish
Tell me the code that came on your phone
Reply with your PIN to confirm
Give the verification code to our agent
Forward the code from the SMS to this number
Read out the OTP to our officer
Provide your MPIN and password for checking""",
        'ro': """Ahile aako OTP pathaunus
SMS ma aako code malai bhannus
Tapai ko PIN number dinus
Code aayo bhane yaha lekhnus
OTP hamro staff lai bhanidinus
Verification code reply garnus
Phone ma aako 6 digit ko code dinus
MPIN ra password pathaidinus""",
        'de': """अहिले आएको OTP पठाउनुहोस्
SMS मा आएको कोड मलाई भन्नुहोस्
तपाईंको PIN नम्बर दिनुहोस्
कोड आएपछि यहाँ लेख्नुहोस्
हाम्रो कर्मचारीलाई OTP भन्नुहोस्
प्रमाणीकरण कोड जवाफमा पठाउनुहोस्
फोनमा आएको ६ अंकको कोड दिनुहोस्
पासवर्ड र पिन पठाइदिनुहोस्""",
    },
    'pay': {
        'en': """Pay the processing fee of Rs {a} first
Send Rs {a} to {p} to release it
Deposit Rs {a} as security, it will be refunded
A small charge of Rs {a} must be paid today
Transfer the registration fee Rs {a} to this wallet
Clear the tax of Rs {a} before delivery
Send the advance of Rs {a} on eSewa {p}
You only have to pay Rs {a} for the paperwork""",
        'ro': """Pahila processing fee Rs {a} tirnus
Rs {a} {p} ma pathaunus ani paunu huncha
Security deposit Rs {a} halnus pachi firta huncha
Sano charge Rs {a} aaja nai tirnu parcha
Registration ko lagi Rs {a} eSewa garnus
Tax Rs {a} tirepachi matra aaucha
Advance Rs {a} yo number ma halnus {p}
Kagaj banauna Rs {a} matra lagcha pathaunus""",
        'de': """पहिला प्रोसेसिङ शुल्क रु {a} तिर्नुहोस्
रु {a} {p} मा पठाउनुहोस् अनि पाउनुहुन्छ
धरौटी रु {a} हाल्नुहोस् पछि फिर्ता हुन्छ
सानो शुल्क रु {a} आजै तिर्नुपर्छ
दर्ताका लागि रु {a} इसेवा गर्नुहोस्
कर रु {a} तिरेपछि मात्र आउँछ
पेश्की रु {a} यो नम्बरमा हाल्नुहोस् {p}
कागजात बनाउन रु {a} लाग्छ पठाउनुहोस्""",
    },
    'app': {
        'en': """Install AnyDesk and give me the number on the screen
Download TeamViewer so our engineer can help
Turn on screen sharing and open your wallet
Install this app to fix it {u}app.apk
Put QuickSupport on your phone and read me the ID
Allow remote access for two minutes
Share your screen and log in to the bank""",
        'ro': """AnyDesk install garera number bhannus
TeamViewer download garnus hamro engineer le milaidincha
Screen share on garera wallet kholnus
Yo app halnus {u}app.apk
QuickSupport rakhera ID malai dinus
Remote access allow garnus dui minute lai
Screen dekhaunus ani bank ma login garnus""",
        'de': """AnyDesk राखेर नम्बर भन्नुहोस्
TeamViewer डाउनलोड गर्नुहोस् हाम्रो इन्जिनियरले मिलाउँछ
स्क्रिन सेयर खोलेर वालेट खोल्नुहोस्
यो एप राख्नुहोस् {u}app.apk
QuickSupport राखेर आईडी मलाई दिनुहोस्
दुई मिनेटका लागि रिमोट एक्सेस दिनुहोस्
स्क्रिन देखाएर बैंकमा लगइन गर्नुहोस्""",
    },
    'chat': {
        'en': """Add our manager on Telegram to start
Message the agent on WhatsApp {p}
Join the group and deposit to begin
Contact the officer on Viber {p} right now
Text YES on WhatsApp to get your first task
Join our Telegram channel, seats are closing""",
        'ro': """Telegram ma hamro manager lai add garnus
WhatsApp ma agent lai message garnus {p}
Group join garera paisa halera suru garnus
Viber ma officer lai ahile nai kura garnus {p}
WhatsApp ma YES lekhera pahilo task linus
Telegram channel ma aaunus seat sakina lagyo""",
        'de': """टेलिग्राममा हाम्रो म्यानेजरलाई थप्नुहोस्
वाट्सएपमा एजेन्टलाई सन्देश पठाउनुहोस् {p}
समूहमा आएर पैसा हालेर सुरु गर्नुहोस्
भाइबरमा अफिसरसँग अहिले नै कुरा गर्नुहोस् {p}
वाट्सएपमा YES लेखेर पहिलो काम लिनुहोस्
टेलिग्राम च्यानलमा आउनुहोस् सिट सकिन लाग्यो""",
    },
    'qr': {
        'en': """Scan this QR and enter your PIN to receive Rs {a}
To get the refund scan the code I sent and put your PIN
Just scan my QR, the money will come to you
Accept the payment by scanning this and typing your MPIN
The QR was changed, pay {n} now instead of the shop
Scan and approve so that Rs {a} enters your account""",
        'ro': """Yo QR scan garera PIN halnus Rs {a} aaucha
Refund lina maile pathako QR scan garnus ani PIN halnus
Mero QR scan garnus paisa tapai kai ma aaucha
Paisa lina yo scan garera MPIN thichnus
Pasal ko QR feriyo aba {n} ko naam ma tirnus
Scan garera approve garnus Rs {a} khata ma aaucha""",
        'de': """यो QR स्क्यान गरेर PIN हाल्नुहोस् रु {a} आउँछ
फिर्ता लिन मैले पठाएको QR स्क्यान गरी PIN हाल्नुहोस्
मेरो QR स्क्यान गर्नुहोस् पैसा तपाईंलाई नै आउँछ
पैसा पाउन यो स्क्यान गरेर MPIN थिच्नुहोस्
पसलको QR फेरियो अब {n} को नाममा तिर्नुहोस्
स्क्यान गरेर स्वीकृत गर्नुहोस् रु {a} खातामा आउँछ""",
    },
}

# type: (asks that fit, hooks)
HOOKS = {
    'wallet_reward': ('link otp pay', {
        'en': """Congratulations! You have won a {b} cashback of Rs {a}
{b} is giving Rs {a} to 100 lucky users and you are one
Your {b} bonus of Rs {a} is waiting and expires {t}
Dear {b} user, Rs {a} reward was added to your name
{b} anniversary gift: Rs {a} free for you
You were picked in the {b} festival draw for Rs {a}
Unclaimed {b} reward: Rs {a}""",
        'ro': """Badhai cha! Tapai le {b} bata Rs {a} jitnu bhayo
{b} ko offer ma tapai lai Rs {a} paryo
{b} bonus Rs {a} {t} samma matra
{b} le tapai lai Rs {a} free diyo
Tapai ko naam ma {b} ko Rs {a} upahar aako cha
{b} ko dashain lucky draw ma tapai parnu bhayo
{b} cashback Rs {a} lina baki cha""",
        'de': """बधाई छ! तपाईंले {b} बाट रु {a} जित्नुभयो
{b} को अफरमा तपाईंलाई रु {a} पर्‍यो
{b} बोनस रु {a} {t} सम्म मात्र
{b} ले तपाईंलाई रु {a} सित्तैमा दियो
तपाईंको नाममा {b} को रु {a} उपहार आएको छ
{b} को दशैं लक्की ड्रमा तपाईं पर्नुभयो
{b} क्यासब्याक रु {a} लिन बाँकी छ""",
    }),
    'fake_shop': ('link pay', {
        'en': """Daraz mega sale, {i} for only Rs {a}
Your Daraz coupon worth Rs {a} is ready
Daraz 11.11 winner: free {i}
Clearance: {i} 90 percent off, last 5 pieces
You were chosen to test a {i} from Daraz for free
Daraz voucher Rs {a} for old customers only""",
        'ro': """Daraz ma {i} Rs {a} ma matra
Tapai ko Daraz coupon Rs {a} tayar cha
Daraz 11.11 ma free {i} paryo tapai lai
Stock sakina lagyo {i} 90 percent off
Daraz ko {i} free ma test garna tapai chhaninu bhayo
Purano customer lai Daraz voucher Rs {a}""",
        'de': """दराजमा {i} रु {a} मा मात्र
तपाईंको दराज कुपन रु {a} तयार छ
दराज ११.११ मा सित्तैमा {i} तपाईंलाई पर्‍यो
स्टक सकिन लाग्यो {i} ९० प्रतिशत छुट
दराजको {i} सित्तैमा परीक्षण गर्न तपाईं छानिनुभयो
पुराना ग्राहकलाई दराज भाउचर रु {a}""",
    }),
    'ipo': ('link pay otp', {
        'en': """Guaranteed IPO allotment for you, 100 percent sure
Your {co} IPO allotment failed, fix it to get 50 units
MeroShare account will be closed, renew your DEMAT
We can get you {co} IPO shares through inside quota
IPO allotment confirmed, release your units today
Double your units of {co} IPO with our broker""",
        'ro': """IPO pakka parcha hamro bata 100 percent
{co} IPO allotment fail bhayo milaunus 50 kitta paunu huncha
MeroShare account banda huncha DEMAT renew garnus
Bhitri quota bata {co} ko IPO dilaidinchu
IPO paryo tapai lai aaja nai kitta release garnus
Hamro broker bata {co} IPO dobbar kitta linus""",
        'de': """हामीबाट आईपीओ पक्का पर्छ १०० प्रतिशत
{co} आईपीओ बाँडफाँट असफल भयो मिलाउनुहोस् ५० कित्ता पाउनुहुन्छ
मेरोसेयर खाता बन्द हुन्छ डिम्याट नवीकरण गर्नुहोस्
भित्री कोटाबाट {co} को आईपीओ दिलाइदिन्छु
आईपीओ पर्‍यो तपाईंलाई आजै कित्ता निकाल्नुहोस्
हाम्रो ब्रोकरबाट {co} आईपीओ दोब्बर कित्ता लिनुहोस्""",
    }),
    'job': ('pay chat link', {
        'en': """Earn Rs {a} daily by liking YouTube videos
Part time job from home, no experience, Rs {a} per day
Dubai hotel job with visa guaranteed, salary Rs {a}
Amazon is hiring online workers in Nepal, Rs {a} a week
Simple typing work, paid every evening Rs {a}
You are selected for a Qatar job without interview
Rate hotels on your phone and get Rs {a} each day""",
        'ro': """YouTube video like garera dinko Rs {a} kamaunus
Ghar mai basera part time kaam dinko Rs {a}
Dubai hotel ma jagir visa guarantee talab Rs {a}
Amazon le Nepal ma online kaam didaicha hapta ko Rs {a}
Sajilo typing kaam harek beluka Rs {a}
Interview bina Qatar jagir ma chhaninu bhayo
Phone bata hotel rating garera dinko Rs {a}""",
        'de': """युट्युब भिडियो लाइक गरेर दिनको रु {a} कमाउनुहोस्
घरमै बसेर पार्ट टाइम काम दिनको रु {a}
दुबई होटलमा जागिर भिसा ग्यारेन्टी तलब रु {a}
अमेजनले नेपालमा अनलाइन काम दिँदैछ हप्ताको रु {a}
सजिलो टाइपिङ काम हरेक बेलुका रु {a}
अन्तर्वार्ता बिना कतार जागिरमा छानिनुभयो
फोनबाट होटल रेटिङ गरेर दिनको रु {a}""",
    }),
    'lottery': ('pay otp chat', {
        'en': """Your number won Rs {a} in the {co} lottery
KBC lucky draw: your SIM won 25 lakh
WhatsApp global award: you get Rs {a}
You won a {i} in our monthly draw
Coca Cola promotion selected your number for Rs {a}
International lottery department has your cheque of Rs {a}""",
        'ro': """Tapai ko number le {co} lottery ma Rs {a} jityo
KBC lucky draw ma tapai ko SIM lai 25 lakh paryo
WhatsApp award ma tapai le Rs {a} paunu bhayo
Hamro chittha ma tapai lai {i} paryo
Coca Cola ko offer ma tapai ko number chhaniyo Rs {a}
Bidesh ko lottery bata tapai ko cheque Rs {a} aako cha""",
        'de': """तपाईंको नम्बरले {co} लटरीमा रु {a} जित्यो
KBC लक्की ड्रमा तपाईंको सिमलाई २५ लाख पर्‍यो
वाट्सएप अवार्डमा तपाईंले रु {a} पाउनुभयो
हाम्रो चिट्ठामा तपाईंलाई {i} पर्‍यो
कोकाकोलाको अफरमा तपाईंको नम्बर छानियो रु {a}
विदेशको लटरीबाट तपाईंको चेक रु {a} आएको छ""",
    }),
    'parcel': ('pay link', {
        'en': """Your parcel is held at Tribhuvan airport customs
Gift parcel from London is stuck, contains gold and dollars
Nepal Post: delivery failed, address incomplete
Courier could not deliver your package, reschedule needed
A foreign friend sent you a box, customs is waiting
Your shipment will be returned {t} because of unpaid duty""",
        'ro': """Tapai ko parcel airport customs ma rokiyeko cha
London bata aako gift parcel ma sun ra dollar cha atkiyo
Nepal Post: delivery bhayena address milena
Courier le parcel dina sakena feri milaunu parcha
Bidesh ko sathi le box pathako cha bhansar le rokyo
Bhansar natireko le tapai ko saman {t} firta jancha""",
        'de': """तपाईंको पार्सल विमानस्थल भन्सारमा रोकिएको छ
लन्डनबाट आएको उपहार पार्सलमा सुन र डलर छ अड्कियो
नेपाल पोस्ट: डेलिभरी भएन ठेगाना मिलेन
कुरियरले पार्सल दिन सकेन फेरि मिलाउनुपर्छ
विदेशको साथीले बाकस पठाएको छ भन्सारले रोक्यो
भन्सार नतिरेकाले तपाईंको सामान {t} फिर्ता जान्छ""",
    }),
    'otp_call': ('otp', {
        'en': """This is {k} head office, your card has a problem
I am calling from {b}, we are updating your account
Bank officer here, somebody is taking money from your account
We sent you a wrong code by mistake
{b} support: your transaction is stuck
Sir this is {k}, to stop the debit we must check you""",
        'ro': """Ma {k} ko head office bata, tapai ko card ma samasya cha
Ma {b} bata boleko tapai ko account update gardai chu
Bank ko officer ho, kasaile tapai ko khata bata paisa jhikdai cha
Galti le tapai ko phone ma mero code gayo
{b} support bata, tapai ko paisa atkeko cha
Hajur ma {k} bata, paisa katna rokna check garnu parcha""",
        'de': """म {k} को मुख्य कार्यालयबाट, तपाईंको कार्डमा समस्या छ
म {b} बाट बोलेको तपाईंको खाता अपडेट गर्दैछु
बैंकको अफिसर हुँ, कसैले तपाईंको खाताबाट पैसा झिक्दैछ
गल्तीले तपाईंको फोनमा मेरो कोड गयो
{b} सपोर्टबाट, तपाईंको पैसा अड्किएको छ
हजुर म {k} बाट, पैसा कट्न रोक्न जाँच्नुपर्छ""",
    }),
    'remote': ('app', {
        'en': """Your phone has a virus, I am from Microsoft support
{b} technical team here, we will return your lost money
Your bank app needs a manual update by our staff
We will help you get the refund of Rs {a}
Internet company here, your line will be cut
To reverse the wrong payment our team needs your phone""",
        'ro': """Tapai ko phone ma virus cha ma Microsoft support bata
{b} technical team bata, harayeko paisa firta garidinchau
Bank app hamro staff le update garidinu parcha
Rs {a} refund dilauna maddat garchu
Internet company bata, tapai ko line katincha
Galat payment firta garna tapai ko phone chahincha""",
        'de': """तपाईंको फोनमा भाइरस छ म माइक्रोसफ्ट सपोर्टबाट
{b} प्राविधिक टोलीबाट, हराएको पैसा फिर्ता गरिदिन्छौं
बैंक एप हाम्रो कर्मचारीले अपडेट गरिदिनुपर्छ
रु {a} फिर्ता दिलाउन मद्दत गर्छु
इन्टरनेट कम्पनीबाट, तपाईंको लाइन काटिन्छ
गलत भुक्तानी फिर्ता गर्न तपाईंको फोन चाहिन्छ""",
    }),
    'sim_threat': ('otp link pay', {
        'en': """Your SIM will be blocked in 2 hours, NTA notice
Ncell: your number is not registered and will be closed {t}
Your SIM was used in a crime, police case started
Nepal Telecom will suspend your line {t}
Free 5G SIM upgrade is required or your number stops
Your number has illegal activity, legal action follows""",
        'ro': """Tapai ko SIM 2 ghanta ma block huncha NTA ko suchana
Ncell: tapai ko number darta chaina {t} banda huncha
Tapai ko SIM apradh ma prayog bhayo prahari ma case cha
NTC le tapai ko line {t} katcha
5G SIM upgrade nagare number banda huncha
Tapai ko number ma gair kanuni kaam bhayo karbahi huncha""",
        'de': """तपाईंको सिम २ घण्टामा ब्लक हुन्छ एनटीएको सूचना
एनसेल: तपाईंको नम्बर दर्ता छैन {t} बन्द हुन्छ
तपाईंको सिम अपराधमा प्रयोग भयो प्रहरीमा मुद्दा छ
नेपाल टेलिकमले तपाईंको लाइन {t} काट्छ
५जी सिम अपग्रेड नगरे नम्बर बन्द हुन्छ
तपाईंको नम्बरबाट गैरकानुनी काम भयो कारबाही हुन्छ""",
    }),
    'police': ('pay otp chat', {
        'en': """Cyber police here, a warrant is out in your name
Your son is in police custody, settle it quietly
You watched illegal videos, pay the fine or go to jail
Court notice: you will be arrested {t}
We have your private photos and will post them
Digital arrest: do not hang up and do not tell anyone""",
        'ro': """Cyber police bata, tapai ko naam ma warrant cha
Tapai ko chora thana ma cha chup chap milaunus
Tapai le galat video hernu bhayo jariwana natire jail
Adalat ko suchana: {t} tapai pakrau parnu huncha
Tapai ko private photo hami sanga cha viral garchau
Digital arrest ho phone nakatnus kasailai nabhannus""",
        'de': """साइबर प्रहरीबाट, तपाईंको नाममा वारेन्ट छ
तपाईंको छोरा थानामा छ चुपचाप मिलाउनुहोस्
तपाईंले गैरकानुनी भिडियो हेर्नुभयो जरिवाना नतिरे जेल
अदालतको सूचना: {t} तपाईं पक्राउ पर्नुहुन्छ
तपाईंको निजी फोटो हामीसँग छ भाइरल गर्छौं
डिजिटल अरेस्ट हो फोन नकाट्नुहोस् कसैलाई नभन्नुहोस्""",
    }),
    'loan': ('pay link otp', {
        'en': """Instant loan of Rs {a} approved without documents
Get Rs {a} loan in 5 minutes with only citizenship photo
Low interest loan for you, no guarantee needed
Your loan file of Rs {a} is ready to be released
Government youth loan Rs {a}, last date {t}
Bad credit no problem, loan up to Rs {a}""",
        'ro': """Kagaj bina Rs {a} loan pass bhayo
Nagarikta ko photo le 5 minute ma Rs {a} rin
Kam byaj ma rin dhito chahidaina
Tapai ko Rs {a} ko loan file tayar cha
Sarkari yuwa rin Rs {a} antim miti {t}
Jasto sukai lai rin Rs {a} samma""",
        'de': """कागज बिना रु {a} ऋण पास भयो
नागरिकताको फोटोले ५ मिनेटमा रु {a} ऋण
कम ब्याजमा ऋण धितो चाहिँदैन
तपाईंको रु {a} को ऋण फाइल तयार छ
सरकारी युवा ऋण रु {a} अन्तिम मिति {t}
जोसुकैलाई ऋण रु {a} सम्म""",
    }),
    'investment': ('pay chat link', {
        'en': """Invest Rs {a} and get double in 7 days
Our crypto bot gives 20 percent daily profit
Forex trading group with guaranteed returns
Put Rs {a} today, withdraw Rs {a} every week
Secret stock tips from {co}, zero risk
Earn passive income from our gold plan, profit is certain""",
        'ro': """Rs {a} lagani garnus 7 din ma dobbar
Hamro crypto bot le dinko 20 percent nafa dincha
Forex trading group ma nafa ko guarantee
Aaja Rs {a} halnus hapta pichhe Rs {a} jhiknus
{co} ko bhitri share tips risk chaina
Hamro sun ko plan bata basi basi nafa pakka""",
        'de': """रु {a} लगानी गर्नुहोस् ७ दिनमा दोब्बर
हाम्रो क्रिप्टो बटले दिनको २० प्रतिशत नाफा दिन्छ
फरेक्स ट्रेडिङ समूहमा नाफाको ग्यारेन्टी
आज रु {a} हाल्नुहोस् हप्तैपिच्छे रु {a} झिक्नुहोस्
{co} को भित्री सेयर टिप्स जोखिम छैन
हाम्रो सुनको योजनाबाट बसी बसी नाफा पक्का""",
    }),
    'account_block': ('link otp', {
        'en': """Your {b} account is suspended because KYC is missing
{k}: your mobile banking will be locked {t}
Unusual login on your {b}, account limited
Your ATM card expired, reactivate it today
Your Facebook page will be deleted for copyright
{b} KYC update is compulsory, otherwise balance is frozen""",
        'ro': """KYC nabhayeko le tapai ko {b} account rokiyo
{k}: tapai ko mobile banking {t} lock huncha
Tapai ko {b} ma arko thau bata login bhayo account limited
Tapai ko ATM card ko myad sakiyo aaja nai chalu garnus
Tapai ko Facebook page copyright le delete huncha
{b} KYC anivarya cha natra paisa freeze huncha""",
        'de': """KYC नभएकाले तपाईंको {b} खाता रोकियो
{k}: तपाईंको मोबाइल बैंकिङ {t} लक हुन्छ
तपाईंको {b} मा अर्को ठाउँबाट लगइन भयो खाता सीमित
तपाईंको एटीएम कार्डको म्याद सकियो आजै चालु गर्नुहोस्
तपाईंको फेसबुक पेज कपिराइटले मेटिन्छ
{b} केवाईसी अनिवार्य छ नत्र पैसा रोक्का हुन्छ""",
    }),
    'friend_money': ('pay otp', {
        'en': """Hi it is {n}, this is my new number, I had an accident
Mom my phone broke, I need money right now
{n} here, stuck abroad without a wallet, please help
Bro I am in hospital, do not call, just send
This is your uncle from Dubai, urgent problem
My account is locked, I will return it tomorrow, it is {n}
My id was hacked so I write from this number, it is {n}, help me fast
Your son had an accident and needs treatment now""",
        'ro': """Ma {n} ho naya number ho accident bhayo
Mummy mero phone bigriyo ahile paisa chahiyo
{n} ho bidesh ma phaseko chu maddat garnus
Dai ma hospital ma chu phone nagarnus khali pathaunus
Ma Dubai ko kaka ho thulo samasya paryo
Mero account lock bhayo bholi firta garchu {n} ho
Mero ID hack bhayo yo number bata lekheko {n} ho chito maddat gara
Tapai ko chhora ko accident bhayo upachar garna paisa chahiyo""",
        'de': """म {n} हो नयाँ नम्बर हो दुर्घटना भयो
मम्मी मेरो फोन बिग्रियो अहिले पैसा चाहियो
{n} हो विदेशमा फसेको छु मद्दत गर्नुहोस्
दाइ म अस्पतालमा छु फोन नगर्नुहोस् खाली पठाउनुहोस्
म दुबईको काका हो ठूलो समस्या पर्‍यो
मेरो खाता लक भयो भोलि फिर्ता गर्छु {n} हो
मेरो आईडी ह्याक भयो यो नम्बरबाट लेखेको {n} हो छिटो मद्दत गर
तपाईंको छोराको दुर्घटना भयो उपचार गर्न पैसा चाहियो""",
    }),
    'qr_trick': ('qr', {
        'en': """I want to buy your {i}, army officer posted far away
Your {b} refund of Rs {a} is ready
I sent you Rs {a} by mistake
Shop payment QR has a new name today
Rs {a} advance for the room, I will send it now
{b} merchant prize for your shop""",
        'ro': """Tapai ko {i} kinchu ma army ma chu tadha
Tapai ko {b} refund Rs {a} tayar cha
Galti le tapai lai Rs {a} pathaye
Pasal ko payment QR ma aaja naya naam cha
Kotha ko advance Rs {a} ahile pathauchu
{b} merchant prize tapai ko pasal lai""",
        'de': """तपाईंको {i} किन्छु म सेनामा छु टाढा
तपाईंको {b} फिर्ता रु {a} तयार छ
गल्तीले तपाईंलाई रु {a} पठाएँ
पसलको भुक्तानी QR मा आज नयाँ नाम छ
कोठाको पेश्की रु {a} अहिले पठाउँछु
{b} मर्चेन्ट पुरस्कार तपाईंको पसललाई""",
    }),
}
