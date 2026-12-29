#pragma once
#include "config.h"

// Az akku simitott feszultsege es a legutobbi nullazas ota mert legkisebb erteke. 0 = nincs meres.
class BatteryMeter {
public:
  void update(float volts) {
    if (volts < config::BATTERY_MIN_VOLTS) {
      volts_ = 0.0f;
      return;
    }
    volts_ = volts_ > 0.0f ? volts_ * 0.85f + volts * 0.15f : volts;
    if (min_ == 0.0f || volts_ < min_) min_ = volts_;
  }
  void resetMin() { min_ = volts_; }
  float volts() const { return volts_; }
  float min() const { return min_; }

private:
  float volts_ = 0.0f, min_ = 0.0f;
};
