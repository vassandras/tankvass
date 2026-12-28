#include <Arduino.h>
#include <Servo.h>
#include "protocol.h"
#include "rc_input.h"
#include "bt_uart.h"

// Labkiosztas (v6.docx SSOT)
static const uint8_t PIN_D6_ESC_LEFT = 6;
static const uint8_t PIN_D7_ESC_RIGHT = 7;
static const uint8_t PIN_D8_TBS5 = 8;
static const uint8_t PIN_D9_TURRET = 9;
static const uint8_t PIN_HC05_RX = 10; // Arduino RX <- HC-05 TXD
static const uint8_t PIN_HC05_TX = 11; // Arduino TX -> 1k+2k oszto -> HC-05 RXD
static const uint8_t PIN_D12_TBS5_PROG = 12; // Opcionális optocsatoló -> TBS5 II Prog gomb
static const uint8_t PIN_A0_VBAT = A0;

// 12-allasu Benedini Encoder PWM tabla (us)
static const uint16_t ENCODER_PWM_US[12] = {
  1120, 1190, 1260, 1330, 1400, 1470,
  1540, 1610, 1680, 1750, 1820, 1890
};

Servo escLeft;
Servo escRight;
Servo tbs5Out;
Servo turretOut;
BtSoftUart btSerial;

TuningState tuning;
TesterState tester;

bool estopActive = false;
bool directDriveActive = false;
uint16_t directD6Us = PWM_NEUTRAL_US;
uint16_t directD7Us = PWM_NEUTRAL_US;
uint16_t directD9Us = PWM_NEUTRAL_US;

uint16_t currD6Us = PWM_NEUTRAL_US;
uint16_t currD7Us = PWM_NEUTRAL_US;
uint16_t currD8Us = PWM_NEUTRAL_US;
uint16_t currD9Us = PWM_NEUTRAL_US;

uint8_t activeBenediniPos = 1;
uint32_t benediniPulseUntilMs = 0;
uint32_t d12ProgPulseUntilMs = 0;
bool benediniHoldActive = false;

uint32_t failSafeCount = 0;
uint32_t lastBtPacketMs = 0;
uint32_t lastDirectDriveMs = 0;
uint32_t lastTelemetryMs = 0;
uint32_t lastLoopMs = 0;
float vbatVolts = 12.4f;
float vminVolts = 12.4f;
float sweepPhase = 0.0f;

uint8_t rxBuf[16];
uint8_t rxIdx = 0;
bool inFrame = false;

static int16_t applyDeadbandAndTrim(uint16_t rawUs, int16_t trimUs, uint8_t deadband) {
  int16_t delta = (int16_t)rawUs - (int16_t)PWM_NEUTRAL_US;
  if (abs(delta) <= deadband) delta = 0;
  return constrain((int16_t)PWM_NEUTRAL_US + delta + trimUs, PWM_MIN_US, PWM_MAX_US);
}

static uint16_t stepSlew(uint16_t curr, uint16_t target, uint8_t slewPct, float dtSec) {
  float maxStep = (120.0f + ((float)constrain(slewPct, 1, 100) / 100.0f) * 1800.0f) * dtSec;
  float diff = (float)target - (float)curr;
  if (fabs(diff) <= maxStep) return target;
  return (uint16_t)((float)curr + (diff > 0 ? maxStep : -maxStep));
}

static float readInternalVccVolts() {
#if defined(__AVR_ATmega328P__) || defined(__AVR_ATmega168__)
  ADMUX = _BV(REFS0) | _BV(MUX3) | _BV(MUX2) | _BV(MUX1);
  delayMicroseconds(250);
  ADCSRA |= _BV(ADSC);
  while (bit_is_set(ADCSRA, ADSC));
  uint16_t raw = ADC;
  return raw > 0 ? (1125.3f / (float)raw) : 5.0f;
#else
  return 5.0f;
#endif
}

static int readInternalTempC() {
#if defined(__AVR_ATmega328P__)
  ADMUX = _BV(REFS1) | _BV(REFS0) | _BV(MUX3);
  delayMicroseconds(250);
  ADCSRA |= _BV(ADSC);
  while (bit_is_set(ADCSRA, ADSC));
  return (int)(((float)ADC - 324.31f) / 1.22f);
#else
  return 31;
#endif
}

