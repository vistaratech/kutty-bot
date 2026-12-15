/*
  KuttyBot firmware - ESP32-C3 SuperMini, 2-wheel self balancing robot
  ---------------------------------------------------------------------
  Hardware: MPU6050 (GY-521), DRV8833, 2x TT gear motor, 2S 18650 (7.4 V)
  Arduino IDE: board "ESP32C3 Dev Module", USB CDC On Boot = Enabled.
  Works with esp32 Arduino core 3.x. Default partition scheme (has OTA slots).

  Pins (DRV8833 boards label the inputs IN1..IN4 or AIN1/AIN2/BIN1/BIN2)
    DRV8833  IN1 = GPIO3, IN2 = GPIO4   (left motor, OUT1/OUT2)
             IN3 = GPIO5, IN4 = GPIO6   (right motor, OUT3/OUT4)
    MPU6050  SDA/SCL on GPIO7 and GPIO10 (either order: the firmware tries both)
    Battery  off by default. With a 100k / 33k divider from battery + on GPIO1, set PIN_VBAT = 1.

  BLE protocol v2 (Nordic UART style service, text commands, one per write)
    Advertised name: "KuttyBot-XXXX" (XXXX = last two MAC bytes), so every robot is unique.
    Only one phone at a time. The phone must send H,<owner code> within 8 s of connecting:
      robot has no owner yet -> the code is saved, reply R,auth,ok,new (this phone is now the owner)
      code matches           -> R,auth,ok
      wrong code             -> R,auth,fail, then the robot disconnects (5 wrong tries = 60 s lockout)
    Owner reset: switch the robot on while it is upside down (wheels up) and keep it still for 3 s.
    The wheels twitch once to confirm. Or send OWNER,RESET over USB serial.

    After auth:
    D,s,t        drive: s = forward speed -1..1, t = turn -1..1 (send every <=300 ms)
    K,name       trick: spin | nod | wiggle | dance | happy | none
    G            start balancing (lift robot to upright first)
    S            stand up from the skid
    X            stop (motors off)
    A,0|1        auto stand-up after a fall off/on
    B            save current angle as the balance point (hold robot balanced)
    C1           axis calibration step 1: hold robot upright and still (motors stop first)
    C2           axis calibration step 2: slowly tilt it ~20 deg forward and hold, then send C2
    P,kp,kd,ksp,isp   set + save gains
    V,invL,invR  motor direction flags (0/1), saved
    W,L|R        motor test: spin that wheel forward for 0.6 s (check direction)
    Q            query -> I,kp,kd,ksp,isp,bp,cal,invL,invR,auto,fwVersion,protocol
    U,<size>,<md5>  start a firmware update -> R,ota,ready | R,ota,fail,<why>
                 then write the .bin in chunks to the OTA characteristic (6e400004-...)
    U,END        finish -> R,ota,ok (robot restarts) | R,ota,fail,<why>
    U,ABORT      cancel the update
  Telemetry notify, 10 Hz (only to an authenticated phone):  T,state,angle,setpoint,u,vbat,falls
    state: 0 idle, 1 balance, 2 fallen, 3 standup, 4 low battery, 5 needs calibration
  USB serial accepts the same commands without auth (physical access = trusted).
*/
#include <Arduino.h>
#include <Wire.h>
#include <Preferences.h>
#include <Update.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#define FW_VERSION "2.0.1"
#define PROTOCOL 2

// ---------------- pins ----------------
static const int PIN_AIN1 = 3, PIN_AIN2 = 4, PIN_BIN1 = 5, PIN_BIN2 = 6;   // IN1, IN2, IN3, IN4
static const int PIN_SDA = 7, PIN_SCL = 10;
static const int PIN_VBAT = -1;   // -1 = no battery sense wired (no low-battery stop); 1 = divider on GPIO1
static const int PWM_FREQ = 20000, PWM_BITS = 10, PWM_MAX = 1023;

