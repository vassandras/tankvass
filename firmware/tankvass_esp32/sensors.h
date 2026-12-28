#pragma once
#include <Arduino.h>
#include <DallasTemperature.h>
#include <OneWire.h>
#include <Wire.h>
#include "config.h"

// INA226 arammero kulso sonttel. A modul gyari 0,1 ohmos sontjet ki kell forrasztani!
class Ina226 {
public:
  explicit Ina226(uint8_t address) : address_(address) {}

  bool begin() {
    Wire.beginTransmission(address_);
    Wire.write(0x00);
    Wire.write(0x45); // 16 meres atlaga, 1,1 ms + 1,1 ms, folyamatos: 35 ms-onkent uj ertek
    Wire.write(0x27);
    return Wire.endTransmission() == 0;
  }
  bool readAmps(float &amps) {
    uint16_t raw;
    if (!readRegister(0x01, raw)) return false;
    amps = (int16_t)raw * 2.5e-6f / config::SHUNT_OHMS;
    return true;
  }
  bool readVolts(float &volts) {
    uint16_t raw;
    if (!readRegister(0x02, raw)) return false;
    volts = raw * 1.25e-3f;
    return true;
  }

private:
  bool readRegister(uint8_t reg, uint16_t &value) {
    Wire.beginTransmission(address_);
    Wire.write(reg);
    if (Wire.endTransmission(false) != 0 || Wire.requestFrom(address_, (uint8_t)2) != 2) return false;
    uint8_t high = Wire.read();
    value = high << 8 | (uint8_t)Wire.read();
    return true;
  }
  uint8_t address_;
};

// A motorokra es ESC-kre szerelt DS18B20 homerok kozul a legmelegebb. Igy nem kell oket azonositani.
class DriveTemperature {
public:
  void begin() {
    bus_.begin();
    bus_.setWaitForConversion(false);
    bus_.requestTemperatures();
  }
  // Legalabb 750 ms-onkent hivhato: az elozo merest olvassa ki, majd ujat indit
  bool readHottest(float &celsius) {
    bool found = false;
    for (int i = 0; i < bus_.getDeviceCount(); i++) {
      float t = bus_.getTempCByIndex(i);
      if (t == DEVICE_DISCONNECTED_C || t == 85.0f) continue; // 85: bekapcsolasi alapertek, nem meres
      if (!found || t > celsius) celsius = t;
      found = true;
    }
    bus_.requestTemperatures();
    return found;
  }

private:
  OneWire wire_{pins::TEMPERATURE};
  DallasTemperature bus_{&wire_};
};
