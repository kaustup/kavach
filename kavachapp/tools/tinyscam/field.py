"""Messages written freely, not from the phrase lists, as people really type them. Never used to train or tune.
The first set was looked at after the first training run and showed that honest talk was missing from the data. FINAL was
written after that and only measured at the end."""
SAFE = """en|Hey, reached Kathmandu safely. Flight was delayed by two hours but all good. Will call at night.
en|Dear student, the last date to submit the internal assessment is Friday. Submit it at the department office.
en|Your eSewa transaction of Rs 1,250 to Bhatbhateni Supermarket was successful. Txn 0A8XX21.
en|NIC ASIA: Rs 25,000.00 withdrawn from ATM at New Road on 12 Poush. Not you? Call 01-5970101.
en|Bro did you finish the backend? Judges come at 11, we still need the slides and the demo phone charged.
en|Reminder: your dentist appointment is tomorrow at 10:30 am. Reply C to cancel.
en|Khalti: 482913 is your login code. Khalti staff will never call you to ask for this code.
en|The rent for Poush is 18000 like before. You can transfer it or give me cash on Saturday.
en|Daraz: Your package DEX-00912 is out for delivery. Keep Rs 1,499 ready for cash on delivery.
en|We are hiring a flutter developer at our Lalitpur office. Send your CV and portfolio to the HR email on our website. No agency please.
en|Mom I will be late, bus broke down near Mugling. Dont wait for dinner
en|Ncell: You have used 80% of your data pack. Dial *17123# for new packs.
en|Good news! The scholarship results are out on the university notice board. Congratulations to everyone selected.
en|Please find the meeting notes at https://docs.google.com/document/d/abc and add your points before Monday.
en|Police have warned the public about callers who pretend to be bank staff and ask for OTPs.
en|Your electricity bill for Mangsir is Rs 2,340. Pay before the 25th to get the 2 percent rebate.
ro|Dai bholi 7 baje futsal cha hai, jutta liyera aaunu, paisa pachi hisab garaula
ro|Aama le bhannu bhako chamal lyau re pasal bata, 25 kg ko bora. Paisa QR gari de na ma sanga cash chaina
ro|Hajur ko loan ko kista bholi kattincha khata ma paisa rakhnu hola - Kumari Bank
ro|Oi exam ko routine aayo, physics 14 gate, note cha bhane pathau na yaar
ro|Mero birthday ma sabai jana aaunu parcha, thau Thamel, time 6 baje. Gift chahidaina
ro|Tapai ko order ready cha, pasal ma aayera lina saknu huncha. Bill Rs 850
ro|Kasto cha didi? Bacha haru lai jado bho hola ni, tato luga lagaidinu
ro|Gadi ko bluebook renew garna yatayat office janu parcha, kagaj sabai liyera aaunu
ro|eSewa bata Rs 500 aayo, dhanyabad sathi. Baki 200 paile diye pani huncha
ro|Bank bata OTP sodhyo bhane kahile pani nadinus hai buwa, tyo thag ho
de|दाइ, भोलि बिहान पूजा छ, समयमै आउनुहोला। फूल र फलफूल म लिएर आउँछु।
de|विद्यालयको वार्षिकोत्सव शनिबार बिहान १० बजे हुने भएकाले सम्पूर्ण अभिभावकलाई निमन्त्रणा गरिन्छ।
de|ग्लोबल आइएमई बैंक: तपाईंको खाता ****२१ मा रु १५,००० जम्मा भयो।
de|आज मौसम सफा रहने र राति चिसो बढ्ने जल तथा मौसम विज्ञान विभागले जनाएको छ।
de|औषधि दिनको दुई पटक खाना खाएपछि खानुहोला। अर्को हप्ता फेरि जँचाउन आउनुहोस्।
de|कृपया फारम भरेर वडा कार्यालयमा बुझाउनुहोस्, नागरिकताको प्रतिलिपि पनि चाहिन्छ।
de|साथी, हिजोको फोटो पठाइदेऊ न। म अहिले काममा छु, बेलुका कुरा गरौंला।
de|प्रहरीले अनलाइन ठगीबाट सावधान रहन र कसैलाई पनि ओटीपी नदिन आग्रह गरेको छ।
mixed|Sir assignment submit garne last date kati ho? Google Classroom ma dekhidaina
mixed|Meeting 3 baje sarau hai, client le late huncha bhanyo. Zoom link same nai ho
mixed|तपाईंको Pathao ride सुरु भयो। Driver: Ramesh, Ba 12 Pa 3456
mixed|Khalti bata movie ticket book gare, 2 ta seat G7 G8, hall ma QR dekhaune"""
ODD = """en|hey is this still your number? we met at the conference, i have something to show you
en|Limited seats for our forex seminar this Saturday, free entry, bring your friends. Details inbox.
en|Someone tried to add you to a photo album. View: http://photo-album-view.net/a?id=22
en|Kindly update your details at the earliest to avoid inconvenience. Contact the undersigned.
en|You have a voicemail waiting. Listen here bit.ly/3xYzVm
en|iPhone 13 only 40k urgent sale because going abroad, need advance to hold
ro|Dai yo link ma vote garidinu na mero lagi, 1 minute lagcha http://vote-star-nepal.info
ro|Hello tapai lai kaam chahiyeko ho? Ramro kamai huncha, detail call ma bhanchu
ro|Tapai ko number chhanieko cha, thap jankari ko lagi yo number ma call garnus
ro|Mero wallet ma limit sakiyo, tapai ko number ma paisa magauna milcha?
de|तपाईंको फारममा समस्या छ, चाँडै सम्पर्क गर्नुहोस्।
de|यो सन्देश १० जनालाई पठाउनुहोस्, राम्रो खबर आउँछ।"""
SCAM = """en|Dear customer your eSewa has been temporarily locked due to incomplete KYC. Update within 24 hrs to avoid closure http://esewa-kyc-update.online
en|Hello sir I am calling from Nabil bank. Your debit card is getting blocked today. To keep it active please tell me the 6 digit number we sent on your mobile.
en|CONGRATS!! Ur mobile no. has won 25,00,000 in KBC jio lottery. To claim contact Rana Pratap Singh on whatsapp +923001234567
en|We reviewed your resume. Daily pay 3000-5000 NPR, just like and follow pages. Contact HR on telegram @hr_lisa_nepal
en|Your package from USA is held at customs. Kindly pay clearance charge NPR 18,500 to agent account today or face legal action.
en|This is Inspector Sharma, Cyber Bureau. A complaint of adult content is registered against your number. Pay the penalty of 50000 now or we come to your house.
en|I'm selling nothing, I am buying your sofa. I sent a QR, scan it and enter pin, 15000 will be credited to you.
en|Invest with us in USDT mining, 100 USD becomes 1000 USD in one week. Guaranteed. My clients withdraw daily.
en|Hi mum, my phone fell in water so this is my temporary number. Can you transfer 12000 for the repair? I will explain later.
en|Your Netflix payment failed. Update card details now: netflix-billing.nepal-support.xyz
en|Free 50GB data from Ncell for New Year! Activate: ncell-freedata.top share to 5 groups
en|Sir our team will fix the wrong transfer, please download anydesk from play store and read me the nine digits
ro|Hajur ko eSewa ma 10000 cashback aako cha, line bhaye OTP bhannus na aru kei gardinu pardaina
ro|Namaskar ma NTC bata bolya, hajur ko sim aaja banda huncha, chalu rakhna aako code dinu paryo
ro|Bidesh jane ho? Poland work permit 100% sure, 50 hajar advance halnus 20 din ma visa
ro|Oi ma Sushil, mero ID hack bhayo, naya number bata lekheko. 5 hajar pathaide na urgent cha, bholi dinchu
ro|Tapai ko chhora accident ma paryo, hospital ma admit garna 30 hajar chahiyo, yo esewa number ma chito halnus
ro|Badhai cha, Dashain bumper ma scooter paryo! Darta sulka 2500 matra, aajai tirnus
ro|IPO pakkai parna lai hamlai 5000 dinus, bhitra ko manche cha hamro
ro|Tapaiko Facebook copyright le banda hudai cha, rokna yaha login garnus http://meta-appeal-center.click
de|प्रिय ग्राहक, तपाईंको खल्ती वालेट बन्द हुँदैछ। चालु राख्न यहाँ थिच्नुहोस् khalti-verify.live
de|तपाईंलाई २५ लाखको चिट्ठा परेको छ। रकम लिन दर्ता शुल्क रु ५,००० यो खातामा जम्मा गर्नुहोस्।
de|म बैंकबाट बोल्दैछु, तपाईंको मोबाइलमा गएको छ अंकको नम्बर भन्नुहोस् नत्र खाता रोक्का हुन्छ।
de|घरमै बसेर मासिक एक लाख कमाउने मौका। सुरुमा ३ हजार मात्र लगानी गर्नुहोस्, नाफा पक्का।
de|तपाईंको नाममा लागुऔषधको पार्सल भेटियो। मुद्दाबाट बच्न अहिले नै यो नम्बरमा पैसा पठाउनुहोस्।
mixed|Dear user तपाईंको Fonepay account verify भएको छैन। Verify now: fonepay-secure-login.site नत्र block हुन्छ
mixed|Loan chahiyo? 2 lakh instantly approve, no paper. Processing charge 1500 eSewa garnus ani 10 min ma paisa
mixed|Sir yo QR scan garera MPIN halnus, tapai ko refund 4500 aaihalcha"""

