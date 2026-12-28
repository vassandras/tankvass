#include <Wire.h>
#include <esp_task_wdt.h>
#include "config.h"
#include "control.h"
#include "phone_link.h"
#include "protocol.h"
#include "rc_capture.h"
#include "sensors.h"

static constexpr int PWM_HZ = 50;
static constexpr int PWM_BITS = 16;

static PhoneLink phone;
static RcCapture rcCapture;

static portMUX_TYPE stateMux = portMUX_INITIALIZER_UNLOCKED;
static control::Controller controller;
static control::RcInput lastRc;
static control::Outputs lastOut;
static float driveVolts = 0.0f, amps[2] = {NAN, NAN}, driveCelsius = NAN; // stateMux vedi

static float vbat = 0.0f, vmin = 0.0f; // 0 = nincs meres
static volatile bool vminReset = false;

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

// Kulon feladat, hogy a lassu Bluetooth-kuldes ne tartsa fel a tularamvedelmet.
static void sensorTask(void *) {
  static Ina226 ina[2] = {Ina226(config::INA226_LEFT_ADDR), Ina226(config::INA226_RIGHT_ADDR)};
  static DriveTemperature temperature;
  for (Ina226 &sensor : ina) sensor.begin();
  temperature.begin();
  uint32_t temperatureMs = millis();
  TickType_t wake = xTaskGetTickCount();
  for (;;) {
    vTaskDelayUntil(&wake, pdMS_TO_TICKS(config::CURRENT_PERIOD_MS));
    float a[2] = {}, v = 0.0f, t = 0.0f;
    bool ampsOk[2] = {ina[0].readAmps(a[0]), ina[1].readAmps(a[1])};
    bool voltsOk = ina[0].readVolts(v);
    bool temperatureDue = millis() - temperatureMs >= config::TEMPERATURE_PERIOD_MS;
    bool temperatureOk = false;
    if (temperatureDue) {
      temperatureMs = millis();
      temperatureOk = temperature.readHottest(t);
    }

    portENTER_CRITICAL(&stateMux);
    uint32_t nowMs = millis();
    for (int i = 0; i < 2; i++) {
      if (ampsOk[i]) controller.setCurrent(i, a[i], nowMs);
      amps[i] = ampsOk[i] ? a[i] : NAN;
    }
    if (voltsOk) controller.setDriveVolts(v, nowMs);
    driveVolts = voltsOk ? v : 0.0f;
    if (temperatureOk) controller.setDriveTemperature(t);
    if (temperatureDue) driveCelsius = temperatureOk ? t : NAN;
    portEXIT_CRITICAL(&stateMux);
  }
}

// Hianyzo meres helyett "-"
static const char *number(char (&buf)[12], float value) {
  if (isnan(value)) return "-";
  snprintf(buf, sizeof buf, "%.1f", value);
  return buf;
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
  portENTER_CRITICAL(&stateMux);
  float v = driveVolts, left = amps[0], right = amps[1], celsius = driveCelsius;
  control::RcInput rc = lastRc;
  control::Outputs out = lastOut;
  int stop = (int)controller.stopReason();
  unsigned fs = controller.failSafeCount();
  int slew = controller.slew(), pos = controller.soundPos();
  portEXIT_CRITICAL(&stateMux);

  if (v < config::DRIVE_OFF_VOLTS) vbat = 0.0f; // Nincs meres vagy ki van kapcsolva a hajtas
  else vbat = vbat > 0.0f ? vbat * 0.85f + v * 0.15f : v;
  if (vminReset) {
    vminReset = false;
    vmin = vbat;
  }
  if (vbat > 0.0f && (vmin == 0.0f || vbat < vmin)) vmin = vbat;
  static float logic = NAN;
  float logicNow = analogReadMilliVolts(pins::LOGIC_BATTERY) / 1000.0f * config::LOGIC_DIVIDER;
  if (logicNow < config::LOGIC_MIN_VOLTS) logic = NAN;
  else logic = isnan(logic) ? logicNow : logic * 0.9f + logicNow * 0.1f;

  char line[200], l[12], r[12], t[12], b[12];
  int n = snprintf(line, sizeof line,
                   "T:%d,%d,%d,%d;M:%d,%d;V:%.1f;VMIN:%.1f;S:%d;B:%d;FS:%u;E:%d;LV:%s;TMP:%d;HZ:%d;F:%d;I:%s,%s;MT:%s\r\n",
                   rc.us[0], rc.us[1], rc.us[2], rc.us[3], out.left, out.right, vbat, vmin, slew, pos, fs,
                   stop != 0 ? 1 : 0, number(b, logic), (int)temperatureRead(), rxHz, stop, number(l, left), number(r, right),
                   number(t, celsius));
  phone.send(line, n);
}

static void onFrame(const uint8_t *data, size_t n) {
  if (n == 4 && data[1] == protocol::SYSTEM && data[2] == 2) vminReset = true;
  portENTER_CRITICAL(&stateMux);
  controller.handleFrame(data, n, millis());
  portEXIT_CRITICAL(&stateMux);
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
  if (xTaskCreatePinnedToCore(sensorTask, "sensors", 4096, nullptr, 2, nullptr, 1) != pdPASS) abort();
  // A lassu Bluetooth-indulas elott mar stabil semleges jel megy az ESC-kre
  phone.begin(onFrame);
}

void loop() {
  static uint32_t lastTelemetryMs = 0;
  uint32_t nowMs = millis();
  phone.poll(nowMs);
  if (nowMs - lastTelemetryMs >= config::TELEMETRY_PERIOD_MS) {
    lastTelemetryMs = nowMs;
    sendTelemetry(nowMs);
  }
  delay(2);
}
