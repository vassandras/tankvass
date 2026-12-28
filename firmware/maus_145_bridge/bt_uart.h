#pragma once
#include <Arduino.h>

// Konfliktusmentes 9600 bps 8N1 SoftUART a HC-05-hoz (D10=RX/PB2 PCINT0_vect, D11=TX/PB3).
// Kizarolag a PCINT0_vect vektort hasznalja, igy nem utkozik az rc_input.h PCINT2_vect-jevel!
class BtSoftUart : public Print {
public:
  static constexpr uint16_t BIT_US = 104; // 1e6 / 9600
  static constexpr uint8_t RX_BUF_SIZE = 64;

  void begin(uint32_t) {
    pinMode(10, INPUT_PULLUP);
    pinMode(11, OUTPUT);
    digitalWrite(11, HIGH);
    PCICR |= (1 << PCIE0);
    PCMSK0 |= (1 << PCINT2); // D10 = PB2 = PCINT2
  }

  int available() {
    noInterrupts();
    uint8_t count = (uint8_t)(rxHead - rxTail) & (RX_BUF_SIZE - 1);
    interrupts();
    return count;
  }

  int read() {
    noInterrupts();
    if (rxHead == rxTail) {
      interrupts();
      return -1;
    }
    uint8_t b = rxBuf[rxTail];
    rxTail = (uint8_t)(rxTail + 1) & (RX_BUF_SIZE - 1);
    interrupts();
    return b;
  }

  size_t write(uint8_t b) override {
    uint8_t oldSREG = SREG;
    cli();
    PORTB &= ~(1 << 3); // Start bit LOW (D11 = PB3)
    delayMicroseconds(BIT_US);
    for (uint8_t i = 0; i < 8; i++) {
      if (b & (1 << i)) PORTB |= (1 << 3);
      else PORTB &= ~(1 << 3);
      delayMicroseconds(BIT_US);
    }
    PORTB |= (1 << 3); // Stop bit HIGH
    SREG = oldSREG;    // Megszakitasok (Servo/PCINT2) visszakapcsolasa a stop bit idejere
    delayMicroseconds(BIT_US);
    return 1;
  }

  static inline void handleRxIsr() {
    if (PINB & (1 << 2)) return; // Start bit LOW ellenorzese (D10 = PB2)
    PCMSK0 &= ~(1 << PCINT2);    // Maszkoljuk az elkovetkezo bitek alatt
    delayMicroseconds(BIT_US + BIT_US / 2 - 6);
    uint8_t d = 0;
    for (uint8_t i = 0; i < 8; i++) {
      if (PINB & (1 << 2)) d |= (1 << i);
      delayMicroseconds(BIT_US);
    }
    uint8_t next = (uint8_t)(rxHead + 1) & (RX_BUF_SIZE - 1);
    if (next != rxTail) {
      rxBuf[rxHead] = d;
      rxHead = next;
    }
    PCIFR |= (1 << PCIF0);
    PCMSK0 |= (1 << PCINT2);
  }

private:
  static volatile uint8_t rxBuf[RX_BUF_SIZE];
  static volatile uint8_t rxHead;
  static volatile uint8_t rxTail;
};

volatile uint8_t BtSoftUart::rxBuf[BtSoftUart::RX_BUF_SIZE];
volatile uint8_t BtSoftUart::rxHead = 0;
volatile uint8_t BtSoftUart::rxTail = 0;

ISR(PCINT0_vect) {
  BtSoftUart::handleRxIsr();
}