// ---------------- BLE ----------------
#define SVC_UUID "6e400001-b5a3-f393-e0a9-e50e24dcca9e"
#define RX_UUID  "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
#define TX_UUID  "6e400003-b5a3-f393-e0a9-e50e24dcca9e"
#define OTA_UUID "6e400004-b5a3-f393-e0a9-e50e24dcca9e"
BLEServer *bleServer = nullptr;
BLECharacteristic *txChar = nullptr;
volatile int bleClients = 0;
volatile bool authed = false;
volatile uint32_t connMs = 0;
uint32_t kickAt = 0;                       // disconnect the phone at this time (0 = no)
int authFails = 0; uint32_t lockUntil = 0;
char devName[20] = "KuttyBot";

// command queue: fixed buffers, no heap use inside the critical section
static const int CMD_LEN = 64, CMD_SLOTS = 8;
portMUX_TYPE cmdMux = portMUX_INITIALIZER_UNLOCKED;
char cmdQueue[CMD_SLOTS][CMD_LEN];
volatile int cmdHead = 0, cmdTail = 0;

// firmware update over BLE
volatile bool otaActive = false, otaError = false;
volatile uint32_t otaReceived = 0;
uint32_t otaSize = 0;

// ---------------- settings (NVS) ----------------
Preferences prefs;
float Kp = 0.40f, Kd = 0.0018f, Ksp = 10.0f, Isp = 2.0f;   // from the balance simulation (200 RPM TT, 3 deg backlash)
float balancePoint = -9.0f;      // body angle at balance (phone forward -> leans back ~9 deg)
int axUp = 1, sgUp = 1, axFwd = 2, sgFwd = 1, axGyro = 0, sgGyro = 1;   // MPU axis mapping (set by C1/C2)
bool calibrated = false, invL = false, invR = true, autoStand = true;
String ownerCode = "";

// ---------------- state ----------------
enum { ST_IDLE = 0, ST_BALANCE, ST_FALLEN, ST_STANDUP, ST_LOWBAT, ST_NEEDCAL };
int state = ST_IDLE;
float angle = 0, gyroRate = 0, gyroBias[3] = {0, 0, 0};
float accRaw[3], gyrRaw[3];
float u = 0, ulp = 0, uInt = 0, setpoint = 0;
float driveS = 0, driveT = 0; uint32_t lastDriveMs = 0;
float vbat = PIN_VBAT >= 0 ? 7.4f : 0.0f; int lowBatCount = 0;   // 0 V = "not measured" for the app
uint32_t stateSince = 0, satSince = 0; int falls = 0, standTries = 0;
float cal1[3] = {0, 0, 1};
float gInt[3] = {0, 0, 0}; bool calRec = false;   // gyro integral between C1 and C2 (gives the gyro sign)

// trick sequencer: steps of (ms, s, t, setpoint offset)
struct Step { uint16_t ms; float s, t, sp; };
Step trick[16]; int trickLen = 0, trickIdx = -1; uint32_t trickT0 = 0;

// =====================================================================
static void pwmAttach(int pin) {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcAttach(pin, PWM_FREQ, PWM_BITS);
#else
  static int ch = 0; ledcSetup(ch, PWM_FREQ, PWM_BITS); ledcAttachPin(pin, ch); ch++;
#endif
}
static void pwmWrite(int pin, int duty) {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcWrite(pin, duty);
#else
  int ch = pin == PIN_AIN1 ? 0 : pin == PIN_AIN2 ? 1 : pin == PIN_BIN1 ? 2 : 3; ledcWrite(ch, duty);
#endif
}
// DRV8833 slow-decay drive: v in -1..1, coast when off
static void motor(int in1, int in2, float v, bool off) {
  if (off) { pwmWrite(in1, 0); pwmWrite(in2, 0); return; }
  v = constrain(v, -1.f, 1.f);
  int d = (int)(fabsf(v) * PWM_MAX);
  if (v >= 0) { pwmWrite(in1, PWM_MAX); pwmWrite(in2, PWM_MAX - d); }
  else        { pwmWrite(in1, PWM_MAX - d); pwmWrite(in2, PWM_MAX); }
}
static void motors(float l, float r, bool off = false) {
  motor(PIN_AIN1, PIN_AIN2, invL ? -l : l, off);
  motor(PIN_BIN1, PIN_BIN2, invR ? -r : r, off);
}

