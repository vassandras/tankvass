#include <BluetoothSerial.h>
#include <Wire.h>
#include <esp_task_wdt.h>
#include "config.h"
#include "control.h"
#include "protocol.h"
#include "rc_capture.h"

static constexpr int PWM_HZ = 50;
static constexpr int PWM_BITS = 16;

static BluetoothSerial bt;
static RcCapture rcCapture;
static protocol::FrameParser parser;

static portMUX_TYPE stateMux = portMUX_INITIALIZER_UNLOCKED;
static control::Controller controller;
static control::RcInput lastRc;
static control::Outputs lastOut;

static float vbat = 0.0f, vmin = 0.0f; // 0 = nincs meres

static void writePulse(int pin, int us) { ledcWrite(pin, (uint32_t)us * (1UL << PWM_BITS) / (1000000UL / PWM_HZ)); }

static void applyOutputs(const control::Outputs &o) {
  writePulse(pins::ESC_LEFT, o.left);
  writePulse(pins::ESC_RIGHT, o.right);
  writePulse(pins::TURRET, o.turret);
  writePulse(pins::SPINDLE, o.spindle);
  digitalWrite(pins::OUTPUT_DISABLE, LOW); // Elso semleges impulzusok utan; setup() es reset tiltja
}

// Kulon, magas prioritasu feladat: a Bluetooth es az I2C nem tarthatja fel.
// Ha megall, a watchdog ujraindit, es reset alatt a kulso felhuzas tiltja a kimeneteket.
static void controlTask(void *) {
  ESP_ERROR_CHECK(esp_task_wdt_add(nullptr));
  TickType_t wake = xTaskGetTickCount();
  for (;;) {
    vTaskDelayUntil(&wake, pdMS_TO_TICKS(config::CONTROL_PERIOD_MS));
    control::RcInput rc = rcCapture.read(millis());
    portENTER_CRITICAL(&stateMux);
    control::Outputs out = controller.step(rc, millis());
    lastRc = rc;
    lastOut = out;
    portEXIT_CRITICAL(&stateMux);
    applyOutputs(out);
    esp_task_wdt_reset();
  }
}

static bool readBusVolts(uint8_t addr, float &volts) {
  Wire.beginTransmission(addr);
  Wire.write(0x02); // INA226 bus voltage, 1,25 mV / bit
  if (Wire.endTransmission(false) != 0 || Wire.requestFrom(addr, (uint8_t)2) != 2) return false;
  uint16_t raw = Wire.read() << 8;
  raw |= Wire.read();
  volts = raw * 0.00125f;
  return true;
}

static void sendTelemetry(uint32_t nowMs) {
  static uint32_t rateMs = 0, rateCount = 0;
  static int rxHz = 0;
  if (nowMs - rateMs >= 1000) {
    uint32_t count = rcCapture.pulseCount();
    rxHz = (count - rateCount) * 1000 / (nowMs - rateMs);
    rateCount = count;
    rateMs = nowMs;
  }
  float v = 0.0f;
  bool measured = readBusVolts(config::INA226_LEFT_ADDR, v);
  if (v < config::DRIVE_OFF_VOLTS) vbat = 0.0f; // Nincs meres vagy ki van kapcsolva a hajtas
  else vbat = vbat > 0.0f ? vbat * 0.85f + v * 0.15f : v;
  if (vbat > 0.0f && (vmin == 0.0f || vbat < vmin)) vmin = vbat;
  float vcc = analogReadMilliVolts(pins::SENSE_5V) * 2 / 1000.0f;

  portENTER_CRITICAL(&stateMux);
  if (measured) controller.setDriveVolts(v, nowMs);
  control::RcInput rc = lastRc;
  control::Outputs out = lastOut;
  bool estop = controller.estop();
  unsigned fs = controller.failSafeCount();
  int slew = controller.slew(), pos = controller.soundPos();
  portEXIT_CRITICAL(&stateMux);

  if (!bt.hasClient()) return;
  char line[160];
  int n = snprintf(line, sizeof line,
                   "T:%d,%d,%d,%d;M:%d,%d;V:%.1f;VMIN:%.1f;S:%d;B:%d;FS:%u;E:%d;VCC:%.2f;TMP:%d;HZ:%d\r\n",
                   rc.us[0], rc.us[1], rc.us[2], rc.us[3], out.left, out.right, vbat, vmin, slew, pos, fs,
                   estop ? 1 : 0, vcc, (int)temperatureRead(), rxHz);
  bt.write(reinterpret_cast<const uint8_t *>(line), n);
}

void setup() {
  // Eloszor a tiltas, es csak beallitott semleges jel utan johet engedelyezes
  digitalWrite(pins::OUTPUT_DISABLE, HIGH);
  pinMode(pins::OUTPUT_DISABLE, OUTPUT);
  digitalWrite(pins::OUTPUT_DISABLE, HIGH);
  for (int pin : {pins::ESC_LEFT, pins::ESC_RIGHT, pins::TURRET, pins::SPINDLE}) {
    if (!ledcAttach(pin, PWM_HZ, PWM_BITS)) abort();
    writePulse(pin, control::NEUTRAL);
  }
  rcCapture.begin();
  Wire.begin(pins::I2C_SDA, pins::I2C_SCL, 400000);
  Wire.setTimeOut(5);

  esp_task_wdt_config_t wdt = {};
  wdt.timeout_ms = config::TASK_WATCHDOG_MS;
  wdt.trigger_panic = true;
  esp_err_t err = esp_task_wdt_reconfigure(&wdt);
  if (err == ESP_ERR_INVALID_STATE) err = esp_task_wdt_init(&wdt);
  ESP_ERROR_CHECK(err);
  if (xTaskCreatePinnedToCore(controlTask, "control", 4096, nullptr, configMAX_PRIORITIES - 5, nullptr, 1) != pdPASS) abort();
  // A lassu Bluetooth-indulas elott mar stabil semleges jel megy az ESC-kre
  bt.begin(config::BT_NAME);
}

void loop() {
  static uint32_t lastTelemetryMs = 0;
  while (bt.available() > 0) {
    if (!parser.push((uint8_t)bt.read())) continue;
    if (parser.size() == 4 && parser.data()[1] == protocol::SYSTEM && parser.data()[2] == 2) vmin = vbat;
    portENTER_CRITICAL(&stateMux);
    controller.handleFrame(parser.data(), parser.size(), millis());
    portEXIT_CRITICAL(&stateMux);
  }
  uint32_t nowMs = millis();
  if (nowMs - lastTelemetryMs >= config::TELEMETRY_PERIOD_MS) {
    lastTelemetryMs = nowMs;
    sendTelemetry(nowMs);
  }
  delay(2);
}
