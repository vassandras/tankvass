#pragma once
#include <Arduino.h>
#include <BluetoothSerial.h>
#include <Preferences.h>
#include <esp_gap_bt_api.h>
#include "config.h"
#include "phone_gate.h"
#include "protocol.h"

// Bluetooth SPP kapcsolat a tulajdonos telefonnal.
class PhoneLink {
public:
  using FrameHandler = void (*)(const uint8_t *, size_t);

  // A handler a Bluetooth-feladatbol fut
  void begin(FrameHandler handler) {
    handler_ = handler;
    pinMode(pins::PAIRING_BUTTON, INPUT_PULLUP);
    prefs_.begin("phone", false);
    gate_ = PhoneGate(savedOwner_ = prefs_.getULong64("owner", 0));

    // Kijelzo nelkul a Bluetooth-verem minden parositast maga fogad el, a vedelem ezert a
    // csatlakozasnal van. Az tudja megkerulni, aki a tulajdonos telefon cimet hamisitja.
    bt_.enableSSP();
    bt_.onConnect([this](const BTAddress &a) {
      Lock lock;
      gate_.onConnect(toKey(a));
    });
    bt_.onPeerData([this](const BTAddress &a, const uint8_t *data, size_t n) {
      {
        Lock lock;
        if (!gate_.isOwner(toKey(a))) return;
      }
      for (size_t i = 0; i < n; i++)
        if (parser_.push(data[i])) handler_(parser_.data(), parser_.size());
    });
    if (!bt_.begin(config::BT_NAME)) abort(); // Ujraindul; addig a kimenet tiltva
    updateVisibility();
  }

  // A loop()-bol hivando
  void poll(uint32_t nowMs) {
    if (digitalRead(pins::PAIRING_BUTTON) == HIGH) {
      pressedMs_ = nowMs;
      handled_ = false;
    } else if (!handled_ && nowMs - pressedMs_ >= config::PAIRING_HOLD_MS) {
      handled_ = true;
      forgetOwner();
    }

    uint64_t owner = currentOwner();
    if (owner != savedOwner_) {
      prefs_.putULong64("owner", owner);
      savedOwner_ = owner;
      updateVisibility();
    }
    for (const BTAddress &a : bt_.peers()) {
      // Epp most is csatlakozhatott az elso telefon, ezert friss tulajdonos kell
      uint64_t now = currentOwner();
      if (now == 0 || toKey(a) == now) continue;
      bt_.disconnect(a);
      bt_.deleteBond(a);
    }
  }

  void send(const char *line, size_t n) {
    uint64_t owner = currentOwner();
    for (const BTAddress &a : bt_.peers())
      if (toKey(a) == owner) bt_.writeTo(a, reinterpret_cast<const uint8_t *>(line), n);
  }

private:
  struct Lock {
    Lock() { portENTER_CRITICAL(&mux_); }
    ~Lock() { portEXIT_CRITICAL(&mux_); }
  };

  static uint64_t toKey(const BTAddress &a) {
    uint64_t key = 0;
    memcpy(&key, a.data(), 6);
    return key;
  }

  uint64_t currentOwner() {
    Lock lock;
    return gate_.owner();
  }

  void forgetOwner() {
    bt_.disconnect();
    bt_.deleteAllBonds();
    Lock lock;
    gate_.clear();
  }

  // A mar parositott telefon lathatatlanul is eleri a tankot
  void updateVisibility() {
    bool open = currentOwner() == 0;
    esp_bt_gap_set_scan_mode(ESP_BT_CONNECTABLE, open ? ESP_BT_GENERAL_DISCOVERABLE : ESP_BT_NON_DISCOVERABLE);
  }

  static portMUX_TYPE mux_;
  BluetoothSerial bt_;
  Preferences prefs_;
  PhoneGate gate_;
  protocol::FrameParser parser_;
  FrameHandler handler_ = nullptr;
  uint64_t savedOwner_ = 0;
  uint32_t pressedMs_ = 0;
  bool handled_ = false;
};

portMUX_TYPE PhoneLink::mux_ = portMUX_INITIALIZER_UNLOCKED;
