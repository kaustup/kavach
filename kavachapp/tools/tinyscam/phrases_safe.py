"""Honest sentences, written by hand for this project. Most use the same words a scam does, so the model has to learn more than words."""

TAILS = {
    'en': ["Thank you", "Never share your OTP or PIN with anyone", "Please check in the official app", "Have a good day", "For help visit our branch", "We never ask for your password", "Details are at {o}", ""],
    'ro': ["Dhanyabad", "OTP ra PIN kasailai nadinus", "Official app ma hernus", "Subha din", "Maddat lai hamro branch ma aaunus", "Hami kahile password magdainau", "Thap jankari {o}", ""],
    'de': ["धन्यवाद", "OTP र पिन कसैलाई नदिनुहोस्", "आधिकारिक एपमा हेर्नुहोस्", "शुभ दिन", "सहयोगका लागि शाखामा आउनुहोस्", "हामी कहिल्यै पासवर्ड माग्दैनौं", "थप जानकारी {o}", ""],
}

HOOKS = {
    'otp_notice': {
        'en': """Your {b} OTP is **** and is valid for 5 minutes
**** is your verification code for {b}, do not share it
Use **** to log in to {k} mobile banking
{b}: code **** for payment of Rs {a}, if this was not you call us
Your WhatsApp code is ****, do not give it to anybody
OTP **** for your Daraz order, valid 10 minutes
Google: **** is your security code
Dear customer, **** is the one time password for Rs {a} at {co}""",
        'ro': """Tapai ko {b} OTP **** ho 5 minute samma matra
**** {b} ko verification code ho kasailai nabhannus
{k} mobile banking login ko code ****
{b}: Rs {a} payment ko code **** tapai le garnu bhaeko haina bhane call garnus
WhatsApp code **** ho arulai nadinus
Daraz order ko OTP **** 10 minute samma
Yo code **** gopya rakhnus
Rs {a} ko karobar ko lagi OTP ****""",
        'de': """तपाईंको {b} ओटीपी **** हो ५ मिनेटसम्म मात्र
**** {b} को प्रमाणीकरण कोड हो कसैलाई नभन्नुहोस्
{k} मोबाइल बैंकिङ लगइनको कोड ****
{b}: रु {a} भुक्तानीको कोड **** तपाईंले गरेको होइन भने फोन गर्नुहोस्
वाट्सएप कोड **** हो अरूलाई नदिनुहोस्
दराज अर्डरको ओटीपी **** १० मिनेटसम्म
यो कोड **** गोप्य राख्नुहोस्
रु {a} को कारोबारका लागि ओटीपी ****""",
    },
    'bank_notice': {
        'en': """Rs {a} was deposited in your {k} account
Your account was debited by Rs {a} on {d}, remaining balance Rs {a}
{k} statement for Mangsir is ready in the app
{b}: you sent Rs {a} to {n}
{b}: you received Rs {a} from {n}
{k} branches are closed on {d} for the public holiday
Your new ATM card is ready, collect it from {k} with your citizenship
{k} will upgrade its system on {d} night, service may stop for an hour
Your fixed deposit at {k} matures on {d}""",
        'ro': """Tapai ko {k} khata ma Rs {a} jamma bhayo
{d} ma tapai ko khata bata Rs {a} kattiyo baki Rs {a}
Mangsir ko statement {k} ko app ma cha
{b}: tapai le {n} lai Rs {a} pathaunu bhayo
{b}: {n} bata Rs {a} prapta bhayo
Sarbajanik bida le {d} ma {k} banda rahancha
Naya ATM card tayar bhayo nagarikta liyera {k} ma aaunus
{d} rati {k} ko system upgrade huncha ek ghanta sewa rokincha
{k} ko muddati khata {d} ma pakdai cha""",
        'de': """तपाईंको {k} खातामा रु {a} जम्मा भयो
{d} मा तपाईंको खाताबाट रु {a} कट्टा भयो बाँकी रु {a}
मंसिरको स्टेटमेन्ट {k} को एपमा छ
{b}: तपाईंले {n} लाई रु {a} पठाउनुभयो
{b}: {n} बाट रु {a} प्राप्त भयो
सार्वजनिक बिदाले {d} मा {k} बन्द रहन्छ
नयाँ एटीएम कार्ड तयार भयो नागरिकता लिएर {k} मा आउनुहोस्
{d} राति {k} को प्रणाली अपग्रेड हुन्छ एक घण्टा सेवा रोकिन्छ
{k} को मुद्दती खाता {d} मा पाक्दैछ""",
    },
    'delivery': {
        'en': """Your Daraz order has been shipped and will arrive on {d}
Rider {n} is on the way with your order
Your parcel was delivered, thank you for shopping
Daraz: pay Rs {a} cash when the package arrives
Pathao food: your momo will reach in 20 minutes
Your order of {i} is packed, track it in the app
Courier: we are at your gate, please come down
Refund of Rs {a} for your returned {i} was sent to your wallet""",
        'ro': """Tapai ko Daraz order pathaiyo {d} ma aaipugcha
Rider {n} tapai ko saman liyera aaudai cha
Tapai ko parcel deliver bhayo kinmel lai dhanyabad
Daraz: saman aaepachi Rs {a} cash tirnus
Pathao food: momo 20 minute ma aaipugcha
{i} ko order pack bhayo app ma track garnus
Courier ho dai gate ma chu tala aaunus na
Firta gareko {i} ko Rs {a} tapai ko wallet ma aayo""",
        'de': """तपाईंको दराज अर्डर पठाइयो {d} मा आइपुग्छ
राइडर {n} तपाईंको सामान लिएर आउँदैछ
तपाईंको पार्सल डेलिभर भयो किनमेलका लागि धन्यवाद
दराज: सामान आएपछि रु {a} नगद तिर्नुहोस्
पठाओ फुड: मोमो २० मिनेटमा आइपुग्छ
{i} को अर्डर प्याक भयो एपमा ट्र्याक गर्नुहोस्
कुरियर हो दाइ गेटमा छु तल आउनुहोस् न
फिर्ता गरेको {i} को रु {a} तपाईंको वालेटमा आयो""",
    },
    'family_money': {
        'en': """I sent Rs {a} for your college fee, check eSewa
Mom please send Rs {a} for lunch when you are free
Can you pay the electricity bill today, I will give you cash at home
{n} paid back the Rs {a} from last week
Dad transferred the rent, it is Rs {a} this month
Bring Rs {a} for the picnic on {d}
Did you get the money I sent yesterday
We split the dinner, your part is Rs {a}""",
        'ro': """College fee ko Rs {a} pathaidiye eSewa hera
Aama khaja ko lagi Rs {a} pathaidinu na bhyayepachi
Aaja batti ko bill tirdeu na ghar ma cash dinchu
{n} le asti ko Rs {a} firta garyo
Buwa le ghar bhada halnu bhayo yo mahina Rs {a}
{d} ko picnic lai Rs {a} liyera aau
Hijo pathako paisa aayo ki aayena
Hijo ko khana ko tero bhag Rs {a} bhayo""",
        'de': """कलेज शुल्कको रु {a} पठाइदिएँ इसेवा हेर
आमा खाजाका लागि रु {a} पठाइदिनु न फुर्सद भएपछि
आज बत्तीको बिल तिरिदेऊ न घरमा नगद दिन्छु
{n} ले अस्तिको रु {a} फिर्ता गर्‍यो
बुबाले घरभाडा हाल्नुभयो यो महिना रु {a}
{d} को पिकनिकलाई रु {a} लिएर आऊ
हिजो पठाएको पैसा आयो कि आएन
हिजोको खानाको तेरो भाग रु {a} भयो""",
    },
    'chat': {
        'en': """Are you coming to class tomorrow, sir will take attendance
Happy birthday {n}, party at six
Call me when you reach home
The match starts at 7, come to my place
I watched that video you sent, so funny
Can you share the notes from yesterday
Traffic at Koteshwor is terrible, I will be late
We won the futsal match 5 to 3
Look at this photo from Pokhara""",
        'ro': """Bholi class aaune ho sir le attendance linchan
Janma din ko subhakamana {n} chha baje party cha
Ghar pugera phone gara hai
7 baje match cha mero ma aau
Timi le pathako video hasna sakinna
Hijo ko notes pathau na sathi
Koteshwor ma jam cha ma dhilo aauchu
Futsal ma 5 3 le jityau hami le
Pokhara ko photo hera kasto ramro""",
        'de': """भोलि कक्षामा आउने हो सरले हाजिरी लिनुहुन्छ
जन्मदिनको शुभकामना {n} छ बजे पार्टी छ
घर पुगेर फोन गर है
७ बजे खेल छ मेरोमा आऊ
तिमीले पठाएको भिडियो रमाइलो थियो
हिजोको नोट पठाऊ न साथी
कोटेश्वरमा जाम छ म ढिलो आउँछु
फुटसलमा ५-३ ले जित्यौं हामीले
पोखराको फोटो हेर कस्तो राम्रो""",
    },
    'shop_qr': {
        'en': """Payment QR of {n}, Rs {a}
Sir here is my Fonepay QR for the {i}
You can pay the shop by QR or cash, both are fine
Payment of Rs {a} to {co} was successful
Please send the screenshot after you pay for the {i}
The new shop QR has the same name {co}, check it before paying""",
        'ro': """{n} ko payment QR Rs {a}
Sir {i} ko lagi mero Fonepay QR yo ho
Pasal ma QR wa cash je le ni tirda huncha
{co} lai Rs {a} ko payment safal bhayo
{i} ko paisa tirepachi screenshot pathaidinus
Pasal ko naya QR ma naam uhi {co} cha hera matra tirnus""",
        'de': """{n} को भुक्तानी QR रु {a}
सर {i} का लागि मेरो फोनपे QR यो हो
पसलमा QR वा नगद जे ले पनि तिर्दा हुन्छ
{co} लाई रु {a} को भुक्तानी सफल भयो
{i} को पैसा तिरेपछि स्क्रिनसट पठाइदिनुहोस्
पसलको नयाँ QR मा नाम उही {co} छ हेरेर मात्र तिर्नुहोस्""",
    },
    'honest_job': {
        'en': """{co} is hiring an accountant, send your CV to the office, no fee
Interview for the teacher position is on {d} at 11
Your job application was received, we will contact you
Vacancy: receptionist at a hotel in Thamel, walk in with your CV
Salary for Poush was paid today, Rs {a}
Lok Sewa published the exam centre list""",
        'ro': """{co} ma accountant chahiyo CV office ma pathaunus shulka lagdaina
Shikshak ko interview {d} ma 11 baje cha
Tapai ko job application aayo hami samparka garchau
Thamel ko hotel ma receptionist chahiyo CV liyera aaunus
Poush ko talab aaja aayo Rs {a}
Lok Sewa le exam center nikalyo""",
        'de': """{co} मा लेखापाल चाहियो सीभी कार्यालयमा पठाउनुहोस् शुल्क लाग्दैन
शिक्षकको अन्तर्वार्ता {d} मा ११ बजे छ
तपाईंको जागिरको आवेदन आयो हामी सम्पर्क गर्छौं
ठमेलको होटलमा रिसेप्सनिस्ट चाहियो सीभी लिएर आउनुहोस्
पुसको तलब आज आयो रु {a}
लोक सेवाले परीक्षा केन्द्र निकाल्यो""",
    },
    'honest_ipo': {
        'en': """{co} IPO opens on {d}, apply through MeroShare
IPO result of {co} is published, see it on the CDSC site
You applied for 10 units of {co} IPO
{co} IPO closed, it was oversubscribed 20 times
Dividend of {co} was sent to your bank account
SEBON approved the IPO of {co}""",
        'ro': """{co} ko IPO {d} dekhi khulcha MeroShare bata apply garnus
{co} ko IPO result aayo CDSC ko site ma hernus
Tapai le {co} IPO ma 10 kitta apply garnu bhayo
{co} IPO banda bhayo 20 guna badhi aawedan paryo
{co} ko labhansha tapai ko bank khata ma pathaiyo
SEBON le {co} ko IPO lai anumati diyo""",
        'de': """{co} को आईपीओ {d} देखि खुल्छ मेरोसेयरबाट आवेदन दिनुहोस्
{co} को आईपीओ नतिजा आयो सीडीएससीको साइटमा हेर्नुहोस्
तपाईंले {co} आईपीओमा १० कित्ता आवेदन दिनुभयो
{co} आईपीओ बन्द भयो २० गुणा बढी आवेदन पर्‍यो
{co} को लाभांश तपाईंको बैंक खातामा पठाइयो
सेबोनले {co} को आईपीओलाई अनुमति दियो""",
    },
    'telecom': {
        'en': """Ncell: 1 GB data pack activated, valid until {d}
Your Nepal Telecom balance is Rs {a}, recharge soon
Your internet bill of Rs {a} is due on {d}, pay from any wallet
WorldLink: maintenance in your area tonight
Ncell: dial *17123# to see your packs
Your SIM was registered successfully, thank you""",
        'ro': """Ncell: 1 GB data pack chalu bhayo {d} samma
NTC balance Rs {a} cha recharge garnus
Internet ko bill Rs {a} {d} samma tirnus jun sukai wallet bata
WorldLink: aaja rati tapai ko area ma marmat huncha
Ncell: pack herna *17123# dial garnus
Tapai ko SIM darta bhayo dhanyabad""",
        'de': """एनसेल: १ जीबी डाटा प्याक चालु भयो {d} सम्म
नेपाल टेलिकम ब्यालेन्स रु {a} छ रिचार्ज गर्नुहोस्
इन्टरनेटको बिल रु {a} {d} सम्म तिर्नुहोस् जुनसुकै वालेटबाट
वर्ल्डलिंक: आज राति तपाईंको क्षेत्रमा मर्मत हुन्छ
एनसेल: प्याक हेर्न *१७१२३# डायल गर्नुहोस्
तपाईंको सिम दर्ता भयो धन्यवाद""",
    },
    'warning': {
        'en': """Beware of fake {b} rewards, we do not run lotteries
Cyber Bureau: never tell your OTP to a caller, even if he says he is from the bank
Do not click links that promise free money
{k} will never ask for your PIN by phone
Scammers say your parcel is stuck, do not pay them
If somebody asks you to install AnyDesk, hang up""",
        'ro': """Nakkali {b} reward bata bachnus hami chittha chaldainau
Cyber Bureau: bank bata bhane pani OTP phone ma nabhannus
Free paisa dine link nathichnus
{k} le phone ma PIN kahile magdaina
Thag le parcel atkiyo bhancha paisa nadinus
AnyDesk halna lagaye phone katnus""",
        'de': """नक्कली {b} पुरस्कारबाट बच्नुहोस् हामी चिट्ठा चलाउँदैनौं
साइबर ब्युरो: बैंकबाट भने पनि ओटीपी फोनमा नभन्नुहोस्
सित्तैमा पैसा दिने लिंक नथिच्नुहोस्
{k} ले फोनमा पिन कहिल्यै माग्दैन
ठगले पार्सल अड्कियो भन्छ पैसा नदिनुहोस्
AnyDesk हाल्न लगाए फोन काट्नुहोस्""",
    },
    'public': {
        'en': """School is closed on {d} because of the festival
Electricity will be off from 10 to 2 on {d}
Your appointment with the doctor is on {d} at 9
The lab report is ready, collect it from the hospital
Prime minister met the committee today, reports Onlinekhabar
Weather: rain is expected in Itahari on {d}
Your bus ticket to Pokhara is confirmed, seat B 4
Hackathon registration is confirmed, reach the venue at 9""",
        'ro': """Chad le {d} ma school banda huncha
{d} ma 10 dekhi 2 samma batti jancha
Doctor sanga {d} ma 9 baje samaya cha
Lab report tayar bhayo hospital bata linus
Aaja pradhan mantri le samiti sanga kura gare Onlinekhabar
Mausam: {d} ma Itahari ma pani parna sakcha
Pokhara ko bus ticket pakka bhayo seat B 4
Hackathon ko darta bhayo 9 baje aaipugnus""",
        'de': """चाडले {d} मा विद्यालय बन्द हुन्छ
{d} मा १० देखि २ सम्म बत्ती जान्छ
डाक्टरसँग {d} मा ९ बजे समय छ
प्रयोगशालाको रिपोर्ट तयार भयो अस्पतालबाट लिनुहोस्
आज प्रधानमन्त्रीले समितिसँग कुरा गरे अनलाइनखबर
मौसम: {d} मा इटहरीमा पानी पर्न सक्छ
पोखराको बस टिकट पक्का भयो सिट बी ४
ह्याकाथनको दर्ता भयो ९ बजे आइपुग्नुहोस्""",
    },
    'official_link': {
        'en': """{b} help page: {o}
Pay your bill on {o}
Read our privacy policy at {o}
New season sale on Daraz {o}
Watch the full video {o}
Join the video call {o}""",
        'ro': """{b} ko help page {o}
Bill {o} bata tirna sakincha
Hamro niyam {o} ma padhnus
Daraz ma naya sale {o}
Video yaha hera {o}
Meeting ko link {o}""",
        'de': """{b} को सहयोग पेज {o}
बिल {o} बाट तिर्न सकिन्छ
हाम्रो नियम {o} मा पढ्नुहोस्
दराजमा नयाँ सेल {o}
भिडियो यहाँ हेर {o}
बैठकको लिंक {o}""",
    },
    'good_news': {
        'en': """Congratulations on your new job {n}, we are proud of you
Our school won the district football final
{n} got the first prize in the science exhibition
You passed the driving trial, collect the licence next month
Congratulations {n} and family on the new baby
The team was selected for the final round, well done everyone
Your college entrance result is out, you are in the merit list
{co} received the best employer award this year""",
        'ro': """Naya jagir ko badhai cha {n}, treat kahile
Hamro school le jilla football final jityo
Science exhibition ma {n} le pahilo purskar payo
Driving trial pass bhayo licence arko mahina linu
{n} lai chhora bhayeko ma badhai cha
Hamro team final round ma chhaniyo sabai lai badhai
Entrance ko result aayo tero naam merit list ma cha
{co} le yo barsa ramro company ko award payo""",
        'de': """नयाँ जागिरको बधाई छ {n} पार्टी कहिले
हाम्रो विद्यालयले जिल्ला फुटबल फाइनल जित्यो
विज्ञान प्रदर्शनीमा {n} ले पहिलो पुरस्कार पायो
सवारी परीक्षा पास भयो लाइसेन्स अर्को महिना लिनु
{n} लाई छोरा भएकोमा बधाई छ
हाम्रो टोली अन्तिम चरणमा छानियो सबैलाई बधाई
प्रवेश परीक्षाको नतिजा आयो तिम्रो नाम सूचीमा छ
{co} ले यो वर्ष राम्रो कम्पनीको पुरस्कार पायो""",
    },
    'news': {
        'en': """Police arrested five people for running a lottery scam in Biratnagar
A man lost Rs {a} after telling his OTP to a caller, police said
The bank asked customers to stay alert about fake messages
Cyber Bureau received many complaints about online loan apps this month
Court fined the company Rs {a} for tax fraud
Experts say callers often pretend to be from the telecom office
Nepal won the cricket match by four wickets
The government raised the price of petrol from tonight""",
        'ro': """Biratnagar ma lottery thagi garne paanch jana pakrau
OTP bhaneko le ek jana ko Rs {a} gayo prahari le bhanyo
Bank le nakkali message bata satarka rahana bhaneko cha
Cyber Bureau ma online loan app ko ujuri badheko cha
Adalat le company lai Rs {a} jariwana garyo kar chhali ma
Phone garera telecom ko manche ho bhanera thagne badheka chan
Nepal le cricket ma chaar wicket le jityo
Sarkar le aaja rati dekhi petrol ko mulya badhayo""",
        'de': """विराटनगरमा लटरी ठगी गर्ने पाँच जना पक्राउ
ओटीपी भनेपछि एक जनाको रु {a} गयो प्रहरीले भन्यो
बैंकले नक्कली सन्देशबाट सतर्क रहन भनेको छ
साइबर ब्युरोमा अनलाइन ऋण एपको उजुरी बढेको छ
अदालतले कम्पनीलाई कर छलीमा रु {a} जरिवाना गर्‍यो
टेलिकमको मान्छे हुँ भनेर फोनबाट ठग्ने बढेका छन्
नेपालले क्रिकेटमा चार विकेटले जित्यो
सरकारले आज रातिदेखि पेट्रोलको मूल्य बढायो""",
    },
    'work_talk': {
        'en': """Please send the invoice to accounts before lunch
The client wants the logo a bit bigger, can you fix it today
Judges will visit our table after lunch, keep the laptop charged
Push your code to the repo, I will test the login page
We need two designers for a month, office is in Patan, salary after interview
The printer is out of paper again
Submit the project report at the department by Friday
Meeting moved to 3, bring the numbers for last month""",
        'ro': """Khaja agadi accounts lai invoice pathaunu hola
Client le logo ali thulo garna bhanyo aaja milaidinu na
Khaja pachi judge haru aaunchan laptop charge garera rakha
Code repo ma push gara ma login page test garchu
Ek mahina lai dui jana designer chahiyo office Patan ma talab interview pachi
Printer ma feri kagaj sakiyo
Project report Sukrabar samma department ma bujhaunu
Meeting 3 baje saryo last mahina ko hisab liyera aaunu""",
        'de': """खाजाअघि लेखा शाखामा बिल पठाउनु होला
ग्राहकले लोगो अलि ठूलो गर्न भन्यो आज मिलाइदिनु न
खाजापछि निर्णायक आउँछन् ल्यापटप चार्ज गरेर राख
कोड पठाऊ म लगइन पेज जाँच्छु
एक महिनाका लागि दुई जना डिजाइनर चाहियो कार्यालय पाटनमा तलब अन्तर्वार्तापछि
प्रिन्टरमा फेरि कागज सकियो
परियोजना प्रतिवेदन शुक्रबारसम्म विभागमा बुझाउनु
बैठक ३ बजे सर्‍यो गत महिनाको हिसाब लिएर आउनु""",
    },
    'home_talk': {
        'en': """Bring vegetables and two litres of milk on the way
The gas cylinder is finished, call the shop
Movie tickets are booked, seats F 7 and F 8, show the QR at the hall
Come to the wedding on {d}, no gift needed
I have fever, please tell sir I am absent
Grandmother asked about you, visit her this week
The puja starts at eight, wear something warm
My phone is at 2 percent, talk later""",
        'ro': """Aauda tarkari ra dui litre dudh lyau
Gas sakiyo pasal ma phone gara
Hall ko ticket kateko cha seat F 7 F 8 QR dekhaye pugcha
{d} ma bihe cha aaunu parcha gift lyaunu pardaina
Malai jwaro aayo sir lai aaja aaudaina bhandinu
Hajuraama le timi lai sodhnu bhako thiyo yo hapta bhetna jau
Puja aath baje suru huncha tato luga lagau
Mero phone 2 percent matra cha pachi kura garau""",
        'de': """आउँदा तरकारी र दुई लिटर दूध ल्याऊ
ग्यास सकियो पसलमा फोन गर
हलको टिकट काटेको छ सिट F ७ F ८ QR देखाए पुग्छ
{d} मा बिहे छ आउनुपर्छ उपहार ल्याउनु पर्दैन
मलाई ज्वरो आयो सरलाई आज आउँदैन भनिदिनु
हजुरआमाले तिमीलाई सोध्नुभएको थियो यो हप्ता भेट्न जाऊ
पूजा आठ बजे सुरु हुन्छ तातो लुगा लगाऊ
मेरो फोन २ प्रतिशत मात्र छ पछि कुरा गरौं""",
    },
    'services': {
        'en': """Dial *123# to check your balance
You used 90 percent of your data, buy a pack any time in the app
Your ride has started, driver {n}, white car
Loan instalment of Rs {a} will be deducted on {d}, keep enough balance
Your passport is ready, collect it from the district office
Water supply comes on {d} morning in your area
Your insurance premium receipt of Rs {a} is attached
Room service: your booking for two nights is confirmed, pay at the hotel""",
        'ro': """Balance herna *123# dial garnus
Tapai ko data 90 percent sakiyo app bata pack linu hola
Ride suru bhayo driver {n} seto gadi
Loan ko kista Rs {a} {d} ma kattincha khata ma paisa rakhnus
Passport tayar bhayo jilla karyalaya bata linus
Tapai ko tole ma {d} bihana pani aaucha
Bima ko premium Rs {a} ko rasid pathaeko chu
Hotel ma dui rat ko booking pakka bhayo paisa hotel mai tirda huncha""",
        'de': """ब्यालेन्स हेर्न *१२३# डायल गर्नुहोस्
तपाईंको डाटा ९० प्रतिशत सकियो एपबाट प्याक लिनुहोला
यात्रा सुरु भयो चालक {n} सेतो गाडी
ऋणको किस्ता रु {a} {d} मा कट्टा हुन्छ खातामा पैसा राख्नुहोला
राहदानी तयार भयो जिल्ला कार्यालयबाट लिनुहोस्
तपाईंको टोलमा {d} बिहान पानी आउँछ
बीमाको प्रिमियम रु {a} को रसिद पठाएको छु
होटलमा दुई रातको बुकिङ पक्का भयो पैसा होटलमै तिर्दा हुन्छ""",
    },
}