// ---------------- MPU6050 (raw registers, no library) ----------------
static void mpuWrite(uint8_t reg, uint8_t val) { Wire.beginTransmission(0x68); Wire.write(reg); Wire.write(val); Wire.endTransmission(); }
static bool mpuInitOn(int sda, int scl) {
  Wire.end();
  Wire.begin(sda, scl); Wire.setClock(400000);
  mpuWrite(0x6B, 0x00);   // wake
  delay(50);
  mpuWrite(0x1A, 0x03);   // DLPF ~44 Hz
  mpuWrite(0x1B, 0x08);   // gyro +-500 dps (65.5 LSB/dps)
  mpuWrite(0x1C, 0x00);   // accel +-2 g
  Wire.beginTransmission(0x68); Wire.write(0x75); Wire.endTransmission(false);
  Wire.requestFrom(0x68, 1); return Wire.available() && Wire.read() != 0xFF;
}
// SDA and SCL are easy to swap when wiring, so try both orders.
static bool mpuInit() {
  if (mpuInitOn(PIN_SDA, PIN_SCL)) { Serial.printf("MPU6050 found: SDA=GPIO%d SCL=GPIO%d\n", PIN_SDA, PIN_SCL); return true; }
  if (mpuInitOn(PIN_SCL, PIN_SDA)) { Serial.printf("MPU6050 found: SDA=GPIO%d SCL=GPIO%d\n", PIN_SCL, PIN_SDA); return true; }
  return false;
}
static bool mpuRead() {
  Wire.beginTransmission(0x68); Wire.write(0x3B);
  if (Wire.endTransmission(false) != 0) return false;
  if (Wire.requestFrom(0x68, 14) != 14) return false;
  int16_t v[7];
  for (int i = 0; i < 7; i++) { v[i] = (int16_t)((Wire.read() << 8) | Wire.read()); }
  for (int i = 0; i < 3; i++) { accRaw[i] = v[i] / 16384.0f; gyrRaw[i] = v[4 + i] / 65.5f - gyroBias[i]; }
  return true;
}
static float accAngle() {   // body pitch from gravity, deg (forward = +)
  float up = accRaw[axUp] * sgUp, fw = accRaw[axFwd] * sgFwd;
  return atan2f(fw, up) * 57.29578f;
}

// ---------------- settings ----------------
static void loadSettings() {
  prefs.begin("kutty", true);
  Kp = prefs.getFloat("kp", Kp); Kd = prefs.getFloat("kd", Kd); Ksp = prefs.getFloat("ksp", Ksp); Isp = prefs.getFloat("isp", Isp);
  balancePoint = prefs.getFloat("bp", balancePoint);
  axUp = prefs.getInt("axu", axUp); sgUp = prefs.getInt("sgu", sgUp); axFwd = prefs.getInt("axf", axFwd); sgFwd = prefs.getInt("sgf", sgFwd);
  axGyro = prefs.getInt("axg", axGyro); sgGyro = prefs.getInt("sgg", sgGyro);
  calibrated = prefs.getBool("cal", false); invL = prefs.getBool("invl", invL); invR = prefs.getBool("invr", invR);
  autoStand = prefs.getBool("auto", autoStand);
  ownerCode = prefs.getString("owner", "");
  prefs.end();
}
static void saveSettings() {
  prefs.begin("kutty", false);
  prefs.putFloat("kp", Kp); prefs.putFloat("kd", Kd); prefs.putFloat("ksp", Ksp); prefs.putFloat("isp", Isp);
  prefs.putFloat("bp", balancePoint);
  prefs.putInt("axu", axUp); prefs.putInt("sgu", sgUp); prefs.putInt("axf", axFwd); prefs.putInt("sgf", sgFwd);
  prefs.putInt("axg", axGyro); prefs.putInt("sgg", sgGyro);
  prefs.putBool("cal", calibrated); prefs.putBool("invl", invL); prefs.putBool("invr", invR); prefs.putBool("auto", autoStand);
  prefs.putString("owner", ownerCode);
  prefs.end();
}