static void forceFailSafe(bool incrementCounter) {
  estopActive = true;
  tester.mode = 0;
  directDriveActive = false;
  benediniHoldActive = false;
  currD6Us = PWM_NEUTRAL_US;
  currD7Us = PWM_NEUTRAL_US;
  currD8Us = PWM_NEUTRAL_US;
  currD9Us = PWM_NEUTRAL_US;
  escLeft.writeMicroseconds(PWM_NEUTRAL_US);
  escRight.writeMicroseconds(PWM_NEUTRAL_US);
  tbs5Out.writeMicroseconds(PWM_NEUTRAL_US);
  turretOut.writeMicroseconds(PWM_NEUTRAL_US);
  if (incrementCounter) failSafeCount++;
}

static void processFrame(const uint8_t* buf, uint8_t len) {
  lastBtPacketMs = millis();
  if (len == 10 && buf[1] < 200) {
    uint8_t flags = buf[1];
    tuning.singleStick = (flags & (1 << 0)) != 0;
    tuning.swapCh1Ch2 = (flags & (1 << 1)) != 0;
    tuning.revLeft = (flags & (1 << 2)) != 0;
    tuning.revRight = (flags & (1 << 3)) != 0;
    tuning.killSwitchSw = (flags & (1 << 4)) != 0;
    tuning.ch1TrimUs = (int16_t)buf[2] - 127;
    tuning.ch2TrimUs = (int16_t)buf[3] - 127;
    tuning.deadbandUs = constrain(buf[4], 0, 50);
    tuning.maxSpeedPct = constrain(buf[5], 20, 100);
    tuning.mixRatioPct = constrain(buf[6], 20, 100);
    tuning.slewRatePct = constrain(buf[7], 1, 100);
    tuning.auxCh3Mode = buf[8] & 0x0F;
    tuning.auxCh4Mode = (buf[8] >> 4) & 0x0F;
  } else if (len == 7 && buf[1] == CMD_TESTER_ID) {
    if (estopActive && buf[2] != 0) return;
    directDriveActive = false; // A teszter (KI is) atveszi a vezerlest, igy KI utan ujra a Futaba iranyit
    tester.mode = constrain(buf[2], 0, 3);
    tester.target = constrain(buf[3], 0, 4);
    tester.pulseUs = (uint16_t)constrain(buf[4], 80, 220) * 10;
    tester.sweepSpeed = constrain(buf[5], 1, 100);
    if (tester.target == 4) {
      if (tester.mode == 3) tester.mode = 1; // D9 TO tiltas (R02)
      tester.pulseUs = constrain(tester.pulseUs, D9_SAFE_MIN_US, D9_SAFE_MAX_US);
    }
  } else if (len == 5 && buf[1] == CMD_BENEDINI_ID) {
    if (estopActive) return;
    uint8_t pos = constrain(buf[2], 1, 12);
    uint8_t act = buf[3];
    activeBenediniPos = pos;
    if (act == 0) {
      benediniHoldActive = false;
      currD8Us = PWM_NEUTRAL_US;
    } else if (act == 1 || act == 11 || act == 12) {
      benediniHoldActive = false;
      currD8Us = ENCODER_PWM_US[pos - 1];
      benediniPulseUntilMs = millis() + 260;
    } else if (act == 2) {
      benediniHoldActive = true;
      currD8Us = ENCODER_PWM_US[pos - 1];
    } else if (act == 10 || act == 13) {
      benediniHoldActive = false;
      currD8Us = PWM_NEUTRAL_US;
    } else if (act == 14) {
      digitalWrite(PIN_D12_TBS5_PROG, HIGH);
      d12ProgPulseUntilMs = millis() + 250;
    }
  } else if (len == 4 && buf[1] == CMD_SYSTEM_ID) {
    uint8_t cmd = buf[2];
    if (cmd == 0) {
      estopActive = false;
    } else if (cmd == 1) {
      forceFailSafe(!estopActive); // Az app a visszaigazolasig ismetli, egyszer szamoljuk
    } else if (cmd == 2) {
      vminVolts = vbatVolts;
    }
  } else if (len == 6 && buf[1] == CMD_DIRECT_DRIVE_ID) {
    if (estopActive) return;
    directDriveActive = true;
    lastDirectDriveMs = lastBtPacketMs;
    directD6Us = (uint16_t)constrain(buf[2], 80, 220) * 10;
    directD7Us = (uint16_t)constrain(buf[3], 80, 220) * 10;
    directD9Us = constrain((uint16_t)buf[4] * 10, D9_SAFE_MIN_US, D9_SAFE_MAX_US);
  }
}

