#pragma once
#include <stdint.h>

// Labkiosztas: eredeti ESP32 (WROOM-32). Hardveren meg nem igazolt terv, 2026-12-28.
namespace pins {
constexpr int RC[4] = {34, 35, 33, 27}; // Futaba CH1..CH4, BSS138 szintilleszton at
constexpr int ESC_LEFT = 25;            // 74HCT125-on at
constexpr int ESC_RIGHT = 26;
constexpr int TURRET = 23;
constexpr int SPINDLE = 13;
constexpr int OUTPUT_DISABLE = 4;       // 74HCT125 /OE: LOW = engedelyezve. Kulso felhuzas: reset es lefagyas alatt tilt
constexpr int PAIRING_BUTTON = 0;       // Az ESP32-lap BOOT gombja
constexpr int I2C_SDA = 21;
constexpr int I2C_SCL = 22;
constexpr int SENSE_5V = 32;            // 10k + 10k oszto
}

namespace config {
constexpr char BT_NAME[] = "TankVass";
constexpr uint32_t PAIRING_HOLD_MS = 3000; // Ennyi gombnyomas torli a parositott telefont
constexpr uint8_t INA226_LEFT_ADDR = 0x40;

constexpr uint32_t CONTROL_PERIOD_MS = 10;
constexpr uint32_t TELEMETRY_PERIOD_MS = 100;
constexpr uint32_t TASK_WATCHDOG_MS = 500;

constexpr uint32_t LINK_TIMEOUT_MS = 500;       // App eletjel / friss Direct Drive
constexpr uint32_t RC_TIMEOUT_MS = 500;

// A motor KV-ja ismeretlen (3000..5000): ennel nagyobb gazt az app 100%-a sem adhat ki.
// Csak a KV megmerese utan emelheto.
constexpr int OUTPUT_CEILING_PCT = 60;

// ESC-fuggo ertekek: padteszten kell igazolni!
// Elore utan ennyi semleges kell a tolatashoz. Kozvetlen tolatasra allitott ESC-nel 0:
// ekkor varakozas nelkul, de tovabbra is rampaval halad at a semlegesen.
constexpr uint32_t REVERSE_NEUTRAL_HOLD_MS = 2000;
constexpr uint32_t ARM_NEUTRAL_MS = 1000;          // Indulas es a hajtas bekapcsolasa utan ennyi semleges az ESC-nek

// Hajtasakku jelenlete a bal INA226 alapjan (2S es 3S eseten is jo hiszterezis)
constexpr float DRIVE_ON_VOLTS = 5.0f;
constexpr float DRIVE_OFF_VOLTS = 4.0f;
}
