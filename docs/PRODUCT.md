# From prototype to product: what is left

The v2 code covers the software side of the product review: languages, owner code, robot picker,
OTA updates, onboarding, kids mode, privacy controls, reminders that survive reboots, release build, tests and CI.
These items need decisions, accounts, money or hardware, so they are not in the code yet.

## 1. Test v2 on a real robot (first)
- [ ] Flash firmware 2.0.0 over USB once. Check the serial log shows `BLE name KuttyBot-XXXX`.
- [ ] First connect claims the robot; a second phone without the code is refused; the code from Settings unlocks it.
- [ ] Owner reset: power on upside down for 3 s, wheels twitch, a new phone can claim it.
- [ ] Calibration C1/C2 while balancing: motors must stop first.
- [ ] OTA from Settings (bundled 2.0.0 → bump `FW_VERSION` to 2.0.1 and update again). Pull the battery mid-update: the robot must boot the old firmware.
- [ ] Reminder fires on time, again after a phone reboot; a ticked reminder stays quiet that day.
- [ ] Open Claude from the robot: the link stays up (foreground notification visible).
- [ ] All four languages: UI, voice commands, robot voice.

## 2. Security
- Owner code is checked by the robot, but BLE traffic is not encrypted yet. Next step: LE Secure Connections
  pairing with a passkey printed on each robot (QR on the box), so the code cannot be sniffed.
- Publish a vulnerability disclosure contact and a security-update period (UK PSTI, EU RED cybersecurity).

## 3. AI without user keys
- Customers will not paste API keys. Run a small backend that holds the key, rate-limits per robot and
  adds the safety prompt; the app then calls the backend instead of the AI company. Needs hosting and an account.
- Decide the business model (free quota + subscription, or included for N months).

## 4. Voice
- Wake word ("Hey Kutty") so the robot listens without a tap. Needs a vendor (for example Picovoice, which needs an access key) or a custom model.
- On-device speech for phones without Google's speech service (China, some brands).
- A Tamil-script UI (`values-ta` is Tanglish today); add it as a separate choice if users ask.

## 5. Hardware v3
- Certified ESP32-C3 module on a custom PCB instead of the SuperMini dev board.
- N20 encoder motors (TT motors have ~3° backlash and no odometry) and a current IMU (ICM-42688 / BMI270).
- Universal adjustable phone clamp: the v2 pod fits only the Moto Edge 70.
- Certified 2S battery pack with protection; UN38.3 test report for shipping.

## 6. Certification and law (by market)
| Market | Needed |
|---|---|
| EU | CE: RED incl. cybersecurity (EN 18031), EMC, RoHS; GDPR; AI Act transparency (the app labels AI answers); toy safety rules if sold as a toy |
| UK | UKCA, PSTI (no default passwords, disclosure contact, update period) |
| US | FCC Part 15; COPPA if aimed at under-13s; ASTM F963 / CPSIA if sold as a toy |
| India | WPC ETA (Bluetooth), BIS CRS (battery, charger), DPDP Act |
| All | UN38.3 for lithium shipping; privacy policy + Play Data safety form |
Confirm the exact list with a certification lab before launch.

## 7. More platforms and features
- iOS app (Kotlin Multiplatform + Compose Multiplatform can share most of the UI and logic).
- Telepresence (video call + drive) needs WebRTC and a signalling server.
- More languages: add `Lang` entry, `values-xx/strings.xml`, a `LanguagePack`.
