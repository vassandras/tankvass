#pragma once
#include <math.h>
#include <stddef.h>
#include <stdint.h>
#include "config.h"
#include "protocol.h"

// Hardverfuggetlen vezerlesi es biztonsagi logika. PC-n tesztelve: firmware/tests/control_test.cpp
namespace control {
constexpr int NEUTRAL = 1500;
constexpr int TURRET_MIN = 1400, TURRET_MAX = 1600; // R02
constexpr int STICK_NEUTRAL_WINDOW = 60;
constexpr int KILL_BELOW = 1200;
constexpr int MAX_THROW = 500 * config::OUTPUT_CEILING_PCT / 100; // Oldalankent, minden vezerlesi modban

inline int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

struct RcInput {
  int us[4] = {NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL};
  bool alive[4] = {};
};

struct Outputs {
  int left = NEUTRAL, right = NEUTRAL, turret = NEUTRAL, spindle = NEUTRAL;
};

// A telemetria F: mezoje; az app StopReason tipusaval egyezik
enum class StopReason : uint8_t { NONE = 0, LINK_LOST = 1, APP = 2, OVERCURRENT = 3, OVERHEAT = 4, CURRENT_SENSOR_LOST = 5 };

struct Tuning {
  bool singleStick = true, swapSticks = false, revLeft = false, revRight = false, softKill = false;
  int trim1 = 0, trim2 = 0, deadband = 25, maxSpeed = 35, mixRatio = 65, slew = 25;
  bool ch4Turret = false;
};

// Egy lanctalp: gazrampa es iranyvaltas-vedelem.
class Track {
public:
  int step(int target, int slewPct, uint32_t nowMs, float dt) {
    target = clampi(target, NEUTRAL - MAX_THROW, NEUTRAL + MAX_THROW);
    if (us_ > NEUTRAL) {
      wasForward_ = true;
      lastForwardMs_ = nowMs;
    }
    // Az ESC eloremenetbol hatra adott gazra fekez; tolatni csak kitartott semleges utan tud.
    if (target < NEUTRAL && wasForward_ && nowMs - lastForwardMs_ < config::REVERSE_NEUTRAL_HOLD_MS) target = NEUTRAL;
    float maxStep = (120.0f + slewPct * 18.0f) * dt;
    float diff = target - us_;
    us_ = fabsf(diff) <= maxStep ? target : us_ + (diff > 0 ? maxStep : -maxStep);
    return us();
  }
  void stop() { us_ = NEUTRAL; }
  int us() const { return (int)lroundf(us_); }

private:
  float us_ = NEUTRAL;
  bool wasForward_ = false;
  uint32_t lastForwardMs_ = 0;
};

class Controller {
public:
  void handleFrame(const uint8_t *f, size_t n, uint32_t nowMs) {
    if (n < 4 || f[0] != protocol::START || f[n - 1] != protocol::END) return;
    lastFrameMs_ = nowMs;
    if (n == 10 && f[1] < protocol::TESTER) {
      tuning_.singleStick = f[1] & 1;
      tuning_.swapSticks = f[1] & 2;
      tuning_.revLeft = f[1] & 4;
      tuning_.revRight = f[1] & 8;
      tuning_.softKill = f[1] & 16;
      tuning_.trim1 = clampi(f[2] - 127, -100, 100);
      tuning_.trim2 = clampi(f[3] - 127, -100, 100);
      tuning_.deadband = clampi(f[4], 0, 50);
      tuning_.maxSpeed = clampi(f[5], 20, 100);
      tuning_.mixRatio = clampi(f[6], 20, 100);
      tuning_.slew = clampi(f[7], 1, 100);
      tuning_.ch4Turret = (f[8] >> 4) == 1;
    } else if (n == 7 && f[1] == protocol::TESTER) {
      if (estop() && f[2] != 0) return;
      direct_ = false;
      testerMode_ = clampi(f[2], 0, 3);
      testerTarget_ = clampi(f[3], 0, 4);
      testerUs_ = clampi(f[4], 80, 220) * 10;
      sweepSpeed_ = clampi(f[5], 1, 100);
      if (testerTarget_ == 4 && testerMode_ == 3) testerMode_ = 1; // R02: a torony nem sopor
    } else if (n == 5 && f[1] == protocol::SOUND) {
      if (estop() && f[3] != 0) return;
      soundPos_ = clampi(f[2], 1, 12);
      soundHold_ = f[3] == 2;
    } else if (n == 4 && f[1] == protocol::SYSTEM) {
      if (f[2] == 0) reason_ = StopReason::NONE;
      if (f[2] == 1) latchEstop(StopReason::APP);
    } else if (n == 6 && f[1] == protocol::DIRECT_DRIVE) {
      if (estop()) return;
      testerMode_ = 0;
      direct_ = true;
      lastDirectMs_ = nowMs;
      directLeft_ = clampi(f[2], 80, 220) * 10;
      directRight_ = clampi(f[3], 80, 220) * 10;
      directTurret_ = f[4] * 10;
    }
  }

