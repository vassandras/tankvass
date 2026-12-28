# GEMINI.md — Panzer VIII Maus „145” Projektútmutató

## 1. Áttekintés
A **Panzer VIII Maus „145” — Fleet Monitoring Dashboard & Teszter** egy 1:6 méretarányú, kétmotoros (`2× 3656 3000 KV` BLDC + `2× MODELCRAFT` ventilátoros ESC + csigahajtómű), kétzónás tápellátású (`12 V` hajtás / max. `5,0 V` logika) RC harckocsi natív **Android (Kotlin + Jetpack Compose + Material 3)** vezérlő-, telemetria- és szervizalkalmazása, valamint a hozzá tartozó **Arduino Uno/Nano + HC-05 Bluetooth Classic SPP (9600 bps)** firmware monorepója.

A rendszer központi célja a Futaba R617FS vevő jeleinek biztonságos feldolgozása, a 3000 KV-s motorok lágyindítási (`SLEW_RATE`) védelme, a terhelés alatti feszültségesés (`VBAT` / `VMIN`) figyelése, a fizikai **E-sky EK2-0939 Servo Tester-I** szoftveres emulációja (beleértve a `D9` torony/menetes orsó óvatos tesztelését), valamint a **Benedini Soundunit TBS5 II** Encoder-alapú hangvezérlése és betanítása.

---

## 2. Fájlszerkezet

| Útvonal | Szerep |
|---|---|
| `AGENTS.md` | A projekt kötelező fejlesztői, protokoll- és hardverbiztonsági szabálykönyve (`R01–R18`). |
| `GEMINI.md` | Projektútmutató, gyorsreferencia, parancsok és konvenciók. |
| `ROADMAP.md` | Mérföldkövek (`M1–M6`), nyitott hardverkérdések (`HW-01..05`), elfogadott döntések (`D1–D6`) és elvetett tételek. |
| `CHANGELOG.md` | Kiadási napló *Keep a Changelog* formátumban (`v0.1.0`-tól). |
| `12 V-os RC Harckocsi (Panzer VIII Maus „145”) Elektronikai Rendszerintegráció és Fleet Dashboard Specifikáció (v6).docx` | **Kanonikus műszaki SSOT** (érintetlen referenciafájl). |
| `Panzer_VIII_Maus_145_-_Fleet_Dashboard___Teszter_(v2).html` | **Vizuális és UX referencia** Dark/Light témához, 5 menüponthoz és szimulátor-viselkedéshez (érintetlen). |
| `P1090022.JPG` … `P1090442.JPG`, `WhatsApp Image *.jpeg` | 15 db hardver- és szerelési fotó a Maus „145” elektronikájáról (érintetlen). |
| `android/` *(M1 folyamatban)* | **`TankVass`** natív Android projekt (Kotlin, Jetpack Compose, Material 3, Gradle, `minSdk 26`, `targetSdk 35`). |
| `firmware/` *(tervezett, M6)* | Arduino Uno/Nano `.ino` firmware a HC-05 + Futaba R617FS + ESC + TBS5 II hídhoz. |
| `docs/DEVELOPMENT_SPEC.md` | Implementációs fejlesztési specifikáció (protokoll, adatmodell, UI, biztonság, `VF-01..07` vakfoltok). |
| `docs/tank_simulator_preview.html` | 100% offline interaktív virtuális Maus „145” tank + Adó/Vevő szimulátor előnézet. |

---

## 3. Hardver- és Protokoll-összefoglaló (SSOT)

### 3.1. Arduino Uno/Nano Lábkiosztás (`v6.docx` 4.2–4.4)

| Láb | Irány | Szerep |
|---|---|---|
| `D2` | Bemenet | Futaba R617FS `CH1` (Gáz / előre-hátra PWM) |
| `D3` | Bemenet | Futaba R617FS `CH2` (Kormányzás PWM; szoftverből `CH1/CH2` csere bittel cserélhető) |
| `D4` | Bemenet | Futaba R617FS `CH3` (Kill Switch / Futaba Fail-Safe) |
| `D5` | Bemenet | Futaba R617FS `CH4` (Hangtrigger / Torony) |
| `D6` | Kimenet | Bal ventilátoros ESC + TBS5 II `Speed 1` *(ESC piros `+` szál lekötve!)* |
| `D7` | Kimenet | Jobb ventilátoros ESC + TBS5 II `Speed 2` *(ESC piros `+` szál lekötve!)* |
| `D8` | Kimenet | Benedini TBS5 II `Receiver Control` (4. bemenet, 12-állású Encoder emuláció) |
| `D9` | Kimenet | Torony / Menetes orsó tesztág *(alapértelmezett `1400–1600 µs` védelem)* |
| `D10` / `D11` | UART | HC-05 Bluetooth (`9600 bps`, `D10=RX`, `D11=TX` → `1 kΩ + 2 kΩ` osztóval `HC-05 RXD`-re) |
| `A0` | Analóg | 12 V főakkumulátor feszültségosztó (`VBAT` / `VMIN` terheléses méréshez) |

