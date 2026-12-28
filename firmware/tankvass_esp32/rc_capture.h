#pragma once
#include <Arduino.h>
#include <driver/mcpwm_cap.h>
#include "config.h"
#include "control.h"

// Futaba impulzusok hardveres idobelyeggel (MCPWM capture), igy a Bluetooth terhelese nem rontja a merest.
class RcCapture {
public:
  void begin() {
    // Az ESP32-n csoportonkent 3 capture csatorna van
    mcpwm_cap_timer_handle_t timers[2];
    for (int g = 0; g < 2; g++) {
      mcpwm_capture_timer_config_t tc = {};
      tc.group_id = g;
      tc.clk_src = MCPWM_CAPTURE_CLK_SRC_DEFAULT;
      ESP_ERROR_CHECK(mcpwm_new_capture_timer(&tc, &timers[g]));
      ESP_ERROR_CHECK(mcpwm_capture_timer_get_resolution(timers[g], &resolutionHz_));
    }
    for (int i = 0; i < 4; i++) {
      mcpwm_capture_channel_config_t cc = {};
      cc.gpio_num = static_cast<decltype(cc.gpio_num)>(pins::RC[i]);
      cc.prescale = 1;
      cc.flags.pos_edge = true;
      cc.flags.neg_edge = true;
      mcpwm_cap_channel_handle_t ch;
      ESP_ERROR_CHECK(mcpwm_new_capture_channel(timers[i / 3], &cc, &ch));
      mcpwm_capture_event_callbacks_t cb = {};
      cb.on_cap = onEdge;
      channels_[i].ticksPerUs = resolutionHz_ / 1000000;
      ESP_ERROR_CHECK(mcpwm_capture_channel_register_event_callbacks(ch, &cb, &channels_[i]));
      ESP_ERROR_CHECK(mcpwm_capture_channel_enable(ch));
    }
    for (auto t : timers) {
      ESP_ERROR_CHECK(mcpwm_capture_timer_enable(t));
      ESP_ERROR_CHECK(mcpwm_capture_timer_start(t));
    }
  }

  control::RcInput read(uint32_t nowMs) {
    control::RcInput in;
    for (int i = 0; i < 4; i++) {
      portENTER_CRITICAL(&mux_);
      Channel c = channels_[i];
      portEXIT_CRITICAL(&mux_);
      in.alive[i] = c.valid && nowMs - c.lastMs <= config::RC_TIMEOUT_MS;
      if (in.alive[i]) in.us[i] = control::clampi(c.us, 1000, 2000);
    }
    return in;
  }

  // CH1 impulzusainak szama indulas ota, a valodi vevofrekvencia szamitasahoz
  uint32_t pulseCount() const { return channels_[0].count; }

private:
  struct Channel {
    uint32_t rise, lastMs, count, ticksPerUs;
    int us;
    bool high, valid;
  };

  static bool IRAM_ATTR onEdge(mcpwm_cap_channel_handle_t, const mcpwm_capture_event_data_t *e, void *arg) {
    Channel &c = *static_cast<Channel *>(arg);
    portENTER_CRITICAL_ISR(&mux_);
    if (e->cap_edge == MCPWM_CAP_EDGE_POS) {
      c.rise = e->cap_value;
      c.high = true;
    } else if (c.high) {
      c.high = false;
      uint32_t us = (e->cap_value - c.rise) / c.ticksPerUs;
      if (us >= 850 && us <= 2150) {
        c.us = us;
        c.lastMs = millis();
        c.count = c.count + 1;
        c.valid = true;
      }
    }
    portEXIT_CRITICAL_ISR(&mux_);
    return false;
  }

  static portMUX_TYPE mux_;
  Channel channels_[4] = {};
  uint32_t resolutionHz_ = 0;
};

portMUX_TYPE RcCapture::mux_ = portMUX_INITIALIZER_UNLOCKED;