  // Csak sikeres INA226-olvasaskor hivando. Meres nelkul a hajtas bekapcsoltnak szamit.
  void setDriveVolts(float volts, uint32_t nowMs) {
    bool on = volts > (driveOn_ ? config::DRIVE_OFF_VOLTS : config::DRIVE_ON_VOLTS);
    if (on && !driveOn_) rearm(nowMs);
    driveOn_ = on;
  }

  // side: 0 = bal, 1 = jobb. Csak sikeres olvasaskor hivando.
  void setCurrent(int side, float amps, uint32_t nowMs) {
    CurrentWatch &w = current_[side];
    w.seen = true;
    w.lastMs = nowMs;
    if (fabsf(amps) <= config::MAX_AMPS_PER_SIDE) {
      w.over = false;
    } else if (!w.over) {
      w.over = true;
      w.overSinceMs = nowMs;
    } else if (nowMs - w.overSinceMs >= config::OVERCURRENT_MS) {
      latchEstop(StopReason::OVERCURRENT);
    }
  }

  void setDriveTemperature(float celsius) {
    if (celsius > config::MAX_DRIVE_CELSIUS) latchEstop(StopReason::OVERHEAT);
  }

  Outputs step(const RcInput &rc, uint32_t nowMs) {
    float dt = started_ ? (nowMs - lastStepMs_) / 1000.0f : 0.0f;
    if (dt > 0.05f) dt = 0.05f; // Akadozas utan se ugorjon a rampa
    lastStepMs_ = nowMs;
    if (!started_) rearm(nowMs);
    started_ = true;

    // R01: teszt es tartott hang alatt barmely keret eletjel, Direct Drive-hoz friss 203-as keret kell.
    bool linkLost = nowMs - lastFrameMs_ > config::LINK_TIMEOUT_MS;
    bool directStale = nowMs - lastDirectMs_ > config::LINK_TIMEOUT_MS;
    if ((linkLost && (testerMode_ != 0 || soundHold_)) || (direct_ && directStale)) latchEstop(StopReason::LINK_LOST);
    for (const CurrentWatch &w : current_)
      if (w.seen && nowMs - w.lastMs > config::CURRENT_LOST_MS) latchEstop(StopReason::CURRENT_SENSOR_LOST);

    bool rcOk = rc.alive[0] && rc.alive[1] && rc.alive[2];
    if (rcOk) rcSeen_ = true;
    bool killed = rc.alive[2] && rc.us[2] < KILL_BELOW;
    // Vevo nelkul (padteszt) az app vezerelhet; ha mar volt vevo, a kiesese mindent leallit.
    bool safe = estop() || tuning_.softKill || killed || (rcSeen_ && !rcOk);
    if (nowMs - armStartMs_ >= config::ARM_NEUTRAL_MS) armed_ = true;
    // Leallaskor is folyamatos 1500 us megy ki: a jelvesztesre adott ESC-valasz ismeretlen.
    if (safe || !armed_ || !driveOn_) {
      released_ = false;
      left_.stop();
      right_.stop();
      return publish(NEUTRAL);
    }

    int l = NEUTRAL, r = NEUTRAL, turret = NEUTRAL;
    bool commandNeutral = true;
    if (direct_) {
      l = directLeft_;
      r = directRight_;
      turret = directTurret_;
      commandNeutral = nearNeutral(l) && nearNeutral(r);
    } else if (testerMode_ != 0) {
      int t = testerPulse(dt);
      if (testerTarget_ == 0 || testerTarget_ == 1) l = t;
      if (testerTarget_ == 0 || testerTarget_ == 2) r = t;
      if (testerTarget_ == 4) turret = t;
      commandNeutral = nearNeutral(l) && nearNeutral(r);
    } else if (rcOk) {
      mix(rc, l, r);
      commandNeutral = nearNeutral(rc.us[0]) && nearNeutral(rc.us[1]);
      if (tuning_.ch4Turret && rc.alive[3]) turret = rc.us[3];
    }
    // Leallas utan barmely forrasbol csak semleges parancs utan indulhat ujra
    if (commandNeutral) released_ = true;
    if (!released_) l = r = NEUTRAL;
    left_.step(l, tuning_.slew, nowMs, dt);
    right_.step(r, tuning_.slew, nowMs, dt);
    return publish(turret);
  }

