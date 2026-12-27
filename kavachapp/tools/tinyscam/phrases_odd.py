"""Not clearly a scam, but worth a second look: a stranger with a link, a vague offer, pressure without a reason."""

TAILS = {
    'en': ["", "Reply soon", "See {q}", "Limited time", "Do not miss it", "Text me on {p}", "Ask inbox for price"],
    'ro': ["", "Chito reply garnus", "{q} hernus", "Thorai samaya cha", "Nachhutaunus", "{p} ma message garnus", "Inbox ma sodhnus"],
    'de': ["", "छिटो जवाफ दिनुहोस्", "{q} हेर्नुहोस्", "थोरै समय छ", "नछुटाउनुहोस्", "{p} मा सन्देश गर्नुहोस्", "इनबक्समा सोध्नुहोस्"],
}

HOOKS = {
    'bare_link': {
        'en': """Look what I found about you {q}
Is this you in the video {q}
Check this out {q}
Someone tagged you here {q}
Open this when you are free {q}
You have one new message {q}""",
        'ro': """Yo hera ta timro barema {q}
Yo video ma timi ho {q}
Yo hera na {q}
Kasaile timi lai yaha tag garyo {q}
Fursad ma yo khola {q}
Euta naya message cha {q}""",
        'de': """यो हेर त तिम्रो बारेमा {q}
यो भिडियोमा तिमी हो {q}
यो हेर न {q}
कसैले तिमीलाई यहाँ ट्याग गर्‍यो {q}
फुर्सदमा यो खोल {q}
एउटा नयाँ सन्देश छ {q}""",
    },
    'vague_offer': {
        'en': """Big discount on {i}, only today, message us
Want extra income, ask me how
Special offer for our old customers, call back quickly
Good news about your application, call this number {p}
We have a business idea for you
Cheap {i} from India, order in inbox""",
        'ro': """{i} ma thulo chhut aaja matra message garnus
Thap kamai chahincha bhane malai sodhnus
Purano customer lai special offer chito call garnus
Tapai ko nibedan ko khusi khabar cha {p} ma call garnus
Tapai lai euta business idea cha
India bata sasto {i} inbox ma order garnus""",
        'de': """{i} मा ठूलो छुट आज मात्र सन्देश गर्नुहोस्
थप कमाइ चाहिन्छ भने मलाई सोध्नुहोस्
पुराना ग्राहकलाई विशेष अफर छिटो फोन गर्नुहोस्
तपाईंको निवेदनको खुसी खबर छ {p} मा फोन गर्नुहोस्
तपाईंलाई एउटा व्यापारको विचार छ
भारतबाट सस्तो {i} इनबक्समा अर्डर गर्नुहोस्""",
    },
    'stranger_hello': {
        'en': """Hello, I got your number from a friend, can we talk
Hi dear, I saw your photo and I like you
Are you {n}, I have something important for you
Wrong number sorry, but you seem nice, where are you from
Good morning, do you have five minutes for a survey
It is me, do you not remember my voice""",
        'ro': """Namaste sathi bata tapai ko number paye kura garna milcha
Hi dear tapai ko photo dekhera man paryo
Tapai {n} ho euta jaruri kura thiyo
Sorry galat number tara tapai ramro lagyo kata ho ghar
Namaste euta survey ko lagi 5 minute milcha
Ma ho ni chinnu bhayena mero awaj""",
        'de': """नमस्ते साथीबाट तपाईंको नम्बर पाएँ कुरा गर्न मिल्छ
हाई डियर तपाईंको फोटो देखेर मन पर्‍यो
तपाईं {n} हो एउटा जरुरी कुरा थियो
माफ गर्नुहोस् गलत नम्बर तर तपाईं राम्रो लाग्यो कता हो घर
नमस्ते एउटा सर्वेक्षणका लागि ५ मिनेट मिल्छ
म हो नि चिन्नुभएन मेरो आवाज""",
    },
    'pressure': {
        'en': """Your document is pending, act before {t}
Final reminder, respond today
Important notice for your account, read now
Your subscription ends {t}, renew it
Call this number immediately {p}
Your request will be cancelled {t}""",
        'ro': """Tapai ko kagaj baki cha {t} bhanda agadi garnus
Antim suchana aaja nai jawaf dinus
Tapai ko account ko jaruri suchana ahile padhnus
Tapai ko subscription {t} sakincha renew garnus
Yo number ma turunta call garnus {p}
Tapai ko request {t} cancel huncha""",
        'de': """तपाईंको कागजात बाँकी छ {t} अघि गर्नुहोस्
अन्तिम सूचना आजै जवाफ दिनुहोस्
तपाईंको खाताको जरुरी सूचना अहिले पढ्नुहोस्
तपाईंको सदस्यता {t} सकिन्छ नवीकरण गर्नुहोस्
यो नम्बरमा तुरुन्त फोन गर्नुहोस् {p}
तपाईंको अनुरोध {t} रद्द हुन्छ""",
    },
    'survey_group': {
        'en': """Join our earning group for students
Vote for my sister in this contest {q}
Fill the survey and get a surprise {q}
Forward this to 10 people for good luck and data
Free recharge trick, share it with your friends
Try your luck, spin the wheel {q}""",
        'ro': """Bidyarthi ko lagi kamaune group ma aaunus
Mero bahini lai yo contest ma vote garnus {q}
Survey bharnus ani surprise paunus {q}
10 jana lai forward garnus free data aaucha
Free recharge ko trick sathi lai share garnus
Bhagya ajmaunus wheel ghumaunus {q}""",
        'de': """विद्यार्थीका लागि कमाउने समूहमा आउनुहोस्
मेरी बहिनीलाई यो प्रतियोगितामा भोट दिनुहोस् {q}
सर्वेक्षण भर्नुहोस् अनि सरप्राइज पाउनुहोस् {q}
१० जनालाई फर्वार्ड गर्नुहोस् फ्री डाटा आउँछ
फ्री रिचार्जको ट्रिक साथीलाई सेयर गर्नुहोस्
भाग्य अजमाउनुहोस् पाङ्ग्रा घुमाउनुहोस् {q}""",
    },
    'personal_ask': {
        'en': """Can you help me with a small thing, it is private
I need a favour, are you alone
Please add me on Telegram, I changed my phone
Send me your full name and address for the list
What is the name of your bank
Can I use your account to receive some money""",
        'ro': """Euta sano kura ma maddat garnus na private ho
Euta kaam thiyo ekalai hunu huncha
Telegram ma add garnus na phone feriyo
List ko lagi pura naam ra thegana pathaunus
Tapai ko bank kun ho
Tapai ko account ma ali paisa magauna milcha""",
        'de': """एउटा सानो कुरामा मद्दत गर्नुहोस् न गोप्य हो
एउटा काम थियो एक्लै हुनुहुन्छ
टेलिग्राममा एड गर्नुहोस् न फोन फेरियो
सूचीका लागि पूरा नाम र ठेगाना पठाउनुहोस्
तपाईंको बैंक कुन हो
तपाईंको खातामा अलि पैसा मगाउन मिल्छ""",
    },
    'cheap_deal': {
        'en': """Selling {i} half price because I am leaving Nepal
Room for rent in Baneshwor, very cheap, advance booking only
Ticket for the concert, two left, pay to hold
Land in Chitwan at old price, decide {t}
Second hand {i} like new, no bill
Exam answers available, ask privately""",
        'ro': """Bidesh jana lageko {i} aadha mulya ma
Baneshwor ma sasto kotha advance booking matra
Concert ko ticket dui wata baki tirera rakhnus
Chitwan ma jagga purano mulya {t} samma
Second hand {i} naya jasto bill chaina
Exam ko uttar cha private ma sodhnus""",
        'de': """विदेश जान लागेको {i} आधा मूल्यमा
बानेश्वरमा सस्तो कोठा पेश्की बुकिङ मात्र
कन्सर्टको टिकट दुईवटा बाँकी तिरेर राख्नुहोस्
चितवनमा जग्गा पुरानो मूल्य {t} सम्म
सेकेन्ड ह्यान्ड {i} नयाँ जस्तो बिल छैन
परीक्षाको उत्तर छ निजीमा सोध्नुहोस्""",
    },
}