void setup() {
  pinMode(PIN_D12_TBS5_PROG, OUTPUT);
  digitalWrite(PIN_D12_TBS5_PROG, LOW);
  btSerial.begin();
  initRcInputs();

  escLeft.attach(PIN_D6_ESC_LEFT, 800, 2200);
  escRight.attach(PIN_D7_ESC_RIGHT, 800, 2200);
  tbs5Out.attach(PIN_D8_TBS5, 800, 2200);
  turretOut.attach(PIN_D9_TURRET, 800, 2200);

  escLeft.writeMicroseconds(PWM_NEUTRAL_US);
  escRight.writeMicroseconds(PWM_NEUTRAL_US);
  tbs5Out.writeMicroseconds(PWM_NEUTRAL_US);
  turretOut.writeMicroseconds(PWM_NEUTRAL_US);

  lastBtPacketMs = millis();
  lastLoopMs = millis();
}

void loop() {
  while (btSerial.available() > 0) {
    uint8_t b = (uint8_t)btSerial.read();
    if (b == START_BYTE) {
      inFrame = true;
      rxIdx = 0;
      rxBuf[rxIdx++] = b;
    } else if (inFrame) {
      if (rxIdx < sizeof(rxBuf)) {
        rxBuf[rxIdx++] = b;
      }
      if (b == END_BYTE) {
        processFrame(rxBuf, rxIdx);
        inFrame = false;
        rxIdx = 0;
      } else if (rxIdx >= sizeof(rxBuf)) {
        inFrame = false;
        rxIdx = 0;
      }
    }
  }

  uint32_t nowMs = millis();
  float dtSec = (float)(nowMs - lastLoopMs) / 1000.0f;
  if (dtSec < 0.02f) return; // 50 Hz vezerlesi ciklus
  lastLoopMs = nowMs;

  if (d12ProgPulseUntilMs != 0 && nowMs >= d12ProgPulseUntilMs) {
    digitalWrite(PIN_D12_TBS5_PROG, LOW);
    d12ProgPulseUntilMs = 0;
  }

  // Watchdog (R01): aktiv teszt vagy nyomva tartott hang alatt barmely keret (heartbeat is) eletjel,
  // Direct Drive alatt viszont csak friss 203-as keret, kulonben a heartbeat eletben tartana egy beragadt gazt.
  bool btSilent = nowMs - lastBtPacketMs > WATCHDOG_TIMEOUT_MS;
  bool driveStale = nowMs - lastDirectDriveMs > WATCHDOG_TIMEOUT_MS;
  if ((btSilent && (tester.mode != 0 || benediniHoldActive)) || (directDriveActive && driveStale)) {
    forceFailSafe(true);
  }

  uint16_t ch1 = readRcChannelSafe(0);
  uint16_t ch2 = readRcChannelSafe(1);
  uint16_t ch3 = readRcChannelSafe(2);
  uint16_t ch4 = readRcChannelSafe(3);

  bool hwKill = (ch3 < 1200) || tuning.killSwitchSw || estopActive;

  bool neutralNow = hwKill;
  uint16_t targetD6 = PWM_NEUTRAL_US;
  uint16_t targetD7 = PWM_NEUTRAL_US;
  uint16_t targetD9 = PWM_NEUTRAL_US;

  if (!hwKill) {
    if (directDriveActive) {
      targetD6 = directD6Us;
      targetD7 = directD7Us;
      targetD9 = directD9Us;
    } else if (tester.mode != 0) {
      uint16_t testUs = tester.pulseUs;
      if (tester.mode == 1) testUs = PWM_NEUTRAL_US;
      else if (tester.mode == 3) {
        sweepPhase += dtSec * (0.2f + (tester.sweepSpeed / 100.0f) * 2.0f) * 6.28318f;
        testUs = (uint16_t)(1500.0f + sin(sweepPhase) * 400.0f);
      }
      if (tester.target == 0 || tester.target == 1) targetD6 = testUs;
      if (tester.target == 0 || tester.target == 2) targetD7 = testUs;
      if (tester.target == 0 || tester.target == 3) currD8Us = testUs;
      if (tester.target == 4) targetD9 = constrain(testUs, D9_SAFE_MIN_US, D9_SAFE_MAX_US);
    } else if (!rcChannelAlive(0) || !rcChannelAlive(1)) {
      neutralNow = true; // Elveszett Futaba jel
    } else {
      uint16_t inTh = tuning.swapCh1Ch2 ? ch2 : ch1;
      uint16_t inSt = tuning.swapCh1Ch2 ? ch1 : ch2;
      int16_t th = applyDeadbandAndTrim(inTh, tuning.ch1TrimUs, tuning.deadbandUs) - PWM_NEUTRAL_US;
      int16_t st = applyDeadbandAndTrim(inSt, tuning.ch2TrimUs, tuning.deadbandUs) - PWM_NEUTRAL_US;
      float leftD = tuning.singleStick ? (th + st * (tuning.mixRatioPct / 100.0f)) : (float)th;
      float rightD = tuning.singleStick ? (th - st * (tuning.mixRatioPct / 100.0f)) : (float)st;
      float scale = tuning.maxSpeedPct / 100.0f;
      leftD = constrain(leftD, -500.0f, 500.0f) * scale * (tuning.revLeft ? -1.0f : 1.0f);
      rightD = constrain(rightD, -500.0f, 500.0f) * scale * (tuning.revRight ? -1.0f : 1.0f);
      targetD6 = (uint16_t)(PWM_NEUTRAL_US + leftD);
      targetD7 = (uint16_t)(PWM_NEUTRAL_US + rightD);
      if (tuning.auxCh4Mode == 1) {
        targetD9 = constrain(ch4, D9_SAFE_MIN_US, D9_SAFE_MAX_US);
      }
    }
  }

  // Kill switch, VESZSTOP es jelvesztes: rampa nelkul, azonnal 1500 us
  currD6Us = neutralNow ? PWM_NEUTRAL_US : stepSlew(currD6Us, targetD6, tuning.slewRatePct, dtSec);
  currD7Us = neutralNow ? PWM_NEUTRAL_US : stepSlew(currD7Us, targetD7, tuning.slewRatePct, dtSec);
  currD9Us = constrain(targetD9, D9_SAFE_MIN_US, D9_SAFE_MAX_US);

  if (!benediniHoldActive && tester.mode == 0 && nowMs > benediniPulseUntilMs) {
    currD8Us = PWM_NEUTRAL_US;
  }

  escLeft.writeMicroseconds(currD6Us);
  escRight.writeMicroseconds(currD7Us);
  tbs5Out.writeMicroseconds(currD8Us);
  turretOut.writeMicroseconds(currD9Us);

  // A0 akkufeszultseg meres (1:3 feszultsegoszto -> max 15V @ 5V ref, finomithato V_CAL-lal)
  float rawV = (analogRead(PIN_A0_VBAT) / 1023.0f) * 15.0f;
  vbatVolts = vbatVolts * 0.85f + rawV * 0.15f;
  if (vbatVolts < vminVolts && vbatVolts > 3.0f) vminVolts = vbatVolts;

  if (nowMs - lastTelemetryMs >= TELEMETRY_INTERVAL_MS && btSerial.txIdle()) {
    lastTelemetryMs = nowMs;
    btSerial.print("T:"); btSerial.print(ch1); btSerial.print(",");
    btSerial.print(ch2); btSerial.print(",");
    btSerial.print(ch3); btSerial.print(",");
    btSerial.print(ch4);
    btSerial.print(";M:"); btSerial.print(currD6Us); btSerial.print(","); btSerial.print(currD7Us);
    btSerial.print(";V:"); btSerial.print(vbatVolts, 1);
    btSerial.print(";VMIN:"); btSerial.print(vminVolts, 1);
    btSerial.print(";S:"); btSerial.print(tuning.slewRatePct);
    btSerial.print(";B:"); btSerial.print(activeBenediniPos);
    btSerial.print(";FS:"); btSerial.print(failSafeCount);
    btSerial.print(";E:"); btSerial.print(estopActive ? 1 : 0);
    btSerial.print(";VCC:"); btSerial.print(readInternalVccVolts(), 2);
    btSerial.print(";TMP:"); btSerial.print(readInternalTempC());
    btSerial.println(";HZ:50");
  }
}