  bool estop() const { return reason_ != StopReason::NONE; }
  StopReason stopReason() const { return reason_; }
  bool driveOn() const { return driveOn_; }
  uint32_t failSafeCount() const { return failSafes_; }
  int slew() const { return tuning_.slew; }
  int soundPos() const { return soundPos_; }
  bool soundHold() const { return soundHold_; }

private:
  struct CurrentWatch {
    bool seen = false, over = false;
    uint32_t lastMs = 0, overSinceMs = 0;
  };

  static bool nearNeutral(int us) { return us >= NEUTRAL - STICK_NEUTRAL_WINDOW && us <= NEUTRAL + STICK_NEUTRAL_WINDOW; }

  // Az elso ok marad meg a feloldasig
  void latchEstop(StopReason reason) {
    if (!estop()) {
      failSafes_++;
      reason_ = reason;
    }
    testerMode_ = 0;
    direct_ = false;
    soundHold_ = false;
  }

  void rearm(uint32_t nowMs) {
    armed_ = false;
    armStartMs_ = nowMs;
    testerMode_ = 0; // A sopro teszt maga is athalad a semlegesen, ezert ujra kell inditani
  }

  Outputs publish(int turret) {
    out_.left = left_.us();
    out_.right = right_.us();
    out_.turret = clampi(turret, TURRET_MIN, TURRET_MAX);
    out_.spindle = NEUTRAL; // A vegallasok bekoteseig nem mozdulhat
    return out_;
  }

  int testerPulse(float dt) {
    if (testerMode_ == 1) return NEUTRAL;
    if (testerMode_ == 2) return testerUs_;
    sweepPhase_ = fmodf(sweepPhase_ + dt * (0.2f + sweepSpeed_ / 50.0f) * 6.28318f, 6.28318f);
    return NEUTRAL + (int)(sinf(sweepPhase_) * 400.0f);
  }

  bool centered(int us) const {
    int d = us - NEUTRAL;
    return d >= -tuning_.deadband && d <= tuning_.deadband;
  }

  int stick(int us, int trim) const {
    return clampi((centered(us) ? 0 : us - NEUTRAL) + trim, -500, 500);
  }

  void mix(const RcInput &rc, int &l, int &r) const {
    // Kozepen allo karoknal a korrekcio sem mozdithatja meg a tankot
    if (centered(rc.us[0]) && centered(rc.us[1])) {
      l = r = NEUTRAL;
      return;
    }
    int th = stick(rc.us[tuning_.swapSticks ? 1 : 0], tuning_.trim1);
    int st = stick(rc.us[tuning_.swapSticks ? 0 : 1], tuning_.trim2);
    int turn = st * tuning_.mixRatio / 100;
    int dl = clampi(tuning_.singleStick ? th + turn : th, -500, 500) * tuning_.maxSpeed / 100;
    int dr = clampi(tuning_.singleStick ? th - turn : st, -500, 500) * tuning_.maxSpeed / 100;
    l = NEUTRAL + (tuning_.revLeft ? -dl : dl);
    r = NEUTRAL + (tuning_.revRight ? -dr : dr);
  }

  Tuning tuning_;
  Track left_, right_;
  Outputs out_;
  CurrentWatch current_[2];
  StopReason reason_ = StopReason::NONE;
  bool started_ = false, direct_ = false, soundHold_ = false;
  bool rcSeen_ = false, released_ = false, armed_ = false, driveOn_ = true;
  int testerMode_ = 0, testerTarget_ = 0, testerUs_ = NEUTRAL, sweepSpeed_ = 40;
  int directLeft_ = NEUTRAL, directRight_ = NEUTRAL, directTurret_ = NEUTRAL, soundPos_ = 1;
  float sweepPhase_ = 0;
  uint32_t failSafes_ = 0;
  uint32_t lastStepMs_ = 0, lastFrameMs_ = 0, lastDirectMs_ = 0, armStartMs_ = 0;
};
}
