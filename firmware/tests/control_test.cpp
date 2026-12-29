// g++ -std=c++17 -Wall -Wextra -Werror firmware/tests/control_test.cpp -o control_test && ./control_test
#include <cstdio>
#include <cstdlib>
#include <initializer_list>
#include <vector>
#include "../tankvass_esp32/battery.h"
#include "../tankvass_esp32/control.h"
#include "../tankvass_esp32/phone_gate.h"

using namespace control;

static int failures = 0;
#define CHECK(c) do { if (!(c)) { printf("  HIBA %s:%d  %s\n", __func__, __LINE__, #c); failures++; } } while (0)

struct Rig {
  Controller c;
  RcInput rc;
  uint32_t t = 0;
  Outputs o;
  int minL = 9999, maxL = 0;
  explicit Rig(bool withRc = true) {
    for (bool &a : rc.alive) a = withRc;
    run(1500); // Elesites
  }
  void send(std::initializer_list<int> b) {
    std::vector<uint8_t> v(b.begin(), b.end());
    c.handleFrame(v.data(), v.size(), t);
  }
  void run(int ms) {
    minL = 9999; maxL = 0;
    for (int i = 0; i < ms; i += 10) {
      t += 10;
      o = c.step(rc, t);
      if (o.left < minL) minL = o.left;
      if (o.left > maxL) maxL = o.left;
    }
  }
  void fullSpeed() { send({255, 1, 127, 127, 25, 100, 65, 100, 0, 254}); }
  bool stopped() const { return o.left == NEUTRAL && o.right == NEUTRAL && o.turret == NEUTRAL; }
};