### 3.2. Kétirányú Bluetooth Classic SPP Protokoll (`9600 bps`, `8N1`)

* **App → Arduino (bináris keretek, `START_BYTE = 255`, `END_BYTE = 254`, adatbájtok `0–253`):**
  * **Finomhangolás (10 B):** `[255, MIX_MODE_FLAGS, CH1_TRIM, CH2_TRIM, DEADBAND, MAX_SPD, MIX_RATIO, SLEW_RATE, AUX_CH3_CH4_CFG, 254]`
    * `AUX_CH3_CH4_CFG`: alsó 4 bit = CH3 (`0 = Kill Switch < 1200 µs`, `1 = Fail-Safe + Arm`), felső 4 bit = CH4 (`0 = TBS5 Hangtrigger D8`, `1 = Torony / Orsó D9`).
  * **Szervoteszter EK2-0939 (7 B):** `[255, 200, TESTER_MODE(0..3), TARGET_OUTPUT(0..4), PULSE_X10US(80..220), SWEEP_SPD(1..100), 254]`
  * **Benedini Trigger / Prog (5 B):** `[255, 201, ENCODER_POS(1..12), ACTION_CODE, 254]`
    * `ACTION_CODE`: `0 = Stop/Release`, `1 = Trigger`, `2 = Hold Start`, `10 = Teach Neutral (1500 µs)`, `11 = Teach Next/Step`, `12 = Teach Skip Sound`, `13 = Readjustment`.
  * **Rendszerparancs / VÉSZSTOP (4 B):** `[255, 202, SYS_CMD, 254]` — `0` = VÉSZSTOP feloldás, `1` = VÉSZSTOP aktiválás (`1500 µs` Fail-Safe és `EK2-0939` `KI`), `2` = `VMIN Reset`, `3` = `Heartbeat / Ping`.
  * **Direct Drive / Auto-Override (6 B):** `[255, 203, D6_X10US(80..220), D7_X10US(80..220), D9_X10US(140..160), 254]` (`500 ms` watchdoggal az éles `Auto menet` / `Pre-Flight` számára).
* **Arduino → App (ASCII telemetria sor):**
  * `T:1500,1502,1000,2000;M:1500,1500;V:12.4;VMIN:11.8;S:2;B:3;FS:0`

---

## 4. Parancsok (Windows PowerShell 5.1)

* **Android unit tesztek, Lint és Debug APK fordítás (`android/` könyvtárból):**
  ```powershell
  .\gradlew.bat testDebugUnitTest; .\gradlew.bat lintDebug; .\gradlew.bat assembleDebug
  ```
* **Android műszeres / Compose UI tesztek (csatlakoztatott eszközön vagy AVD-n):**
  ```powershell
  .\gradlew.bat connectedDebugAndroidTest
  ```
* **Arduino firmware ellenőrző fordítás (`firmware/` könyvtárból, ha `arduino-cli` telepítve van):**
  ```powershell
  arduino-cli compile --fqbn arduino:avr:uno firmware/maus_145_bridge
  ```

*(Megjegyzés: PowerShell 5.1-ben parancsok fűzéséhez `;` használandó `&&`/`||` helyett.)*

---

## 5. Kódolási konvenciók és munkafolyamat

* Minden fejlesztésnél az **`AGENTS.md` (`R01–R18`)** szabályai az irányadók.
* **Biztonsági elsőbbség:** minden UI- vagy kommunikációs változtatásnál ellenőrizni kell a `VÉSZSTOP (1500 µs)`, a `D9` (`1400–1600 µs`) orsóvédelem és az `onStop` / BT-szakadás alatti Fail-Safe működését.
* **Dokumentációs fegyelem:** új feladat vagy nyitott kérdés esetén a `ROADMAP.md`, lezárt mérföldkő vagy kiadás esetén a `CHANGELOG.md` frissítése kötelező.
* **Nyelv:** a kommunikáció magyar nyelvű, a kódban angol szimbólumnevek, a felületen magyar szövegek szerepelnek.
