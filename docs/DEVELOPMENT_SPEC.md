# Fejlesztési Specifikáció — Panzer VIII Maus „145” (Android App & Arduino Firmware)

Ez a dokumentum a **Panzer VIII Maus „145” — Fleet Monitoring Dashboard & Teszter** natív Android alkalmazás (`android/`) és az Arduino Uno/Nano firmware (`firmware/`) implementációs szintű műszaki specifikációja.
Alapja a `v6.docx` kanonikus műszaki SSOT, a `v2.html` UX-referencia, a [ROADMAP.md](file:///e:/Dev/AppVass/ROADMAP.md) (`D1–D16`, `HW-01..05`) és az [AGENTS.md](file:///e:/Dev/AppVass/AGENTS.md) (`R01–R18`).

---

## 1. Rendszerarchitektúra & Monorepo Modulstruktúra

### 1.1. Android (`android/`) — Kotlin + Jetpack Compose + Material 3
- **Célplatform:** `minSdk 26` (Android 8.0+) / `targetSdk 35`, 100% offline (`R10`), MVVM / UDF egyirányú adatfolyam `StateFlow`-val (`R08`).
- **Csomagstruktúra (`hu.maus145`):**

| Csomag | Fő osztályok / fájlok | Felelősség |
|---|---|---|
| `protocol/` | `MausProtocol`, `ProtocolFrames`, `TelemetryParser` | Bináris `255..254` parancs-enkódolás, `0–253` payload clamping (`R07`), `T:...;VMIN:...` hibamentes ASCII parsing |
| `transport/` | `TankTransport`, `BluetoothSppTransport`, `SimulatorTankTransport` | Absztrakt kommunikációs réteg (`R05`), `Dispatchers.IO` RFCOMM socket + 60 FPS fizikai szimulátor |
| `domain/` | `TankController`, `SafetyGuard`, `BatteryEstimator`, `SmartRoutines` | `VÉSZSTOP`, `D9` clamp, `SLEW_RATE` és mixer számítás, akku `%`, `Torony Home` / `Auto menet` / `Auto lövés` / `Pre-Flight` |
| `data/` | `SettingsRepository` (`DataStore`) | Gyári + `1` Egyéni profil, `V_CAL`, akkukémia, `D9` Home mód, pipálható kapcsolási ellenőrzőlista |
| `ui/theme/` | `MausTheme`, `MausColors`, `MausTypography` | Aurora Dark (`#121314`) / Light (`#F4F5F7`) tokenek, Deep Petrol (`#03494E`), Steel Cyan (`#5E8D9C`), `tabular-nums` |
| `ui/components/` | `TopStatusBar`, `TankScene`, `PwmOscilloscopeCanvas`, `CockpitGauges`, `WiringGuideSheet` | Tartós felső állapotsáv, térbeli E-100 (WebView, csak megjelenít), 50 Hz PWM szkóp, Kapcsolási segédlet |
| `ui/screens/` | `HomeScreen`, `SettingsScreen`, `DriveScreen`, `SoundTestScreen`, `ProgrammingScreen` (`ServicePanel`, `ServoTester`) | Az 5 kanonikus nézet, a Telepítésen belül a Szerviz füllel |
| `android/tankview/` | `tank.js` (three.js) | A térbeli modell forrása; `npm ci && npm run build` az `assets/tank/tankview.js` fájlba építi |

### 1.2. Firmware (`firmware/maus_145_bridge/`)
- `maus_145_bridge.ino`: fő vezérlőhurok (`20 ms` / `50 Hz` PWM ciklus + nem-blokkoló soros feldolgozás).
- `protocol.h`: közös konstansok (`START_BYTE = 255`, `END_BYTE = 254`, `CMD_TESTER = 200`, `CMD_BENEDINI = 201`, `CMD_SYS = 202`, javasolt `CMD_DIRECT = 203`).
- `rc_input.h`: nem-blokkoló `PCINT2` (`D2–D5`) PWM él-detektálás (`micros()`).
- `mixer.h` & `failsafe.h`: `Deadband`, `Trim`, egykaros/kétkaros keverés, `MAX_SPD`, `SLEW_RATE` rámpa és `500 ms` kommunikációs watchdog.

---

## 2. Kanonikus Protokoll SSOT (`9600 bps, 8N1`)

Minden App → Arduino csomag **`START_BYTE = 255`** bájttal kezdődik és **`END_BYTE = 254`** bájttal zárul. Payload bájt értéke kizárólag **`0..253`** lehet (`R07`).

### 2.1. Finomhangolás (`10 B`)
`[255, MIX_MODE_FLAGS, CH1_TRIM, CH2_TRIM, DEADBAND, MAX_SPD, MIX_RATIO, SLEW_RATE, AUX_CH3_CH4_CFG, 254]`
- **`MIX_MODE_FLAGS` (`0..253`):**
  - `Bit 0`: `1` = Egykaros differenciál (`CH1 ± CH2`), `0` = Kétkaros független.
  - `Bit 1`: `CH1 / CH2` bemenet-csere (`1` = cserélve).
  - `Bit 2`: Bal lánctalp (`D6`) irányfordítás (`1` = fordított).
  - `Bit 3`: Jobb lánctalp (`D7`) irányfordítás (`1` = fordított).
  - `Bit 4`: Szoftveres Kill Switch aktív (`1` = tiltva / `1500 µs`).
- **`CH1_TRIM`, `CH2_TRIM` (`0..253`, közép `127`):** `byte = (127 + trimUs).coerceIn(27, 227)` (`-100..+100 µs` → `1 bájt = 1 µs`).
- **`DEADBAND`:** `0..50` (`µs`); **`MAX_SPD`:** `20..100` (`%`); **`MIX_RATIO`:** `20..100` (`%`); **`SLEW_RATE`:** `1..100` (`%`).
- **`AUX_CH3_CH4_CFG` (`0..253`):** alsó 4 bit = `CH3` (`0` = Kill Switch `< 1200 µs`, `1` = Fail-Safe + Arm); felső 4 bit = `CH4` (`0` = TBS5 Hangtrigger `D8`, `1` = Torony/Orsó `D9`).

### 2.2. Szervoteszter `EK2-0939` (`7 B`)
`[255, 200, TESTER_MODE, TARGET_OUTPUT, PULSE_X10US, SWEEP_SPD, 254]`
- **`TESTER_MODE`:** `0 = KI`, `1 = N (1500 µs)`, `2 = M (Kézi)`, `3 = TO (Auto Sweep)`.
- **`TARGET_OUTPUT`:** `0 = Mind (D6+D7+D8)`, `1 = D6 Bal ESC`, `2 = D7 Jobb ESC`, `3 = D8 TBS5`, `4 = D9 Torony/Orsó`.
- **`PULSE_X10US`:** `80..220` (`800..2200 µs`; `D9` védelem aktív állapotban `140..160`). **`SWEEP_SPD`:** `1..100`.

### 2.3. Benedini TBS5 II Trigger / Prog (`5 B`)
`[255, 201, ENCODER_POS, ACTION_CODE, 254]`
- **`ENCODER_POS`:** `1..12` (`Pos 1` Motor, `Pos 2` Gázfröccs, `Pos 3` Ágyú, `Pos 4` Torony, `Pos 5` MG-34, `Pos 11` Vol+, `Pos 12` Vol−).
- **`ACTION_CODE`:** `0 = Stop/Release`, `1 = Trigger`, `2 = Hold Start`, `10 = Teach Neutral (1500 µs)`, `11 = Teach Next/Step`, `12 = Teach Skip Sound`, `13 = Readjustment`.

### 2.4. Rendszerparancs / VÉSZSTOP (`4 B`)
`[255, 202, SYS_CMD, 254]`
- `0` = `VÉSZSTOP` feloldás
- `1` = `VÉSZSTOP` aktiválás (azonnali `1500 µs` a `D6/D7/D9`-en, `EK2 = KI`, aktív Hold leáll)
- `2` = `VMIN Reset` (Arduino oldali mélypont-tároló visszaállítása aktuális `VBAT`-ra) (`D17`)
- `3` = `Heartbeat / Ping` (watchdog életben tartása aktív munkamenetben) (`D17`)

### 2.5. Direct Drive / Auto-Override (`6 B`, `D17` SSOT)
`[255, 203, D6_X10US, D7_X10US, D9_X10US, 254]`
- `D6_X10US`, `D7_X10US`: `80..220` (`800..2200 µs`); `D9_X10US`: `140..160` (`1400..1600 µs`).
- Csak `500 ms` kommunikációs watchdoggal aktív (az éles `Auto menet` emelt lánctalpas padteszthez és a `Pre-Flight` öndiagnosztikához).
- A watchdogot csak friss `203`-as keret táplálja, a Heartbeat nem; a tartott értéket az app `100–150 ms`-onként ismétli.

### 2.6. Telemetria (`Arduino → App`, ASCII sor)
`T:ch1,ch2,ch3,ch4;M:d6,d7;V:vbat;VMIN:vmin;S:slew;B:pos;FS:cnt\n`
- Példa: `T:1500,1502,1000,2000;M:1500,1500;V:12.4;VMIN:11.8;S:2;B:3;FS:0`
- Opcionális mezők a sor végén: `E:0|1` = vezérlő oldali VÉSZSTOP visszaigazolás. Az app a `202` VÉSZSTOP keretet `100 ms`-onként ismétli, amíg `E:1` nem érkezik, és `E:1` esetén akkor is VÉSZSTOP-ba lép, ha azt a vezérlő indította.
- Az ESP32 további mezői: `F:` = leállás oka (`0` nincs, `1` kapcsolatvesztés, `2` app, `3` túláram, `4` túlmelegedés, `5` árammérő kiesése), `I:bal,jobb` = áram (A), `MT:` = legmelegebb hajtásszenzor (°C), `D:0|1` = kap-e áramot a hajtás a főkapcsoló után, `BO:1` = feszültségesés miatt újraindult (a VMIN nullázása nyugtázza). A `V:` és a `VMIN:` az egyetlen 3S akku a GPIO32-ről. Hiányzó mérés: `-`.
- A `TelemetryParser` minden hibás/csonka sort eldob (számláltan naplózza), és soha nem dob kezeletlen kivételt (`R07`, `R09`).

---

## 3. Adatmodell & Perzisztencia (`StateFlow` + `DataStore`)

- **`TankSettings`:** `profileId` (`INDOOR | OUTDOOR | CUSTOM`), `mixMode`, `swapCh1Ch2`, `revLeft`, `revRight`, `mixRatio (20..100)`, `maxSpeed (20..100)`, `slewRate (1..100)`, `deadband (0..50)`, `ch1Trim (-100..100)`, `ch2Trim (-100..100)`, `auxCh3`, `auxCh4`. Automatikus szinkron elengedéskor / `200 ms` debounce-szal (`D8`).
- **`BatteryConfig`:** `chemistry` (`LIPO_3S` [alapérték, 9,6–12,6 V, riasztás `< 10,5 V` / `< 9,5 V`], `LIPO_2S` [6,4–8,4 V, riasztás `< 7,0 V` / `< 6,4 V`], `PB_12V` [10,5–12,8 V], `NIMH_10S` [10,0–14,0 V]), `vCalFactor` (`0.85..1.15`, multiméteres `A0` korrekció).
- **`TurretHomeConfig`:** `mode` (`SERVO_1500 | TIMED_SPINDLE`), `estimatedDeg`, `spindleRateDegPerSec`.
- **`ConnectionHealth`:** `mode` (`SIMULATOR | HC05_LIVE`), `status`, `lastPacketAgeMs` (`> 500 ms` sárga figyelmeztetés, `> 1500 ms` piros kapcsolatvesztés + Fail-Safe).
- **`Ek2State`, `BenediniState`, `SmartRoutineState`, `WiringChecklistState` (`DataStore`)** és **`EventLogEntry`** (RAM max. `200` sor + Android CSV export `D9`).

---

## 4. UI/UX Képernyő- és Navigációs Specifikáció

- **Téma (`R11`):** Dark (`#121314`, `#1B1E21`, `#23272B`) & Light (`#F4F5F7`, `#FFFFFF`, `#E7EBEE`), akcentusok `#03494E` / `#5E8D9C`, állapotok `#47C993`/`#167A52`, `#E5A93C`/`#B36B00`, `#F05A5A`/`#C92A2A`. Min. `48 dp` érintési felület, `tabular-nums`.
- **Adaptív elrendezés (`R12`):**
  - Telefon (`< 600 dp`): 2 soros kompakt `TopStatusBar` (`1. sor`: `145` + `HC-05/SZIM` + Téma + piros `VÉSZSTOP`; `2. sor`: `VBAT` + `%` • `VMIN` • `GND` • `ms`) + alsó `NavigationBar` (`5` menüpont).
  - Tablet (`≥ 600 dp`): 1 soros `TopStatusBar` + bal oldali `NavigationRail` + többoszlopos kártyarács.
- **5 kanonikus nézet + segédletek:**
  1. `Áttekintés`: robbantott, forgatható E-100, a részekre koppintva élő adatok (hiányzó szenzornál „Nincs adat”), `Vezetés indítása`.
  2. `Beállítások`: Profilok (`Beltéri 35%`, `Kültéri 60%`, `Egyéni`), keverés, 3000 KV védelem (`MAX_SPD`, `SLEW_RATE`), `Aux CH3/CH4`, `V_CAL` + akkukémia, `D9 Torony Home` mód.
  3. `Vezérlés`: fekvő, teljes képernyős nézet két botkormánnyal. Adatút: botkormány → `PhoneSticks` → `MausProtocol` (`203`) → szimulátor → telemetria → kijelzés. Éles módban a botkormányok tiltva vannak, a Futaba vezet.
  4. `Hang`: `Pos 1–5`, `Pos 11 Vol+`, `Pos 12 Vol−` (haptikus + vizuális/UART visszajelzés), Hold biztonság, `1–12` Encoder monitor, UART csomag-előnézet.
  5. `Telepítés`: `#1–#3` Paraméter-asszisztens LED-villanás szimulátorral, 4 lépéses Betanító varázsló (`Pos 1–5` + `6–10` skip + `Readjustment`), **Beállítási segédlet** (Futaba `FASST 7CH`, TBS5 `Prog` LED-kódok, **MODELCRAFT ESC gázút-kalibráció `1500/2000/1000 µs`**, 3000 KV / `D9` protokoll). **Szerviz** fül: `EK2-0939` tesztelő (`D9` `1400–1600 µs` korláttal), próbák, hibaszimuláció, **Kapcsolási segédlet**, eseménynapló + CSV.

---

## 5. Hardverbiztonsági & Életciklus Mátrix (`R01–R05`)

| Esemény | Android reakció | Arduino reakció |
|---|---|---|
| **`VÉSZSTOP (1500 µs)` gomb** | `EK2 = KI`, aktív Hold & okos funkciók stop, `[255, 202, 1, 254]` küldése, piros banner | `D6 = D7 = D9 = 1500 µs`, `EK2 = KI`, `FS` állapot |
| **`Lifecycle.Event.ON_STOP`** | Aktív tesztmód (`EK2`) és `Auto menet` azonnali leállítása, `1500 µs` küldése | Ha nincs új csomag `500 ms`-ig → watchdog Fail-Safe |
| **BT socket `IOException` / `> 1500 ms` csend** | Piros kapcsolatvesztés banner, helyi tesztmód `KI`, újracsatlakozás felajánlása | `500 ms` watchdog lejár → `D6 = D7 = D9 = 1500 µs` |
| **`VMIN < 10,5 V` / `< 9,5 V`** | `< 10,5 V` sárga figyelmeztetés; `< 9,5 V` piros brownout banner + naplóbejegyzés | `VMIN` mélypont rögzítése és jelentése a telemetria sorban |
| **`D9` kiválasztása / `TO` kísérlet** | `N = 1500 µs` reset, `1400–1600 µs` clamp BE, figyelmeztető banner, `TO` alapból tiltva | `D9` kimenet szigorúan `1400–1600 µs` közé clampelve |
| **Hold gomb `onCancel` / `pointerUp`** | Garantált `[255, 201, pos, 0, 254]` küldése | `D8` visszaáll `1500 µs` nyugalmi szintre |
| **Éles `Auto menet`** | Kizárólag *„Emelt lánctalpas padteszt”* dialógus után, max. `35% MAX_SPD` | `500 ms` watchdog védi a `203`-as Direct Drive módot |

---

## 6. Arduino Firmware Architektúra (`firmware/maus_145_bridge`)

- **RC bemenet (`D2–D5`):** Tilos a blokkoló `pulseIn()`! `PCINT2_vect` megszakítással (`PORTD`) mérjük a `CH1–CH4` felfutó/lefutó éleket (`micros()`), `1000–2000 µs` érvényességi szűréssel.
- **Kimenetek (`D6–D9`):** `50 Hz` (`20 ms`) frissítési ciklus, `SLEW_RATE` rámpa `D6`/`D7`-en, `D9` szoftveres `1400–1600 µs` korlát.
- **`A0` Feszültségmérés:** Mozgóátlag-szűrés (pl. 16 minta), `VBAT` és munkamenet-minimum `VMIN` számítása.

---

## 7. Tesztelési & Verifikációs Terv (`R15`)

- **Android JUnit unit tesztek (kötelező):** `MausProtocolTest` (keret-hosszak, `254/255` ütközés-tiltás, trim/clamping határok), `TelemetryParserTest` (helyes, csonka, zajos, üres sorok), `TankMixerAndSlewTest` (egykaros/kétkaros, fordítás, `MAX_SPD`, `SLEW_RATE`), `SafetyGuardTest` (`VÉSZSTOP`, `D9` clamp, `ON_STOP`), `BatteryEstimatorTest` (`3S LiPo`/`12 V Pb`/`NiMH` % és `V_CAL`).
- **Build & UI kapu:** `.\gradlew.bat testDebugUnitTest; .\gradlew.bat lintDebug; .\gradlew.bat assembleDebug` + Compose UI tesztek.
- **Firmware:** `arduino-cli compile --fqbn arduino:avr:uno firmware/maus_145_bridge` (ha `arduino-cli` elérhető).

---

## 8. Feltárt Vakfoltok (`VF-01..VF-07`) & Nyitott Kérdések

### 8.1. Szoftveres és integrációs vakfoltok (`VF-01..VF-07`)

| Azon. | Súlyosság | Feltárt vakfolt / kockázat | Javasolt megoldás |
|---|---|---|---|
| **`VF-01`** | **Kritikus** | **Arduino Uno/Nano Timer & Interrupt ütközés:** A `SoftwareSerial` (`D10/D11`) hosszú ideig tiltja a megszakításokat bájtátvitel közben, ami a `Servo.h`-nál (`Timer1`) szervó-rángást (*jitter*) okozhat a `D6/D7/D9` kimeneteken, a `pulseIn()` pedig `20 ms`-onként blokkolná a soros vételt. | RC olvasáshoz nem-blokkoló `PCINT2` (`D2–D5`) kötelező; a soros porthoz `NeoSWSerial` (vagy dedikált `HardwareSerial` kapcsolóval), a PWM-hez pedig hardveres vagy jitter-mentes időzítés kell. |
| **`VF-02`** | **Magas** | **Y-elágazás & `Teach` szinkron:** A `D6/D7` kimenetek Y-kábellel mennek az ESC-kre és a TBS5 `Speed 1/2`-re. Így `EK2-0939` `D6/D7` padtesztkor a TBS5 II is motorhangot ad; a `5. Programozás` 2–3. Teach lépésénél pedig tisztázni kell, hogy a fizikai Futaba gázkar vagy az app állítsa-e a `D6/D7` jelet. | Teach 2–3. lépésben az app figyelmeztesse a felhasználót, vagy kínáljon opcionális `D6/D7` tesztjel-generálást (`1560 µs` / max `MAX_SPD`) a gázkar mozgatása helyett. |
| **`VF-03`** | **Magas** | **Független `D6 + D7` parancs hiánya a `v6` 3 alaptípusában:** A `v6` `EK2-0939` (`200`) keret azonos jelet küld `Mind`-re vagy egy kimenetre, így az éles `Auto menet` ívmenetéhez és a `Pre-Flight` teszthez nincs független `D6 + D7` csomag. | A **2.5. pontban** definiált `6 B` `[255, 203, D6, D7, D9, 254]` Direct Drive keret felvétele `500 ms` watchdoggal. |
| **`VF-04`** | **Közepes** | **`VMIN Reset` és `Heartbeat` hiánya:** Ha az Android appban megnyomjuk a `VMIN Reset` gombot, az Arduino oldali `vmin` továbbra is a régi mélypontot küldené vissza; ha pedig nincs forgalom, az Arduino `500 ms` watchdogja leoldhat. | A `202`-es rendszerkeret bővítése `SYS_CMD = 2` (`VMIN Reset`) és `SYS_CMD = 3` (`Heartbeat` 250 ms-onként) kódokkal. |
| **`VF-05`** | **Közepes** | **HC-05 SPP kompatibilitás Android 12–15-ön:** Egyes olcsó HC-05 moduloknál a szabványos `createRfcommSocketToServiceRecord` párosítási/kapcsolódási hibát dobhat. | `BluetoothSppTransport`-ban kötelező `createInsecureRfcommSocketToServiceRecord` fallback + Android 12+ (`BLUETOOTH_CONNECT`/`SCAN` `neverForLocation`) futásidejű jogosultság-ellenőrzés. |
| **`VF-06`** | **Közepes** | **`CH1_TRIM`/`CH2_TRIM` skála:** A `v6` `0–253 (közép: 127)` tartományt ír, a `v2.html` `±100 µs`-t. | Egységes `1 bájt = 1 µs` leképezés rögzítve: `byte = (127 + trimUs).coerceIn(27, 227)`. |
| **`VF-07`** | **Közepes** | **Lokális build-környezet állapota:** Az `M1` Gradle fordítás előtt ellenőrizni kell a lokális gépen a `JDK 17+`, `Android SDK (API 35)` és `arduino-cli` elérhetőségét. | Környezeti ellenőrzés futtatása az `M1` indításakor. |

### 8.2. Nyitott kérdések (padtesztre várnak)
- **Szoftveres döntések (lezárva: `2026-12-21`):**
  - `[x]` **`D17`:** Jóváhagyva a **`203` Direct Drive (`6 B`)** és a **`202` (`2 = VMIN Reset`, `3 = Heartbeat`)** protokoll-bővítés (`VF-03`, `VF-04`).
  - `[x]` **`D18`:** A `5. Programozás` Teach 2–3. lépése (Gyorsítási pont / Teljes gáz) alapértelmezetten a **fizikai Futaba gázkarral** történik, élő `CH1` µs kijelzéssel és `D8` triggerrel az appból (`VF-02`).
- **Fizikai hardverkérdések (padteszthez kötött `HW-01..05`):** lásd [ROADMAP.md 3. fejezet](file:///e:/Dev/AppVass/ROADMAP.md) (`MODELCRAFT ESC` A/S/BEC, `3656` motor szenzorkábel, `D9` orsó végállás, `4 Ω` hangszóró + `5V/3A` szabályzó ellenőrzés, kábel AWG).
