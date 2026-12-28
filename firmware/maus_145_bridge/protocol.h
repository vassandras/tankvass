#pragma once
#include <Arduino.h>

// Panzer VIII Maus "145" — Kanonikus Protokoll SSOT (v6 + D7/D17)
static const uint8_t START_BYTE = 255;
static const uint8_t END_BYTE = 254;
static const uint8_t CMD_TESTER_ID = 200;
static const uint8_t CMD_BENEDINI_ID = 201;
static const uint8_t CMD_SYSTEM_ID = 202;
static const uint8_t CMD_DIRECT_DRIVE_ID = 203;

static const uint16_t PWM_NEUTRAL_US = 1500;
static const uint16_t PWM_MIN_US = 1000;
static const uint16_t PWM_MAX_US = 2000;
static const uint16_t D9_SAFE_MIN_US = 1400;
static const uint16_t D9_SAFE_MAX_US = 1600;
static const uint32_t WATCHDOG_TIMEOUT_MS = 500;
static const uint32_t TELEMETRY_INTERVAL_MS = 150; // ~95 bajtos sor 9600 bps-en ~100 ms

struct TuningState {
  bool singleStick = true;
  bool swapCh1Ch2 = false;
  bool revLeft = false;
  bool revRight = false;
  bool killSwitchSw = false;
  int16_t ch1TrimUs = 0;
  int16_t ch2TrimUs = 0;
  uint8_t deadbandUs = 25;
  uint8_t maxSpeedPct = 35;
  uint8_t mixRatioPct = 65;
  uint8_t slewRatePct = 25;
  uint8_t auxCh3Mode = 0;
  uint8_t auxCh4Mode = 0;
};

struct TesterState {
  uint8_t mode = 0;      // 0=KI, 1=N, 2=M, 3=TO
  uint8_t target = 0;    // 0=Mind, 1=D6, 2=D7, 3=D8, 4=D9
  uint16_t pulseUs = 1500;
  uint8_t sweepSpeed = 40;
};
