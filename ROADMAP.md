# Panzer VIII Maus „145” — Kanonikus Roadmap & Döntési Napló

Ez a fájl a **Panzer VIII Maus „145”** Android alkalmazás és Arduino Uno/Nano firmware élő ütemterve, nyitott hardveres/műszaki kérdéslistája és architektúra-döntési naplója az [AGENTS.md](file:///e:/Dev/AppVass/AGENTS.md) **R17** szabálya alapján.
A lezárt kiadások története a [CHANGELOG.md](file:///e:/Dev/AppVass/CHANGELOG.md) fájlban található.

### Státusz-jelmagyarázat
- `[ ]` **Nyitott** — jóváhagyott vagy feltárt feladat, végrehajtásra vár
- `[~]` **Folyamatban** — aktuálisan kivitelezés alatt
- `[x]` **Lezárt (`vX.Y.Z`, `YYYY-MM-DD`)** — implementálva és a verifikációs kapun (`R15`) átment
- `[-]` **Tudatosan elvetve** — indoklással dokumentált, szándékosan nem megvalósított tétel

---

## 1. Aktuális állapot

- `[x]` **`v0.1.0` (`2026-12-21`) — Specifikáció-elemzés & Dokumentációs alapozás**
  - A `v6.docx` specifikáció, a `v2.html` UX-prototípus és a 15 db hardverfotó teljes körű feldolgozása, az eltérések feloldása és a projekt `.md` dokumentumainak (`AGENTS.md`, `GEMINI.md`, `ROADMAP.md`, `CHANGELOG.md`) létrehozása.

---

## 2. Fejlesztési mérföldkövek (`M1–M6`)

- `[x]` **`M1` (`v0.2.0` → `v0.7.0`, `2026-12-21`) — `TankVass` Android Projektváz, Design System & Protokoll Core (`android/`)**
  - `[x]` Kotlin + Jetpack Compose + Material 3 Gradle projekt (`minSdk 26`, `compileSdk 36`, `targetSdk 35`).
  - `[x]` `v2.html` alapú Dark (`#121314`) / Light (`#F4F5F7`) tématokenek (`#03494E` Deep Petrol, `#5E8D9C` Steel Cyan, `#47C993`, `#E5A93C`, `#F05A5A`).
  - `[x]` Adaptív keret: telefonon alsó `NavigationBar` + 2 soros kompakt felső állapotsáv (1. sor: `145` + `HC-05/SZIM` chip + Téma + piros `VÉSZSTOP`; 2. sor: `VBAT • VMIN • GND` szalag), tableten bal oldali `NavigationRail` + 1 soros felső állapotsáv + `ON_STOP` Fail-Safe és `FLAG_KEEP_SCREEN_ON`.
  - `[x]` Központi `MausProtocol` modul: bináris `255..254` csomag-encoder (`10 B` Finomhangolás, `7 B` EK2-0939, `5 B` Benedini, `4 B` dedikált VÉSZSTOP `[255, 202, 1/0, 254]`, `6 B` Direct Drive `203`), `0–253` payload clamping, `T:...;VMIN:...` telemetria parser + JUnit unit tesztek (`MausProtocolTest`, `TelemetryParserTest`).
  - `[x]` **Verifikációs kapu (`R15`):** `testDebugUnitTest`, `lintDebug` és `assembleDebug` zöld (`BUILD SUCCESSFUL`).

- `[x]` **`M2` (`v0.3.0` → `v0.7.0`, `2026-12-21`) — `TankTransport` Réteg (HC-05 Bluetooth Classic SPP + Szimulátor Mód)**
  - `[x]` Absztrakt `TankTransport` interfész (`StateFlow` alapú kapcsolat- és telemetria-folyam) + `TankViewModel` (`200 ms` debounce, `250 ms` Heartbeat, `200` soros RAM eseménynapló).
  - `[x]` Valódi **HC-05 Bluetooth Classic SPP** (`RFCOMM UUID 00001101-0000-1000-8000-00805F9B34FB`, 9600 bps) `Dispatchers.IO` szálon, `createInsecureRfcommSocketToServiceRecord` fallbackkal (`VF-05`).
  - `[x]` **Bluetooth kapcsolat-egészség figyelő:** utolsó telemetria-csomag kora `ms`-ban (`> 500 ms` sárga figyelmeztetés, `> 1500 ms` piros kapcsolatvesztés + Fail-Safe).
  - `[x]` Beépített **Szimulátor mód** (60 FPS Slew-Rate fizika, terheléses VMIN teszt, Fail-Safe szimuláció, virtuális UART napló) + `BatteryEstimator` (`V_CAL`, `3S LiPo`/`12 V Pb`/`NiMH`) + `DataStore` `SettingsRepository`.
  - `[x]` Életciklus- és képernyővédelem (`ON_STOP` automatikus `1500 µs` Fail-Safe, `FLAG_KEEP_SCREEN_ON`) + JUnit tesztek (`BatteryEstimatorTest`, `TankMixerTest`, `SimulatorTankTransportTest`).
  - `[x]` **Verifikációs kapu (`R15`):** `testDebugUnitTest`, `lintDebug` és `assembleDebug` zöld.

- `[x]` **`M3` (`v0.4.0` → `v0.7.0`, `2026-12-21`) — `1. Áttekintés` & `2. Beállítások` Képernyők**
  - `[x]` **Áttekintés (`OverviewScreen.kt`):** 4 KPI kártya (`VBAT/VMIN` + `%`), **Virtuális mozgatható Maus „145” tank Canvas** (`VirtualTankCanvas.kt` + 2D virtuális botkormány), élő `CH1–CH4` és `D6–D9` `ChannelBar`, kettős VMIN riasztás, eseménynapló + Android CSV megosztás, `SZIM` vs. `ÉLES` elválasztás.
  - `[x]` **Okos funkciók (`TankViewModel.kt`):** **Torony Home**, **Auto menet** (`ÉLES` módban *„Emelt lánctalpas padteszt”* megerősítő dialógussal és max. `35%` korláttal), **Auto lövés** és **Pre-Flight Öndiagnosztika**.
  - `[x]` **Beépített Kapcsolási segédlet (`WiringGuideSheet.kt`):** kétzónás 12 V / max. 5,0 V figyelmeztetés, Arduino lábkiosztás + `DataStore`-ban mentett, 6 pontos pipálható ellenőrzőlista.
  - `[x]` **Beállítások (`SettingsScreen.kt`):** profilok (`Beltéri 35%`, `Kültéri 100%`, `Egyéni`), differenciál-keverés, `MAX_SPD`, `SLEW_RATE`, `DEADBAND`, `CH1/CH2 Trim`, `A0 V_CAL`, akkukémia választó és `D9 Torony Home` mód (`200 ms` debounce + `Szinkronban / Küldés…`).
  - `[x]` **Verifikációs kapu (`R15`):** `testDebugUnitTest`, `lintDebug` és `assembleDebug` zöld.

- `[x]` **`M4` (`v0.5.0` → `v0.7.0`, `2026-12-21`) — `3. Irányítás teszt (EK2-0939)` & `4. Hang teszt (TBS5 II)` Képernyők**
  - `[x]` **Irányítás teszt (`ControlTestScreen.kt` + `PwmOscilloscopeCanvas.kt`):** `KI / N / M / TO` módok, `80–220 ×10µs` csúszka + finomléptetés (`±10/±100 µs`), `DISPLAY LED` indikátor, célkimenet-választó (`Mind / D6 / D7 / D8 / D9`), 50 Hz PWM oszcilloszkóp Canvas, `D9` `1400–1600 µs` korlát (`AlertDialog` feloldás-megerősítéssel) + `TO` tiltás.
  - `[x]` **Hang teszt (`SoundTestScreen.kt`):** Benedini TBS5 II `D8` 12-állású Encoder konzol (`Pos 1–5`, `Pos 11 Vol+`, `Pos 12 Vol−`), biztonságos Hold-kezelés (`tryAwaitRelease`), haptikus + UART visszajelzés, élő `1–12` Encoder rács és UART terminál.
  - `[x]` **Verifikációs kapu (`R15`):** `testDebugUnitTest`, `lintDebug` és `assembleDebug` zöld.

- `[x]` **`M5` (`v0.6.0` → `v0.7.0`, `2026-12-21`) — `5. Programozás (TBS5 II)` & HC-05 Eszközválasztó**
  - `[x]` `#1–#3` Paraméter-asszisztens valós idejű LED-villanás szimulátorral (`ProgrammingScreen.kt`).
  - `[x]` 4 lépéses Futaba Betanító varázsló (`Semleges 1500 µs` → `Gyorsítási pont` → `Teljes gáz` → `Pos 1–5` + `Pos 6–10` átugrás + `Újraszinkronizálás / Readjustment`).
  - `[x]` Beépített Beállítási & Programozási segédlet (Futaba `FASST 7CH`, TBS5 `Prog` LED-kódok, **MODELCRAFT ESC gázút-kalibráció `1500/2000/1000 µs`**, `3000 KV` / `D9` protokoll).
  - `[x]` `BluetoothDeviceDialog.kt` (párosított HC-05 eszközválasztó + Android 12+ jogosultságkérés a `MainActivity.kt`-ben); minden helyőrző eltávolítva.
  - `[x]` **Verifikációs kapu (`R15`):** `testDebugUnitTest`, `lintDebug` és `assembleDebug` zöld.

- `[~]` **`M6` (`v0.7.0` → `v1.0.0`) — Arduino Uno/Nano Firmware (`firmware/`) & Appból történő USB-OTG Telepítés**
  - `[x]` `firmware/maus_145_bridge/` (`protocol.h`, `rc_input.h` nem-blokkoló `PCINT2`, `maus_145_bridge.ino` `SLEW_RATE` + `MAX_SPD` + `EK2-0939` + `D8` TBS5 + `D9` védelem + `A0` `VBAT/VMIN` + `500 ms` watchdog + `build_hex.ps1`).
  - `[x]` Appból történő **USB-OTG Arduino Telepítő** (`IntelHexParser.kt`, `Stk500v1Flasher.kt`, `ProgrammingScreen.kt` külső `.hex` / beépített `assets/firmware/` támogatással + `IntelHexParserTest.kt`).
  - `[ ]` **Hátralévő kapu (`v1.0.0`):** `arduino-cli compile` (`build_hex.ps1`) a beépített `.hex` legyártásához, valamint a `v6.docx` 7.1 fizikai padteszt (kétzónás GND, 5,0 V UBEC, ESC BEC piros szál lekötése, emelt lánctalpas próba).

---

## 3. Nyitott műszaki és hardveres kérdések (`v6.docx` 7.2 + fotók alapján)

- `[ ]` **`HW-01` (Kritikus — 2× MODELCRAFT ventilátoros ESC):** Felirat hiányában ellenőrizni kell a folyamatos/csúcs áramhatárt (A), a támogatott cellaszámot (S), a ventilátor tápfeszültségét, valamint multiméterrel megmérni és **kihúzni/szigetelni mindkét ESC piros (`+`) BEC szálát** a külső 5,0 V-os UBEC védelmében.
- `[ ]` **`HW-02` (Magas — 2× 3656 3000 KV motor):** Nem igazolt a max. áram/teljesítmény (A/W), a tengelyméret és az, hogy az ESC-k támogatják-e a motorok szabadon lógó 3 eres szenzorkábelét (ellenkező esetben szigetelt rögzítés szükséges).
- `[ ]` **`HW-03` (Magas — Torony / menetes lövegorsó):** A lecsatlakoztatott 3 eres (`fekete–piros–fehér`) tüskés kábel pontos elektronikája (szabványos szervójel vs. végálláskapcsoló) padtesztig (`N = 1500 µs` → `1400–1600 µs`) ismeretlen.
- `[ ]` **`HW-04` (Közepes — Hangrendszer, TBS5 II & UBEC):** Helyszíni ellenőrzés szükséges a hangszóró impedanciájára (`4 Ω`), a TBS5 II NYÁK-jelölésekre (`JP1`, `JPE1`, `JP2`, `IC10`), a főakkumulátor kémiájára (`12 V Pb/NiMH` vs. `3S LiPo`), valamint a `P1090028.JPG` fotón látható `5V/3A` feszültségszabályzó terhelhetőségére (a `v6` 3–5 A-es kapcsolóüzemű UBEC-et ajánl).
- `[ ]` **`HW-05` (Alacsony — Tápkábelek & első hőpróba):** A `200 °C` szilikon kábelek pontos AWG keresztmetszete és az első 1–2 perces terheléses járatás alatti ESC/motor/csatlakozó melegedés mérése.

---

## 4. Elfogadott architektúra- és üzleti döntések (`D1–D18`, Rögzítve: `2026-12-21`)

- `[x]` **`D1` — Natív Android (Kotlin + Jetpack Compose + Material 3):** Stabil HC-05 Bluetooth Classic SPP RFCOMM kapcsolat, alacsony késleltetésű `Dispatchers.IO` UART feldolgozás, adaptív telefon/tablet UI (`minSdk 26`, `targetSdk 35`) és erős Gradle tesztkapu.
- `[x]` **`D2` — Egységes monorepo (`android/` + `firmware/` + `docs/`):** Az Android alkalmazás és az Arduino Uno/Nano firmware közös protokoll-SSOT-ból épül fel.
- `[x]` **`D3` — `v6.docx` a műszaki SSOT, `v2.html` a vizuális/UX referencia:** Az eltérések feloldása a `v6.docx` javára (`255..254` bináris parancsok + `T:...;VMIN:...` telemetria, `CH1=Gáz / CH2=Kormány` + swap bit, `Pos 11=Vol+ / Pos 12=Vol−`, `v6` paraméterhatárok és `#3=2 WATER`), míg a `v2.html` adja a színpalettát, kártyastruktúrát és interakciós mintákat.
- `[x]` **`D4` — Absztrakt `TankTransport` (HC-05 SPP + Szimulátor mód):** Hardver nélküli fejlesztéshez és padteszt előtti ellenőrzéshez beépített szimulátor motor, későbbi BLE/USB-Serial bővíthetőséggel.
- `[x]` **`D5` — Kötelező hardverbiztonsági profil:** `VÉSZSTOP (1500 µs)` + `onStop`/BT-szakadás Fail-Safe + Arduino watchdog; `D9` `1400–1600 µs` korlát és `TO` védelem; kettős `VMIN` riasztás (`< 10,5 V` / `< 9,5 V`); `FLAG_KEEP_SCREEN_ON`.
- `[x]` **`D6` — Forrásfájlok érintetlensége:** A gyökérben lévő `.docx`, `.html` és 15 db hardverfotó változatlanul, referenciaként a helyén marad.
- `[x]` **`D7` — Bájtszintű protokoll-kiosztás SSOT:** `AUX_CH3_CH4_CFG` (bájt 8, `0–253`): alsó 4 bit = CH3 mód (`0 = Kill Switch < 1200 µs`, `1 = Fail-Safe + Arm`), felső 4 bit = CH4 mód (`0 = TBS5 Hangtrigger D8`, `1 = Torony / Orsó D9`); Benedini `ACTION_CODE`: `0 = Stop/Release`, `1 = Trigger`, `2 = Hold Start`, `10 = Teach Neutral (1500 µs)`, `11 = Teach Next/Step`, `12 = Teach Skip Sound`, `13 = Readjustment`; dedikált `VÉSZSTOP` 4 B keret: `[255, 202, 1, 254]` (feloldás: `[255, 202, 0, 254]`).
- `[x]` **`D8` — `2. Beállítások` szinkronizálása:** Automatikus küldés csúszka elengedésekor (vagy `200 ms` debounce-szal) és profilváltáskor azonnal, a fejlécben `Szinkronban / Küldés…` állapotjelzéssel.
- `[x]` **`D9` — Profilok & Eseménynapló perzisztencia:** `2` gyári profil (`Beltéri 35%`, `Kültéri 100%`) + `1` menthető `Egyéni` profil (`DataStore`), munkamenet-szintű eseménynapló (max. `200` sor RAM-ban) + Android CSV megosztás/export.
- `[x]` **`D10` — Telefonos felső állapotsáv & Éles/Szimulátor elválasztás:** Telefonon 2 soros kompakt felső sáv (1. sor: `145` + `HC-05/SZIM` chip + Téma + piros `VÉSZSTOP`; 2. sor: `VBAT • VMIN • GND` szalag); az `1. Áttekintés` szimulátor-blokkjai (`Adó-szimulátor`, `VMIN teszt`, `Fail-Safe szimuláció`) csak `SZIM` módban látszanak, `ÉLES` módban helyettük a 4 fő hangtrigger + gyors profilváltó szerepel.
- `[x]` **`D11` — Hang teszt & Programozás varázsló:** Helyi szintetizált hang helyett haptikus + vizuális/UART visszajelzés; a `5. Programozás` 4. lépése a `Pos 1–5` aktív hangokon megy végig (opcionális `6–10` kihagyás gombbal; `Pos 11–12` gyári hangerő).
- `[x]` **`D12` — Virtuális mozgatható Maus „145” tank Canvas (`1. Áttekintés`):** Felülnézeti vektoros tank animált bal/jobb lánctalpakkal és függetlenül forgatható `D9` toronnyal (`128 mm` + koaxiális cső, `145` jelzés); `SZIM` módban 2D virtuális botkormányról vezérelhető, `ÉLES` módban a valós `D6/D7/D9` telemetriát követi (előnézeti referencia: `docs/tank_simulator_preview.html`).
- `[x]` **`D13` — Beépített Kapcsolási segédlet (`1. Áttekintés` / felső sáv):** Kétzónás tápellátás, Arduino `D2–D11` / `A0` bekötés, HC-05 osztó, ESC BEC kizárás, Benedini polaritás, `EK2-0939` bekötés és `DataStore`-ban mentett pipálható ellenőrzőlista.
- `[x]` **`D14` — Beépített Beállítási & Programozási segédlet (`5. Programozás`):** Futaba `FASST 7CH`, Benedini `Prog` LED-kód táblázat, `Teaching` / `Readjustment` útmutató és 3000 KV / `D9` első beállítási protokoll.
- `[x]` **`D15` — Okos funkciók & `SZIM`/`ÉLES` biztonsági korlátok:** **Torony Home** (`SZIM`: `0°`; `ÉLES`: választható *Szervó* `1500 µs` vagy *Folyamatos/orsó* időalapú + `0°` nullázás), **Auto menet** (`SZIM`: szabad; `ÉLES`: csak *„Emelt lánctalpas padteszt”* megerősítéssel és max. `35% MAX_SPD`), **Auto lövés** (`Pos 3` + `Pos 5` szekvencia) és **Teszt szimuláció / Pre-Flight** (`VBAT → D6 → D7 → D8 → D9 → 1500 µs`, `PASS/FAIL` napló).
- `[x]` **`D16` — Kiegészítő mérnöki funkciók:** `A0` feszültség-kalibráció (`V_CAL`) + akkukémia választó (`3S LiPo` / `12 V Pb` / `NiMH`, `%` kijelzéssel), Bluetooth kapcsolat-egészség figyelő (telemetria kora `ms`-ban, `> 500 ms` sárga jelzés) és MODELCRAFT ESC gázút-kalibrációs segédlet (`1500 / 2000 / 1000 µs`).
- `[x]` **`D17` — Protokoll-bővítések (`202` & `203`):** Jóváhagyva a `202` rendszerkeret bővítése (`2 = VMIN Reset`, `3 = Heartbeat`) és a `203` Direct Drive (`6 B`: `[255, 203, D6_X10US, D7_X10US, D9_X10US, 254]`, `500 ms` watchdog) az éles `Auto menet` és `Pre-Flight` számára (`VF-03`, `VF-04`).
- `[x]` **`D18` — Futaba gázkar alapú Teach (`5. Programozás`):** A Betanító varázsló 2–3. lépése (Gyorsítási pont / Teljes gáz) alapértelmezetten a fizikai Futaba gázkarral történik, élő `CH1` µs visszajelzéssel és `D8` triggerrel az appból (`VF-02`).

- `[~]` **`D19` — ESP32 saját hanggal (`2026-12-28`, felhasználói döntés):** Az eredeti ESP32 (WROOM-32) kiváltja az Arduinót, a HC-05-öt és a Benedinit. Az Arduinóra, HC-05-re és Benedinire vonatkozó korábbi pontokat ez felülírja.
  - `[x]` Firmware alapjai (`firmware/tankvass_esp32`): RC, ESC, Bluetooth, biztonsági leállítás; PC-s tesztek és fordítás zöld.
  - `[ ]` Padteszt valódi hardveren, fordulat- és helyzetszenzorok, saját hang, app igazítása.
- `[~]` **`D20` — Elfogadott látványterv (`2026-12-28`, felhasználói döntés):** robbantott, forgatható E-100 a főoldalon és ugyanaz a tank vezethető a fekvő Vezérlés képernyőn. A `D9`, `D10`, `D12` és `D15` elrendezését ez felülírja.
  - `[x]` 1. csomag: új kinézet, főoldal, Vezérlés (csak szimulátorban vezethető), Szerviz fül, 60%-os végsebesség-határ.
  - `[x]` 2. csomag: egyetlen 3S akku az appban és a firmware-ben.
  - `[x]` 3. csomag: élő bekötési rajz a robbantott ábráról nyitva, első bekapcsolási listával; a régi Arduinós segédlet törölve (a `D13`-at felülírja).
  - `[x]` 4. csomag: Beállítások az elfogadott terv szerint, csak 3S akkuval (a `D16` akkuválasztóját felülírja).
  - `[x]` 5. csomag: a bekötési rajz kiegészítése (vevő, hang-DAC, 2 A és 10 A biztosíték, közös mínusz), vezetékfajtánként külön szín és minta; teszt ellenőrzi a teljességét.
  - `[ ]` Hang és Telepítés képernyő az elfogadott terv szerint.
  - `[ ]` Éles vezetés telefonról (külön jóváhagyással).

---

## 5. Tudatosan elvetett tételek (`[-]`)

- `[-]` **Helyi szintetizált hang (WebAudio-szerű hanggenerálás Androidon):** Helyette haptikus + vizuális/UART visszajelzés készül, így tisztább és nem zavarja a fizikai Benedini TBS5 II hangját.

- `[-]` **Lámpavezérlés (`TBS5 II Socket #6`):** A `v6.docx` alapján a Maus „145” nem tartalmaz világítási funkciót (`#2 Switching Outputs = 1 Nincs`), így a UI-ban és a firmware-ben sem jelenik meg lámpavezérlő.
- `[-]` **WebView / Capacitor csomagolás:** (Kivétel: a térbeli E-100 megjelenítése, `D20`; vezérlőparancs azon sem megy át.) A `v2.html` közvetlen becsomagolása helyett natív Kotlin/Compose készül a megbízható Bluetooth Classic SPP és Android életciklus-védelem miatt.
- `[-]` **`6,0 V` BEC és `6S LiPo` támogatás:** A TBS5 II és R617FS (`max. 5,0 V`), valamint a `2200 µF / 25 V` puffer (`max. 17,5 V`) miatt hardveresen tiltva.
- `[-]` **Felhőszinkron / külső telemetria:** Az alkalmazás 100%-ban offline műhely- és terepi eszköz.