static void bootsNeutralAndArmsAfterHold() {
  Controller c;
  RcInput rc;
  for (bool &a : rc.alive) a = true;
  rc.us[0] = 2000;
  for (uint32_t t = 10; t < 3000; t += 10) {
    Outputs o = c.step(rc, t);
    CHECK(o.left == NEUTRAL && o.right == NEUTRAL); // Bekapcsolaskor kitolt karral sem indul
  }
}
static void drivesAndRespectsMaxSpeed() {
  Rig r;
  r.rc.us[0] = 2000;
  r.run(3000);
  CHECK(r.o.left == 1675 && r.o.right == 1675); // Gyari 35%
  r.fullSpeed();
  r.run(3000);
  CHECK(r.o.left == NEUTRAL + MAX_THROW);
}
static void rampLimitsAcceleration() {
  Rig r;
  r.send({255, 1, 127, 127, 25, 100, 65, 25, 0, 254});
  r.rc.us[0] = 2000;
  r.run(100);
  CHECK(r.o.left > 1530 && r.o.left < 1570); // 570 us/s
}
static void everyStopIsImmediate() {
  for (int how = 0; how < 4; how++) {
    Rig r;
    r.fullSpeed();
    r.rc.us[0] = 2000;
    r.run(2000);
    CHECK(r.o.left == NEUTRAL + MAX_THROW);
    if (how == 0) r.send({255, 202, 1, 254});
    if (how == 1) r.rc.us[2] = 1000;
    if (how == 2) r.rc.alive[0] = false;
    if (how == 3) r.send({255, 17, 127, 127, 25, 100, 65, 100, 0, 254});
    r.run(10);
    CHECK(r.stopped());
    r.run(3000);
    CHECK(r.stopped());
  }
}
static void restartNeedsReleasedSticks() {
  Rig r;
  r.fullSpeed();
  r.rc.us[0] = 2000;
  r.run(1000);
  r.rc.us[2] = 1000;
  r.run(100);
  r.rc.us[2] = 1500;
  r.run(3000);
  CHECK(r.stopped());
  r.rc.us[0] = 1500;
  r.run(20);
  r.rc.us[0] = 2000;
  r.run(1000);
  CHECK(r.o.left == NEUTRAL + MAX_THROW);
}
static void reverseWaitsForNeutralHold() {
  Rig r;
  r.fullSpeed();
  r.rc.us[0] = 2000;
  r.run(1000);
  r.rc.us[0] = 1000;
  uint32_t firstNeutral = 0, firstReverse = 0;
  for (int i = 0; i < 500 && !firstReverse; i++) {
    r.run(10);
    if (r.o.left == NEUTRAL && !firstNeutral) firstNeutral = r.t;
    if (r.o.left < NEUTRAL) firstReverse = r.t;
  }
  CHECK(firstNeutral && firstReverse - firstNeutral >= config::REVERSE_NEUTRAL_HOLD_MS - 10);
  r.run(1000);
  CHECK(r.o.left == NEUTRAL - MAX_THROW);
  Rig still; // Allo helyzetbol nincs varakozas, igy helyben fordulhat
  still.fullSpeed();
  still.rc.us[1] = 2000;
  still.run(300);
  CHECK(still.o.left > NEUTRAL && still.o.right < NEUTRAL);
}
static void estopIgnoresCommandsUntilReleased() {
  Rig r;
  r.send({255, 202, 1, 254});
  r.send({255, 202, 1, 254});
  CHECK(r.c.estop() && r.c.failSafeCount() == 1);
  r.send({255, 203, 170, 170, 150, 254});
  r.send({255, 200, 2, 0, 170, 40, 254});
  r.run(100);
  CHECK(r.stopped());
  r.send({255, 202, 0, 254});
  CHECK(!r.c.estop());
}
static void heartbeatDoesNotKeepStaleDriveAlive() {
  Rig r;
  for (int i = 0; i < 8; i++) { r.send({255, 203, 165, 165, 150, 254}); r.run(100); }
  CHECK(r.o.left == 1650);
  for (int i = 0; i < 3; i++) { r.send({255, 202, 3, 254}); r.run(200); }
  CHECK(r.stopped() && r.c.estop());
}
static void testerNeedsHeartbeat() {
  Rig r;
  r.send({255, 200, 2, 1, 160, 40, 254});
  for (int i = 0; i < 8; i++) { r.send({255, 202, 3, 254}); r.run(250); }
  CHECK(r.o.left == 1600 && r.o.right == NEUTRAL && !r.c.estop());
  r.run(520);
  CHECK(r.stopped() && r.c.estop());
}
static void testerOffReturnsControlToRc() {
  Rig r;
  r.send({255, 203, 150, 150, 150, 254});
  r.run(100);
  r.send({255, 200, 0, 0, 150, 40, 254});
  r.rc.us[0] = 1500;
  r.run(20);
  r.rc.us[0] = 2000;
  r.run(1000);
  CHECK(r.o.left > 1600);
}
static void turretStaysInSafeRange() {
  Rig r;
  r.send({255, 200, 2, 4, 220, 40, 254});
  r.run(50);
  CHECK(r.o.turret == TURRET_MAX && r.o.spindle == NEUTRAL);
  r.send({255, 200, 3, 4, 220, 100, 254});
  r.run(50);
  CHECK(r.o.turret == NEUTRAL);
}
static void worksWithoutReceiverButLossStopsEverything() {
  Rig r(false);
  for (int i = 0; i < 5; i++) { r.send({255, 203, 160, 160, 150, 254}); r.run(100); }
  CHECK(r.o.left == 1600);
  Rig s;
  for (int i = 0; i < 5; i++) { s.send({255, 203, 160, 160, 150, 254}); s.run(100); }
  for (bool &a : s.rc.alive) a = false;
  s.send({255, 203, 160, 160, 150, 254});
  s.run(10);
  CHECK(s.stopped());
}
static void noModeExceedsOutputCeiling() {
  Rig r;
  r.fullSpeed();
  for (int i = 0; i < 20; i++) { r.send({255, 203, 220, 220, 150, 254}); r.run(100); }
  CHECK(r.o.left == NEUTRAL + MAX_THROW);
  r.send({255, 200, 2, 1, 80, 40, 254});
  for (int i = 0; i < 20; i++) { r.send({255, 202, 3, 254}); r.run(250); }
  CHECK(r.o.left == NEUTRAL - MAX_THROW);
}
static void drivePowerUpHoldsNeutralUntilCommandReleased() {
  for (int source = 0; source < 3; source++) {
    Rig r;
    r.c.setDriveVolts(0.0f, r.t);
    auto command = [&](int x10) {
      if (source == 0) r.rc.us[0] = x10 * 10;
      if (source == 1) r.send({255, 203, x10, x10, 150, 254});
      if (source == 2) r.send({255, 200, 2, 0, x10, 40, 254});
    };
    for (int i = 0; i < 20; i++) { command(170); r.run(100); CHECK(r.stopped()); }
    r.c.setDriveVolts(7.4f, r.t); // 2S
    for (int i = 0; i < 20; i++) { command(170); r.run(100); CHECK(r.stopped()); }
    for (int i = 0; i < 3; i++) { command(150); r.run(100); }
    for (int i = 0; i < 5; i++) { command(170); r.c.setDriveVolts(4.5f, r.t); r.run(100); }
    CHECK(r.o.left > NEUTRAL); // Rovid feszultsegeses nem allitja le
  }
}
static void killedAppCommandNeedsRelease() {
  Rig r;
  for (int i = 0; i < 5; i++) { r.send({255, 203, 160, 160, 150, 254}); r.run(100); }
  r.rc.us[2] = 1000;
  r.send({255, 203, 160, 160, 150, 254});
  r.run(100);
  r.rc.us[2] = 1500;
  for (int i = 0; i < 10; i++) { r.send({255, 203, 160, 160, 150, 254}); r.run(100); }
  CHECK(r.stopped());
}
static void parserResyncsAfterNoise() {
  protocol::FrameParser p;
  int frames = 0;
  for (int b : {7, 254, 255, 202, 255, 202, 1, 254, 255, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 254, 255, 202, 3, 254})
    if (p.push((uint8_t)b)) { frames++; CHECK(p.size() == 4 && p.data()[1] == 202); }
  CHECK(frames == 2);
}
static void sustainedOvercurrentStops() {
  for (int side = 0; side < 2; side++) {
    Rig r;
    r.rc.us[0] = 2000;
    auto feed = [&](float amps, int ms) {
      for (int i = 0; i < ms; i += 50) { r.c.setCurrent(side, amps, r.t); r.c.setCurrent(1 - side, 5, r.t); r.run(50); }
    };
    feed(25, 2000);
    for (int i = 0; i < 5; i++) { feed(80, 400); feed(10, 100); } // Rovid indulasi csucs
    CHECK(!r.c.estop() && r.o.left > NEUTRAL);
    feed(-31, 700); // Forditva bekotott sonttel is
    CHECK(r.stopped() && r.c.stopReason() == StopReason::OVERCURRENT);
    r.send({255, 202, 1, 254});
    CHECK(r.c.stopReason() == StopReason::OVERCURRENT);
    r.send({255, 202, 0, 254});
    CHECK(!r.c.estop());
  }
}
static void lostCurrentSensorStops() {
  Rig r;
  r.c.setCurrent(1, 5, r.t);
  r.run(900);
  CHECK(!r.c.estop());
  r.run(200);
  CHECK(r.c.stopReason() == StopReason::CURRENT_SENSOR_LOST);
}
static void overheatStopsUntilCool() {
  Rig r;
  r.c.setDriveTemperature(69);
  CHECK(!r.c.estop());
  r.c.setDriveTemperature(71);
  CHECK(r.c.stopReason() == StopReason::OVERHEAT);
  r.send({255, 202, 0, 254});
  r.c.setDriveTemperature(71);
  CHECK(r.c.estop());
}
static void onlyFirstPhoneIsAccepted() {
  PhoneGate g;
  CHECK(g.pairingOpen() && !g.isOwner(0) && !g.isOwner(7));
  CHECK(g.onConnect(7) && !g.pairingOpen());
  CHECK(!g.onConnect(8) && !g.isOwner(8) && g.isOwner(7));
  CHECK(!PhoneGate(7).onConnect(8)); // Ujrainditas utan is
  g.clear();
  CHECK(!g.isOwner(7) && g.onConnect(8));
}
static void survivesMillisWrap() {
  Controller c;
  RcInput rc;
  for (bool &a : rc.alive) a = true;
  uint32_t t = 0xFFFFFFFFu - 3000;
  Outputs o;
  for (int i = 0; i < 200; i++) o = c.step(rc, t += 10);
  rc.us[0] = 2000;
  for (int i = 0; i < 400; i++) o = c.step(rc, t += 10);
  CHECK(o.left == 1675 && !c.estop());
}