// ---------------- BLE ----------------
// send to the phone only once it has proved it is the owner (force = auth replies)
static void send(const String &s, bool force = false) {
  if (txChar && bleClients > 0 && (authed || force)) { txChar->setValue((uint8_t *)s.c_str(), s.length()); txChar->notify(); }
  Serial.println(s);
}
static void startAdvertising() {
  BLEAdvertising *adv = BLEDevice::getAdvertising();
  BLEAdvertisementData ad; ad.setFlags(0x06); ad.setCompleteServices(BLEUUID(SVC_UUID));
  BLEAdvertisementData sr; sr.setName(String(devName));
  adv->setAdvertisementData(ad);
  adv->setScanResponseData(sr);
  BLEDevice::startAdvertising();
}
class ServerCB : public BLEServerCallbacks {
  // one phone at a time: advertising stops while a phone is connected
  void onConnect(BLEServer *s) override { bleClients++; authed = false; connMs = millis(); }
  void onDisconnect(BLEServer *s) override { if (bleClients > 0) bleClients--; authed = false; BLEDevice::startAdvertising(); }
};
class RxCB : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *c) override {
    size_t n = c->getLength(); if (n > CMD_LEN - 1) n = CMD_LEN - 1;
    const uint8_t *d = c->getData();
    portENTER_CRITICAL(&cmdMux);
    int nx = (cmdHead + 1) % CMD_SLOTS;
    if (nx != cmdTail) { memcpy(cmdQueue[cmdHead], d, n); cmdQueue[cmdHead][n] = 0; cmdHead = nx; }
    portEXIT_CRITICAL(&cmdMux);
  }
};
class OtaCB : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *c) override {
    if (!otaActive || !authed || otaError) return;
    size_t n = c->getLength();
    if (n == 0) return;
    if (Update.write(c->getData(), n) != n) otaError = true;
    otaReceived += n;
  }
};
static void bleInit() {
  uint64_t mac = ESP.getEfuseMac();
  snprintf(devName, sizeof(devName), "KuttyBot-%02X%02X", (uint8_t)(mac >> 32), (uint8_t)(mac >> 40));
  BLEDevice::init(devName);
  BLEDevice::setMTU(185);   // telemetry lines and OTA chunks are longer than 20 bytes
  bleServer = BLEDevice::createServer();
  bleServer->setCallbacks(new ServerCB());
  BLEService *svc = bleServer->createService(SVC_UUID);
  txChar = svc->createCharacteristic(TX_UUID, BLECharacteristic::PROPERTY_NOTIFY);
  txChar->addDescriptor(new BLE2902());
  BLECharacteristic *rx = svc->createCharacteristic(RX_UUID, BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  rx->setCallbacks(new RxCB());
  BLECharacteristic *ota = svc->createCharacteristic(OTA_UUID, BLECharacteristic::PROPERTY_WRITE);
  ota->setCallbacks(new OtaCB());
  svc->start();
  startAdvertising();
  Serial.printf("BLE name %s, owner %s\n", devName, ownerCode.length() ? "set" : "none (first phone becomes owner)");
}

// ---------------- tricks ----------------
static void addStep(uint16_t ms, float s, float t, float sp) { if (trickLen < 16) trick[trickLen++] = {ms, s, t, sp}; }
static void startTrick(const String &n) {
  trickLen = 0;
  if (n == "spin") { addStep(1600, 0, 1, 0); }
  else if (n == "nod") { for (int i = 0; i < 3; i++) { addStep(260, 0, 0, 3.5f); addStep(260, 0, 0, -3.5f); } }
  else if (n == "wiggle") { for (int i = 0; i < 4; i++) { addStep(220, 0, 0.8f, 0); addStep(220, 0, -0.8f, 0); } }
  else if (n == "happy") { addStep(300, 0, 0.7f, 0); addStep(300, 0, -0.7f, 0); addStep(250, 0, 0, 3.f); addStep(250, 0, 0, -3.f); }
  else if (n == "dance") {
    addStep(400, 0.3f, 0, 0); addStep(400, -0.3f, 0, 0); addStep(700, 0, 1, 0);
    addStep(220, 0, 0.8f, 0); addStep(220, 0, -0.8f, 0); addStep(220, 0, 0.8f, 0); addStep(220, 0, -0.8f, 0);
    addStep(260, 0, 0, 3.5f); addStep(260, 0, 0, -3.5f); addStep(700, 0, -1, 0);
  }
  trickIdx = trickLen ? 0 : -1; trickT0 = millis();
}

// ---------------- commands ----------------
static float fpart(const String &s, int idx) {   // idx-th comma field as float
  int start = 0;
  for (int i = 0; i < idx; i++) { start = s.indexOf(',', start); if (start < 0) return 0; start++; }
  int end = s.indexOf(',', start); if (end < 0) end = s.length();
  return s.substring(start, end).toFloat();
}
static void setState(int s) { state = s; stateSince = millis(); if (s != ST_BALANCE) { uInt = 0; ulp = 0; } }
// stop everything before a blocking measurement, so the wheels never keep running unattended
static void haltForMeasure() {
  trickIdx = -1; driveS = driveT = 0;
  if (state == ST_BALANCE || state == ST_STANDUP || state == ST_FALLEN) setState(calibrated ? ST_IDLE : ST_NEEDCAL);
  motors(0, 0, true); u = 0;
}

static void handleAuth(String code) {
  code.trim();
  if (millis() < lockUntil) { send("R,auth,locked", true); kickAt = millis() + 300; return; }
  if (code.length() < 6 || code.length() > 32) { send("R,auth,fail", true); kickAt = millis() + 300; return; }
  if (ownerCode.length() == 0) {
    ownerCode = code; saveSettings(); authed = true; authFails = 0;
    send("R,auth,ok,new", true);
  } else if (code == ownerCode) {
    authed = true; authFails = 0;
    send("R,auth,ok", true);
  } else {
    if (++authFails >= 5) { lockUntil = millis() + 60000; authFails = 0; }
    send("R,auth,fail", true); kickAt = millis() + 300;
  }
}

static void handleOta(const String &c) {
  String arg = c.substring(2); arg.trim();
  if (arg == "ABORT") { if (otaActive) Update.abort(); otaActive = false; send("R,ota,aborted"); return; }
  if (arg == "END") {
    if (!otaActive) { send("R,ota,fail,not_started"); return; }
    otaActive = false;
    if (otaError || otaReceived != otaSize) { Update.abort(); send("R,ota,fail,size_" + String((uint32_t)otaReceived)); return; }
    if (!Update.end(true)) { send("R,ota,fail," + String(Update.errorString())); return; }
    send("R,ota,ok"); delay(400); ESP.restart();
    return;
  }
  // "U,<size>[,<md5 hex>]"
  int comma = arg.indexOf(',');
  uint32_t size = (uint32_t)(comma < 0 ? arg : arg.substring(0, comma)).toInt();
  String md5 = comma < 0 ? "" : arg.substring(comma + 1);
  if (size < 1024) { send("R,ota,fail,bad_size"); return; }
  haltForMeasure();
  if (otaActive) Update.abort();
  if (!Update.begin(size, U_FLASH)) { send("R,ota,fail," + String(Update.errorString())); return; }
  if (md5.length() == 32) Update.setMD5(md5.c_str());   // image is checked before it is booted
  otaSize = size; otaReceived = 0; otaError = false; otaActive = true;
  send("R,ota,ready");
}

static void handle(String c, bool fromBle) {
  c.trim(); if (!c.length()) return;
  char k = c.charAt(0);
  if (k == 'H') { if (fromBle) handleAuth(c.substring(2)); return; }
  if (fromBle && !authed) { send("R,auth,need", true); return; }
  if (c == "OWNER,RESET") { if (!fromBle) { ownerCode = ""; saveSettings(); send("R,owner,reset"); } return; }
  if (k == 'U') { handleOta(c); return; }
  if (otaActive && k != 'Q') return;   // nothing moves during a firmware update

  if (k == 'D') { driveS = constrain(fpart(c, 1), -1.f, 1.f); driveT = constrain(fpart(c, 2), -1.f, 1.f); lastDriveMs = millis(); }
  else if (k == 'K') { startTrick(c.substring(2)); }
  else if (k == 'G') { if (!calibrated) { setState(ST_NEEDCAL); return; } if (state != ST_LOWBAT) setState(ST_BALANCE); }
  else if (k == 'S') { if (calibrated && state != ST_LOWBAT) { standTries = 0; setState(ST_STANDUP); } }
  else if (k == 'X') { setState(calibrated ? ST_IDLE : ST_NEEDCAL); trickIdx = -1; }
  else if (k == 'A') { autoStand = fpart(c, 1) > 0.5f; saveSettings(); }
  else if (k == 'B') { balancePoint = angle; saveSettings(); send("R,bp," + String(balancePoint, 2)); }
  else if (c == "C1") {   // upright: gravity axis + gyro bias
    haltForMeasure();
    float a[3] = {0, 0, 0}, g[3] = {0, 0, 0}; int n = 0;
    float keep[3] = {gyroBias[0], gyroBias[1], gyroBias[2]}; gyroBias[0] = gyroBias[1] = gyroBias[2] = 0;
    for (int i = 0; i < 400; i++) { if (mpuRead()) { for (int j = 0; j < 3; j++) { a[j] += accRaw[j]; g[j] += gyrRaw[j]; } n++; } delay(3); }
    if (n < 100) { for (int j = 0; j < 3; j++) gyroBias[j] = keep[j]; send("R,cal,fail"); return; }
    for (int j = 0; j < 3; j++) { a[j] /= n; gyroBias[j] = g[j] / n; cal1[j] = a[j]; }
    axUp = 0; for (int j = 1; j < 3; j++) if (fabsf(a[j]) > fabsf(a[axUp])) axUp = j;
    sgUp = a[axUp] > 0 ? 1 : -1;
    gInt[0] = gInt[1] = gInt[2] = 0; calRec = true;
    send("R,cal1,ok," + String(axUp) + "," + String(sgUp));
  }
  else if (c == "C2") {   // tilted forward: forward axis = the other axis that changed most
    haltForMeasure();
    float a[3] = {0, 0, 0}; int n = 0;
    for (int i = 0; i < 200; i++) { if (mpuRead()) { for (int j = 0; j < 3; j++) a[j] += accRaw[j]; n++; } delay(3); }
    if (n < 50) { send("R,cal,fail"); return; }
    int best = -1; float bd = 0;
    for (int j = 0; j < 3; j++) { if (j == axUp) continue; float d = a[j] / n - cal1[j]; if (fabsf(d) > fabsf(bd)) { bd = d; best = j; } }
    if (best < 0 || fabsf(bd) < 0.15f) { send("R,cal,tilt_more"); return; }
    axFwd = best; sgFwd = bd > 0 ? 1 : -1;
    axGyro = 3 - axUp - axFwd;
    // gyro sign: the pitch-axis gyro integrated while the robot was tilted forward must come out positive
    calRec = false;
    if (fabsf(gInt[axGyro]) < 5.f) { send("R,cal,tilt_slower"); return; }
    sgGyro = gInt[axGyro] > 0 ? 1 : -1;
    calibrated = true; saveSettings(); setState(ST_IDLE);
    send("R,cal2,ok," + String(axFwd) + "," + String(sgFwd) + "," + String(axGyro) + "," + String(sgGyro));
  }
  else if (k == 'P') { Kp = fpart(c, 1); Kd = fpart(c, 2); Ksp = fpart(c, 3); Isp = fpart(c, 4); saveSettings(); send("R,gains,ok"); }
  else if (k == 'V') { invL = fpart(c, 1) > 0.5f; invR = fpart(c, 2) > 0.5f; saveSettings(); send("R,inv,ok"); }
  else if (k == 'W') {
    if (state == ST_BALANCE || state == ST_STANDUP) return;
    bool left = c.indexOf('L') > 0;
    motors(left ? 0.6f : 0, left ? 0 : 0.6f); delay(600); motors(0, 0, true);
  }
  else if (k == 'Q') {
    send("I," + String(Kp, 4) + "," + String(Kd, 5) + "," + String(Ksp, 2) + "," + String(Isp, 2) + "," + String(balancePoint, 2) + "," +
         String(calibrated ? 1 : 0) + "," + String(invL ? 1 : 0) + "," + String(invR ? 1 : 0) + "," + String(autoStand ? 1 : 0) + "," +
         FW_VERSION + "," + String(PROTOCOL));
  }
}

// Owner reset: robot upside down (wheels up) and still for 3 s right after power on.
static void checkOwnerReset() {
  int upsideDown = 0;
  for (int i = 0; i < 300; i++) {   // 3 s
    if (mpuRead() && accRaw[axUp] * sgUp < -0.75f) upsideDown++;
    else if (i > 20 && upsideDown < i / 2) return;   // clearly not upside down: stop early
    delay(10);
  }
  if (upsideDown < 270) return;
  ownerCode = ""; saveSettings();
  Serial.println("R,owner,reset");
  motors(0.5f, 0.5f); delay(250); motors(0, 0, true);   // wheels twitch once = done
}

// =====================================================================
void setup() {
  Serial.begin(115200);
  Serial.setTimeout(20);
  pwmAttach(PIN_AIN1); pwmAttach(PIN_AIN2); pwmAttach(PIN_BIN1); pwmAttach(PIN_BIN2);
  motors(0, 0, true);
  analogReadResolution(12);
  loadSettings();
  if (!mpuInit()) Serial.println("MPU6050 not found - check SDA/SCL wiring");
  checkOwnerReset();
  // gyro bias at boot (keep the robot still for 1 s)
  float g[3] = {0, 0, 0}; int n = 0;
  for (int i = 0; i < 300; i++) { if (mpuRead()) { for (int j = 0; j < 3; j++) g[j] += gyrRaw[j]; n++; } delay(3); }
  if (n) for (int j = 0; j < 3; j++) gyroBias[j] = g[j] / n;
  if (mpuRead()) angle = accAngle();
  bleInit();
  setState(calibrated ? ST_IDLE : ST_NEEDCAL);
  enableLoopWDT();   // if loop() ever hangs, the chip resets and the motors stop
  Serial.println("KuttyBot firmware " FW_VERSION);
}

void loop() {
  static uint32_t tPrev = micros(), tTelem = 0;
  // commands from BLE (or Serial for bench testing)
  while (cmdTail != cmdHead) {
    char buf[CMD_LEN];
    portENTER_CRITICAL(&cmdMux);
    memcpy(buf, cmdQueue[cmdTail], CMD_LEN); cmdTail = (cmdTail + 1) % CMD_SLOTS;
    portEXIT_CRITICAL(&cmdMux);
    handle(String(buf), true);
  }
  if (Serial.available()) handle(Serial.readStringUntil('\n'), false);

  // connection housekeeping: kick unauthenticated or rejected phones
  if (bleClients > 0 && bleServer) {
    bool timeout = !authed && millis() - connMs > 8000;
    if (timeout || (kickAt && millis() > kickAt)) { kickAt = 0; bleServer->disconnect(bleServer->getConnId()); }
  } else {
    kickAt = 0;
    if (otaActive) { Update.abort(); otaActive = false; }   // phone went away mid update
  }

  uint32_t now = micros();
  if (now - tPrev < 5000) return;          // 200 Hz
  float dt = (now - tPrev) * 1e-6f; tPrev = now;
  if (dt > 0.02f) dt = 0.02f;

  if (!mpuRead()) { motors(0, 0, true); return; }
  if (calRec) for (int j = 0; j < 3; j++) gInt[j] += gyrRaw[j] * dt;
  gyroRate = gyrRaw[axGyro] * sgGyro;
  angle = 0.996f * (angle + gyroRate * dt) + 0.004f * accAngle();

  // battery (filtered), cutoff 6.4 V
  if (PIN_VBAT >= 0) {
    float vb = analogReadMilliVolts(PIN_VBAT) * (133.0f / 33.0f) / 1000.0f;
    vbat += (vb - vbat) * 0.002f;
    if (vbat < 6.4f && vbat > 3.0f) { if (++lowBatCount > 400 && state != ST_LOWBAT) setState(ST_LOWBAT); } else lowBatCount = 0;
  }

  // drive command timeout (phone disconnected = stop moving, keep balancing)
  if (millis() - lastDriveMs > 500) { driveS = 0; driveT = 0; }
  float s = driveS, t = driveT, spOff = 0;
  if (trickIdx >= 0) {
    Step &st = trick[trickIdx];
    s = st.s; t = st.t; spOff = st.sp;
    if (millis() - trickT0 > st.ms) { trickIdx++; trickT0 = millis(); if (trickIdx >= trickLen) trickIdx = -1; }
  }

  float e = angle - setpoint;
  switch (state) {
    case ST_BALANCE: {
      float uRef = s * 0.45f;
      ulp += (u - ulp) * dt / 0.4f;
      uInt += (u - uRef) * dt; uInt = constrain(uInt, -3.f, 3.f);
      setpoint = balancePoint - Ksp * (ulp - uRef) - Isp * uInt + spOff;
      setpoint = constrain(setpoint, balancePoint - 12.f, balancePoint + 12.f);
      e = angle - setpoint;
      u = Kp * e + Kd * gyroRate;
      u = constrain(u, -0.95f, 0.95f);
      float d = t * 0.35f;
      motors(u + d, u - d);
      // fall detection: big angle, or motors saturated for 1 s (resting on the skid)
      if (fabsf(angle - balancePoint) > 22.f) { falls++; setState(ST_FALLEN); }
      if (fabsf(u) >= 0.94f) { if (!satSince) satSince = millis(); else if (millis() - satSince > 1000) { falls++; setState(ST_FALLEN); } }
      else satSince = 0;
      break;
    }
    case ST_STANDUP: {
      float lean = angle - balancePoint;
      if (fabsf(lean) < 8.f) { ulp = 0; uInt = 0; u = 0; setpoint = balancePoint; setState(ST_BALANCE); break; }
      u = lean > 0 ? 1.f : -1.f;          // drive under the centre of mass
      motors(u, u);
      if (millis() - stateSince > 1500) { motors(0, 0, true); standTries++; setState(ST_FALLEN); }
      break;
    }
    case ST_FALLEN:
      motors(0, 0, true); u = 0;
      if (autoStand && standTries < 3 && millis() - stateSince > 1500) setState(ST_STANDUP);
      break;
    default:   // idle, low battery, needs calibration
      motors(0, 0, true); u = 0; setpoint = balancePoint;
      break;
  }

  uint32_t telemEvery = otaActive ? 1000 : 100;   // leave the radio to the update
  if (millis() - tTelem > telemEvery) {
    tTelem = millis();
    send("T," + String(state) + "," + String(angle - balancePoint, 1) + "," + String(setpoint - balancePoint, 1) + "," +
         String(u, 2) + "," + String(vbat, 2) + "," + String(falls));
  }
}
