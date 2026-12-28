#pragma once
#include <Arduino.h>

// Nem-blokkolo PCINT2 PWM olvaso a D2..D5 (PORTD PD2..PD5) labakhoz (VF-01).
// D2=CH1 (Gaz), D3=CH2 (Kormany), D4=CH3 (Kill Switch), D5=CH4 (Hang/Torony)
volatile uint32_t rcRiseUs[4] = {0, 0, 0, 0};
volatile uint16_t rcPulseUs[4] = {1500, 1500, 1500, 1500};
volatile uint32_t rcLastValidMs[4] = {0, 0, 0, 0};
volatile uint8_t prevPortD = 0;

ISR(PCINT2_vect) {
  uint8_t curr = PIND;
  uint8_t changed = curr ^ prevPortD;
  uint32_t nowUs = micros();
  uint32_t nowMs = millis();

  for (uint8_t ch = 0; ch < 4; ch++) {
    uint8_t mask = (1 << (ch + 2)); // PD2..PD5
    if (changed & mask) {
      if (curr & mask) {
        rcRiseUs[ch] = nowUs;
      } else {
        uint32_t width = nowUs - rcRiseUs[ch];
        if (width >= 850 && width <= 2150) {
          rcPulseUs[ch] = (uint16_t)width;
          rcLastValidMs[ch] = nowMs;
        }
      }
    }
  }
  prevPortD = curr;
}

inline void initRcInputs() {
  for (uint8_t p = 2; p <= 5; p++) {
    pinMode(p, INPUT);
  }
  prevPortD = PIND;
  PCICR |= (1 << PCIE2);
  PCMSK2 |= (1 << PCINT18) | (1 << PCINT19) | (1 << PCINT20) | (1 << PCINT21);
}

inline bool rcChannelAlive(uint8_t ch) {
  noInterrupts();
  uint32_t last = rcLastValidMs[ch];
  interrupts();
  return last != 0 && millis() - last <= 500;
}

inline uint16_t readRcChannelSafe(uint8_t ch) {
  if (ch >= 4) return 1500;
  noInterrupts();
  uint16_t val = rcPulseUs[ch];
  uint32_t age = millis() - rcLastValidMs[ch];
  interrupts();
  if (age > 500) return 1500;
  return constrain(val, 1000, 2000);
}