static void batteryTracksLowestUntilReset() {
  BatteryMeter b;
  b.update(0.2f); // USB-rol, akku nelkul
  CHECK(b.volts() == 0.0f && b.min() == 0.0f);
  b.update(12.4f);
  for (int i = 0; i < 50; i++) b.update(10.0f);
  for (int i = 0; i < 50; i++) b.update(12.0f);
  CHECK(b.volts() > 11.9f && b.min() < 10.1f);
  b.update(0.0f); // Lehuzott akku nem irja felul a mert legkisebbet
  CHECK(b.volts() == 0.0f && b.min() > 9.9f);
  b.update(12.0f);
  b.resetMin();
  CHECK(b.min() == 12.0f);
}
static void trimNeverMovesAStandingTank() {
  Rig r;
  r.send({255, 1, 227, 227, 25, 60, 100, 100, 0, 254}); // Mindket korrekcio +100 us
  r.run(3000);
  CHECK(r.o.left == NEUTRAL && r.o.right == NEUTRAL);
  r.send({255, 1, 127, 227, 25, 60, 100, 100, 0, 254});
  r.rc.us[0] = 1700;
  r.run(3000);
  CHECK(r.o.left == 1680 && r.o.right == 1560);
}

int main() {
  bootsNeutralAndArmsAfterHold();
  drivesAndRespectsMaxSpeed();
  rampLimitsAcceleration();
  everyStopIsImmediate();
  restartNeedsReleasedSticks();
  reverseWaitsForNeutralHold();
  estopIgnoresCommandsUntilReleased();
  heartbeatDoesNotKeepStaleDriveAlive();
  testerNeedsHeartbeat();
  testerOffReturnsControlToRc();
  turretStaysInSafeRange();
  worksWithoutReceiverButLossStopsEverything();
  noModeExceedsOutputCeiling();
  drivePowerUpHoldsNeutralUntilCommandReleased();
  killedAppCommandNeedsRelease();
  parserResyncsAfterNoise();
  sustainedOvercurrentStops();
  lostCurrentSensorStops();
  overheatStopsUntilCool();
  onlyFirstPhoneIsAccepted();
  survivesMillisWrap();
  batteryTracksLowestUntilReset();
  trimNeverMovesAStandingTank();
  printf(failures ? "SIKERTELEN: %d hiba\n" : "SIKERES: 23 teszt\n", failures);
  return failures != 0;
}
