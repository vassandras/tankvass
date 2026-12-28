#pragma once
#include <Arduino.h>

#if F_CPU != 16000000L
#error "A BtSoftUart 16 MHz-es orajelre van meretezve (Uno / Nano 5 V)."
#endif

// Nem blokkolo, full-duplex 9600 bps 8N1 UART a HC-05-hoz (D10=RX/PB2, D11=TX/PB3).
// A biteket a Timer2 utemezi (OC2A = vetel, OC2B = kuldes), ezert egyetlen ISR sem tart
// egy bitidonel hosszabban, es a Servo (Timer1) meg az rc_input.h (PCINT2) idozitese pontos marad.
// A D3/D11 hardveres PWM es a tone() emiatt nem hasznalhato.
class BtSoftUart : public Print {
public:
  static constexpr uint8_t BIT_TICKS = 208; // 104 us, 2 MHz-es Timer2 (F_CPU / 8)
  static constexpr uint8_t RX_BUF_SIZE = 64;
  static constexpr uint8_t TX_BUF_SIZE = 128;

  void begin() {
    pinMode(10, INPUT_PULLUP);
    pinMode(11, OUTPUT);
    digitalWrite(11, HIGH);
    uint8_t oldSREG = SREG;
    cli();
    TIMSK2 = 0;
    TCCR2A = 0;          // Normal mod, OC2A/OC2B lab lekapcsolva
    TCCR2B = _BV(CS21);  // F_CPU / 8
    PCMSK0 |= _BV(PCINT2);
    PCIFR = _BV(PCIF0);
    PCICR |= _BV(PCIE0);
    SREG = oldSREG;
  }

  int available() const { return (uint8_t)(rxHead - rxTail) & (RX_BUF_SIZE - 1); }

  int read() {
    if (rxHead == rxTail) return -1;
    uint8_t b = rxBuf[rxTail];
    rxTail = (uint8_t)(rxTail + 1) & (RX_BUF_SIZE - 1);
    return b;
  }

  bool txIdle() const { return !txActive; }

  // Sosem var: tele puffernel eldobja a bajtot es 0-t ad vissza.
  size_t write(uint8_t b) override {
    uint8_t next = (uint8_t)(txHead + 1) & (TX_BUF_SIZE - 1);
    if (next == txTail) return 0;
    txBuf[txHead] = b;
    uint8_t oldSREG = SREG;
    cli();
    txHead = next;
    if (!txActive) {
      txActive = true;
      txBit = 0;
      OCR2B = TCNT2 + BIT_TICKS;
      TIFR2 = _BV(OCF2B);
      TIMSK2 |= _BV(OCIE2B);
    }
    SREG = oldSREG;
    return 1;
  }
  using Print::write;

  // Start bit lefuto ele: innentol a Timer2 mintavetelez a bitek kozepen.
  static inline void onStartEdge() {
    if (PINB & _BV(2)) return;
    OCR2A = TCNT2 + BIT_TICKS / 2;
    TIFR2 = _BV(OCF2A);
    TIMSK2 |= _BV(OCIE2A);
    PCMSK0 &= ~_BV(PCINT2);
    rxBit = 0;
  }

  static inline void onRxSample() {
    bool high = PINB & _BV(2);
    OCR2A += BIT_TICKS;
    if (rxBit == 0) {
      if (high) { rearmRx(); return; } // Zajtuske, nem start bit
    } else if (rxBit <= 8) {
      rxShift >>= 1;
      if (high) rxShift |= 0x80;
    } else {
      if (high) { // Csak ervenyes stop bittel fogadjuk el a bajtot
        uint8_t next = (uint8_t)(rxHead + 1) & (RX_BUF_SIZE - 1);
        if (next != rxTail) {
          rxBuf[rxHead] = rxShift;
          rxHead = next;
        }
      }
      rearmRx();
      return;
    }
    rxBit++;
  }

  static inline void onTxTick() {
    OCR2B += BIT_TICKS;
    if (txBit == 0) {
      if (txHead == txTail) {
        TIMSK2 &= ~_BV(OCIE2B);
        txActive = false;
        return;
      }
      txShift = txBuf[txTail];
      txTail = (uint8_t)(txTail + 1) & (TX_BUF_SIZE - 1);
      PORTB &= ~_BV(3);
      txBit = 1;
    } else if (txBit <= 8) {
      if (txShift & 1) PORTB |= _BV(3);
      else PORTB &= ~_BV(3);
      txShift >>= 1;
      txBit++;
    } else {
      PORTB |= _BV(3);
      txBit = 0;
    }
  }

private:
  static inline void rearmRx() {
    TIMSK2 &= ~_BV(OCIE2A);
    PCIFR = _BV(PCIF0);
    PCMSK0 |= _BV(PCINT2);
  }

  static volatile uint8_t rxBuf[RX_BUF_SIZE];
  static volatile uint8_t rxHead, rxTail, rxBit, rxShift;
  static volatile uint8_t txBuf[TX_BUF_SIZE];
  static volatile uint8_t txHead, txTail, txBit, txShift;
  static volatile bool txActive;
};

volatile uint8_t BtSoftUart::rxBuf[BtSoftUart::RX_BUF_SIZE];
volatile uint8_t BtSoftUart::rxHead = 0;
volatile uint8_t BtSoftUart::rxTail = 0;
volatile uint8_t BtSoftUart::rxBit = 0;
volatile uint8_t BtSoftUart::rxShift = 0;
volatile uint8_t BtSoftUart::txBuf[BtSoftUart::TX_BUF_SIZE];
volatile uint8_t BtSoftUart::txHead = 0;
volatile uint8_t BtSoftUart::txTail = 0;
volatile uint8_t BtSoftUart::txBit = 0;
volatile uint8_t BtSoftUart::txShift = 0;
volatile bool BtSoftUart::txActive = false;

ISR(PCINT0_vect) { BtSoftUart::onStartEdge(); }
ISR(TIMER2_COMPA_vect) { BtSoftUart::onRxSample(); }
ISR(TIMER2_COMPB_vect) { BtSoftUart::onTxTick(); }
