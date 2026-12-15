# Kutty Bot

Phone-a face-aa vechu, rendu wheel-la thaane balance pannura desk robot. Phone-a eduthaa remote, games, block coding, AI assistant ellaam adhuleye. App 4 language-la varum: English, Tamil (Tanglish), हिन्दी, Español.

## Ulla enna irukku

- `app/`: Android app source (APK build pannanum, keezha paarunga)
- `firmware/KuttyBot/KuttyBot.ino`: ESP32-C3 code (balance, BLE, tricks, owner code, OTA update)
- `docs/WIRING.md`: wiring diagram, pin table
- `docs/PRODUCT.md`: product-ah vikka innum enna pannanum (hardware, certification, backend)
- `tools/bundle-firmware.ps1`: firmware-a app-kulla podum (app-la irundhe robot update panna)
- `CLAUDE.md`: Claude Code-ku build instructions

## 1. APK build (Claude Code vechu)

1. Indha folder-a unga PC-la unzip pannunga.
2. Claude Code-a indha folder-la open pannunga.
3. Indha message-a type pannunga: **"CLAUDE.md padichu, Android SDK setup panni APK build pannu"**
4. `app-debug.apk` file ready aagum. Adha phone-ku anuppi install pannunga.

## 2. Firmware upload (mudhal thadavai mattum USB)

1. Arduino IDE 2-la esp32 board package (3.x) install pannunga.
2. Board **ESP32C3 Dev Module**-a select pannunga, "USB CDC On Boot" setting-a **Enabled**-aa vechu upload pannunga. Partition scheme default-laye irukkattum (OTA-ku idam irukku).
3. Upload pannum podhu robot-oda rocker switch OFF-la irukkanum.
4. Firmware 2.0 vandha apram USB thevai illa: **Settings › Robot firmware › Update** amuthunaa app-laye Bluetooth vazhiya update aagum (~2 nimisham).

Pazhaya firmware 1.x irukkura robot-um pudhu app-oda velai seiyum, aana Home-la "Pazhaya firmware" banner varum. Oru thadavai USB vazhiya 2.0 podunga.

## 3. Mudhal thadavai setup

App-a mudhal thadavai open pannina setup wizard thaane varum:

1. Language choose pannunga.
2. Robot-a on pannunga. List-la **KuttyBot-XXXX** (ovvoru robot-kum thani per) varum, tap pannunga. Bluetooth permission appo dhaan kekkum.
3. Wheel test: Test L / Test R. Wheel munnadi suthanum; pinnadi suthuna Flip amuthunga.
4. Calibration 3 step. Robot "ok" sonna dhaan adutha step-ku pogum.
5. Robot per, unga per. Mudinjadhu!

Mudhalla **phone illaama, dummy weight vechu** Balance amuthi test pannunga. Apram phone vechu try pannunga. Aadikitte irundhaa Settings › Advanced settings › Balance tuning-la Kp-a kammi pannunga; mella vizhundhaa kootunga.

## Owner code (unga robot, unga phone mattum)

- Mudhalla connect aagura phone dhaan robot-oda **owner**. Robot oru secret owner code-a save pannum.
- Pakkathu veetu phone connect panna try pannina robot ottaadhu, disconnect pannidum.
- Oru neram-la oru phone dhaan connect aagum.
- Rendaavadhu phone-la ottanuma? Owner phone-la **Settings › Owner code**-a paathu, andha phone-la type pannunga.
- Code marandhutteengala? Robot-a **thalaikeezha (wheel mela)** vechu switch on pannunga, 3 second asaiyaama vechirunga. Wheel oru thadavai thudikkum. Adutha connect aagura phone pudhu owner.

## Face mode

- Face screen-la **tap = pesu**, **amuthi pidi = menu**.
- 5 nimisham yaarum vilayaadalana robot thoongidum; tap pannina ezhundhudum.
- Vizhundhaa "Aiyo!" nu sollum, battery kammi-na sollum.

## Voice commands

| Tanglish | English | हिन्दी | Español | Robot pannum |
|---|---|---|---|---|
| munnadi po / pinnadi po | go forward / go back | आगे चलो / पीछे | adelante / atrás | nagarum |
| left / right | turn left / turn right | बाएँ / दाएँ | izquierda / derecha | thirumbum |
| niruthu / stop | stop | रुको | para / detente | nikkum |
| suthu, dance aadu, thalai aattu | spin, dance, nod | घूमो, नाचो | gira, baila | tricks |
| thoongu / love / kobam | sleep / love / angry | सो जाओ / प्यार / गुस्सा | duerme / amor | mood maarum |
| time enna / oru joke sollu | what time is it / joke | कितने बजे / चुटकुला | qué hora / chiste | pesum |
| 10 minute timer | 10 minute timer | 10 मिनट टाइमर | temporizador 10 | focus timer |
| Claude open pannu | open Claude | Claude खोलो | abre Claude | andha app open aagum |
| vera edhaavadhu | anything else | कुछ और | otra cosa | AI key irundhaa robot-ae answer pannum (venumna move-um pannum) |

English words ella language-layum velai seiyum.

## Pudhu features

- **Code**: block vechu program (Munnadi, Suthu, Dance, Sollu, Wait…), Odu amuthunaa robot onnu onna pannum. Kuzhandhaigalukku coding.
- **Dance party**: mic-la paattu beat kettu adhukku aadum. Mic venaam-na pazhaya dance routine.
- **Desk agent**: focus timer (5/15/25/45 min), daily reminders (phone restart aanaalum irukkum, correct time-ku adikkum), desk-la ukkaandhaa Vanakkam (camera, neenga on pannina mattum).
- **Kids mode** (default ON): AI badhil kuzhandhaigalukku yetha maadhiri. AI ezhudhina badhil-la "AI" tag irukkum.

## Privacy

- Face tracking phone-laye nadakkum, video engeyum pogaadhu. Camera neenga on pannina mattum.
- AI key phone-la encrypt panni save aagum, Google backup-ku pogaadhu.
- Settings › Privacy › **En data ellaam azhi** amuthunaa ellaam poidum.
- App crash aanaa report phone-laye irukkum; Settings-la irundhu neengale share pannalaam. Edhuvum thaana upload aagaadhu.

## Safety

- DC-DC module-a multimeter vechu 5 V-nu check pannama ESP32-la connect pannaadheenga.
- Battery 6.4 V-ku keezha pona robot thaane nikkum (low battery).
- Charge panna left USB-C port (2S charger) use pannunga. ESP32 USB code upload-ku mattum dhaan.
- Firmware hang aanaa watchdog chip-a reset pannum, motor nikkum.