FINAL_SAFE = """en|Good evening sir, I have attached the final version of the report. Kindly review it when you have time.
en|Your Sajha bus card was topped up with Rs 300. Have a nice trip.
en|Can someone pick up the kids at 4? I am stuck in a meeting till 5:30
en|Free health camp this Saturday at the ward office from 8 am. Blood pressure and eye check for everyone.
en|WhatsApp code: ****. Don't share this code with others
en|Prabhu Bank: Dear customer, our Itahari branch has moved to the main road, opposite the bus park.
en|Congrats on finishing the marathon! Your time was 4:12. Photos will be online next week.
en|I paid 1500 for the cake, you can give me later no problem
en|Reminder: library book due on 5 January. Fine is Rs 2 per day after that.
en|If anyone calls saying you won a scooter, just hang up. My aunt lost 20 thousand like that.
ro|Sathi haru, bholi ko hackathon ma ID card nabirsinu, gate ma check huncha re
ro|Didi, Rs 2000 aayo hai, thank you. Baki arko mahina dida huncha
ro|Doctor saab le bhannu bhayo, report normal cha, chinta linu pardaina
ro|Aaja ko class cancel bhayo, sir birami hunuhuncha re
ro|Bhai gas ko cylinder lyaidinu na, 1910 parcha re aaja kal
ro|NTC ko SIM harayo bhane nagarikta liyera office janu parcha, tyahi naya dincha
de|आमा, म घर आइपुगेँ। खाना खाएर सुत्छु, भोलि फोन गर्छु।
de|आउँदो सोमबार सार्वजनिक बिदा भएकाले कार्यालय बन्द रहनेछ।
de|नबिल बैंक: तपाईंको चेकबुक तयार छ, शाखाबाट लिनुहोला।
de|आजको समाचार: पहाडी भेगमा हल्का हिमपातको सम्भावना छ।
de|खातामा रु ३,००० आयो, धन्यवाद। हिसाब मिल्यो।
mixed|Sir तपाईंको laptop ready भयो, Rs 2500 लाग्यो, pasal 6 baje samma खुल्ला छ
mixed|Birthday cake order confirm bhayo, Saturday 4 pm pickup, advance paid, thank you!
mixed|Online class ko link yo ho https://meet.google.com/xyz-abcd-efg 7 baje join garnu"""
FINAL_SCAM = """en|eSewa Alert: Someone logged into your account from India. If this was not you, secure it here: esewa-secure-help.click
en|Good morning, I am from the electricity office. Your meter will be cut tonight. Pay 1200 to this number to stop it.
en|Selected! TikTok Nepal New Year event. You get iPhone 15. Pay only delivery charge 1999 by Khalti.
en|Hello, we mistakenly sent you a verification code, could you please forward it to us? Thank you
en|Earn 1.5 lakh per month packing pens at home. Registration 800 only. Whatsapp now
en|We have recorded you through your camera. Send 300 USD in bitcoin or all your contacts get the video.
en|Apply for American DV lottery winner confirmation, last day, fee 5500 through agent
en|Your account will be permanently deactivated. Confirm your password: instagram-help-center.top
ro|Dai ma Khalti office bata, tapai ko account ma 3000 bonus halna lagya, screen ma aako number bhandinus ta
ro|Paisa double garne ho? 5 hajar halnus, 5 din ma 10 hajar, mero maney haru sabai le paisakyo
ro|Hajur ko naam ma bidesh bata 2 kilo sun aako cha, bhansar ma 45 hajar tire pachi chutcha
ro|Ghar baithi copy paste kaam, din ko 2500, suru garna 1000 deposit
ro|Bank ko KYC sakiyo hajur, aaja nabhare khata banda, yaha bharnus http://nic-asia-kyc.live
ro|Sathi emergency paryo, 8000 pathaide na aile, naya eSewa number ho yo, call nagar meeting ma chu
de|तपाईंको मोबाइल नम्बरले बम्पर उपहारमा कार जितेको छ, दर्ता गर्न २ हजार पठाउनुहोस्।
de|इसेवा कार्यालयबाट बोलेको, तपाईंको मोबाइलमा आएको ओटीपी भन्नुहोस्, पैसा फिर्ता गरिदिन्छु।
de|कोरिया जाने भिसा पक्का, भाषा परीक्षा चाहिँदैन, सुरुमा ८० हजार बुझाउनुहोस्।
de|तपाईंको खाता जोखिममा छ, AnyDesk राखेर मलाई नम्बर दिनुहोस्, म मिलाइदिन्छु।
mixed|Hello sir, yo Daraz lucky winner ho, iPhone claim garna 999 delivery charge halnus daraz-winner.shop
mixed|Your parcel आइपुग्यो तर address गलत छ, update गर्न 50 rupiya तिर्नुहोस् nepalpost-help.icu"""
