# Kutty Bot

A desk robot that balances on two wheels, with a phone as its face. Take the phone out and it becomes the remote, with games, block coding and an AI assistant. The app speaks four languages: English, Tamil (Tanglish), हिन्दी and Español.

## What's in the repo

- `app/`: Android app source (build the APK, see below)
- `firmware/KuttyBot/KuttyBot.ino`: ESP32-C3 code (balancing, BLE, tricks, owner code, over-the-air updates)
- `docs/WIRING.md`: wiring diagram and pin table
- `docs/PRODUCT.md`: what is still needed to sell it as a product (hardware, certification, backend)
- `tools/bundle-firmware.ps1`: puts the firmware inside the app, so robots can be updated from the app
- `cad/`: 3D print files for the pod
- `CLAUDE.md`: build instructions for Claude Code

## 1. Build the APK (with Claude Code)

1. Unzip this folder on your PC.
2. Open Claude Code in this folder.
3. Type: **"Read CLAUDE.md, set up the Android SDK and build the APK"**
4. You get `app-debug.apk`. Copy it to the phone and install it.

**Built-in AI key (optional).** To make the robot chat right after install, add a line `gemini.key=<your Gemini API key>` to `local.properties` before building. The file is git-ignored, so the key never goes to GitHub. Anyone who has that APK can pull the key out of it, so keep such builds to your own phones.

## 2. Flash the firmware (USB, first time only)

1. In Arduino IDE 2, install the esp32 board package (3.x).
2. Select the board **ESP32C3 Dev Module**, set "USB CDC On Boot" to **Enabled**, and upload. Keep the default partition scheme (it has room for over-the-air updates).
3. Keep the robot's rocker switch OFF while uploading.
4. Once firmware 2.0 is on the robot, you don't need USB any more: **Settings › Robot firmware › Update** sends new firmware over Bluetooth (about 2 minutes).

A robot still on firmware 1.x works with the new app, but Home shows an "Old robot firmware" banner. Flash 2.0 over USB once.

## 3. First-time setup

The first time you open the app, a setup wizard starts:

1. Choose a language.
2. Switch the robot on. It shows up in the list as **KuttyBot-XXXX** (every robot has its own name). Tap it. The app asks for Bluetooth permission at this point.
3. Wheel test: tap Test L and Test R. Each wheel should turn forward. If one turns backward, tap its Flip button.
4. Calibration in 3 steps. The app moves to the next step only when the robot confirms the current one.
5. Robot name and your name. Done.

Test balancing **without the phone first, using a dummy weight**, then try it with the phone. If it shakes, lower Kp in Settings › Advanced settings › Balance tuning. If it falls over slowly, raise Kp.

## Owner code (your robot, your phone)

- The first phone that connects becomes the robot's **owner**. The robot saves a secret owner code.
- If another phone tries to connect, the robot refuses it and disconnects.
- Only one phone can be connected at a time.
- To drive it from a second phone, read the code on the owner's phone under **Settings › Owner code** and type it on the second phone.
- Lost the code? Switch the robot on while it is **upside down (wheels up)** and keep it still for 3 seconds. The wheels twitch once, and the next phone that connects becomes the new owner.

## Face mode

- On the face screen, **tap = talk**, **press and hold = menu**.
- If nobody plays for 5 minutes, the robot falls asleep. A tap wakes it up.
- It says "Oops!" when it falls over, and tells you when the battery is low.

## AI chat

- With a Gemini or Claude key, the robot answers anything in your language and can move when you ask (for example "dance for me").
- Settings › AI brain: pick Claude or Gemini, paste your key, leave Model empty for the default, and tap **Save & test**.
- If the APK was built with a built-in key, chat works without this step. Tap **Off** to turn the AI off.
- Answers written by the AI carry an **AI** tag. **Kids mode** (on by default) keeps answers child-friendly.

## Voice commands

| Tanglish | English | हिन्दी | Español | The robot |
|---|---|---|---|---|
| munnadi po / pinnadi po | go forward / go back | आगे चलो / पीछे | adelante / atrás | moves |
| left / right | turn left / turn right | बाएँ / दाएँ | izquierda / derecha | turns |
| niruthu / stop | stop | रुको | para / detente | stops |
| suthu, dance aadu, thalai aattu | spin, dance, nod | घूमो, नाचो | gira, baila | does a trick |
| thoongu / love / kobam | sleep / love / angry | सो जाओ / प्यार / गुस्सा | duerme / amor | changes mood |
| time enna / oru joke sollu | what time is it / tell me a joke | कितने बजे / चुटकुला | qué hora / chiste | talks |
| 10 minute timer | 10 minute timer | 10 मिनट टाइमर | temporizador 10 | starts a focus timer |
| Claude open pannu | open Claude | Claude खोलो | abre Claude | opens that app |
| anything else | anything else | कुछ और | otra cosa | answers with the AI (and moves if you asked) |

English words work in every language.

## Features

- **Code**: build a program from blocks (Forward, Spin, Dance, Say, Wait…) and tap Run. The robot does them one by one. Coding for kids.
- **Dance party**: listens to music through the mic and dances to the beat. Without the mic it does its built-in dance routine.
- **Desk agent**: focus timer (5/15/25/45 min) and daily reminders. Reminders survive a phone restart and ring on time. The robot can also say hello when you sit down at your desk (uses the camera, only if you switch it on).
- **Follow me, Peekaboo, Simon says**: camera and memory games.

## Privacy

- Face tracking runs on the phone. No video leaves it. The camera is used only when you switch on a feature that needs it.
- Your AI key is stored encrypted on the phone and is not included in Google backups.
- Settings › Privacy › **Delete all my data** removes everything the app stored.
- If the app crashes, the report stays on the phone. You can share it from Settings yourself. Nothing is uploaded automatically.

## Safety

- Check with a multimeter that the DC-DC module gives 5 V before connecting it to the ESP32.
- The robot stops by itself when the battery drops below 6.4 V (low battery).
- Charge through the left USB-C port (2S charger). The ESP32's USB port is only for uploading code.
- If the firmware ever hangs, a watchdog resets the chip and the motors stop.
