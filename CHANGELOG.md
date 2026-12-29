# Changelog — Panzer VIII Maus „145” Fleet Dashboard & Teszter

A **Panzer VIII Maus „145”** natív Android alkalmazás és Arduino Uno/Nano firmware összes kiadása (*Keep a Changelog* formátumban).
A nyitott feladatok, hardveres kérdések és architektúra-döntések a [ROADMAP.md](file:///e:/Dev/AppVass/ROADMAP.md), a kötelező fejlesztői és biztonsági előírások pedig az [AGENTS.md](file:///e:/Dev/AppVass/AGENTS.md) fájlban találhatók.

---

## Tervezett technológiai alap és fő komponensek

| Réteg | Technológia / Hardver | Szerep |
|---|---|---|
| Android UI | Kotlin + Jetpack Compose + Material 3 | Adaptív telefon (`NavigationBar`) és tablet (`NavigationRail`) felület, Dark/Light mód (`minSdk 26`, `targetSdk 35`) |
| Kommunikáció | Android Bluetooth Classic SPP (`RFCOMM`) + `TankTransport` | `9600 bps, 8N1` kétirányú kapcsolat a HC-05 modullal + beépített Szimulátor mód |
| Perzisztencia | Jetpack DataStore | Vezetési profilok (`Beltéri 35%`, `Kültéri 100%`, `Egyéni`) és app-beállítások tárolása |
| Mikrovezérlő | Arduino Uno R3 / Nano (`5 V` logika) | 4CH Futaba R617FS olvasás, differenciál-keverés, `SLEW_RATE`, `EK2-0939` emuláció, `D8` TBS5 Encoder, `A0` feszültségmérés |
| Hangmodul | Benedini Soundunit TBS5 II (`max. 5,0 V` BEC) | 12-állású Encoder hangvezérlés és betanítás (`D8`), `2×40 W` Class D végfok |

---

## [Unreleased]

- **Új kinézet (`D20`):** fekete–petrol felület, Red Hat Display, Instrument Sans és Red Hat Mono betűk, új alsó menü.
- **Áttekintés:** robbantott, ujjal forgatható térbeli E-100 (`android/tankview`), internet nélkül; a részekre koppintva élő adatok. Hiányzó szenzornál „Nincs adat”.
- **Vezérlés:** fekvő, teljes képernyős nézet két botkormánnyal. Szimulátorban vezethető a 203-as kereten át, éles módban a Futaba vezet.
- **Szimulátor:** a firmware 60%-os plafonját és a tolatás előtti 2 s szünetet is követi, és áram-, hő- és toronyszögadatot ad.
- **Végsebesség legfeljebb 60%** (volt 100%): a firmware sem enged többet, a mentett nagyobb értékek is 60%-ra csökkennek.
- **Bekötési rajz:** az Áttekintés robbantott ábrájáról nyílik. Az akkutól a motorokig mutatja az elemeket, a vezetékeket, a biztosítékokat, az ESP32 lábait és az élő állapotot; amit nem mér szenzor, az „nincs adat”. Alatta az első bekapcsolás listája, három mért lépéssel. A régi Arduinós kapcsolási segédlet törölve. A rajz hardveren még nincs kimérve.
- **Bekötési rajz kiegészítve:** a Futaba R617FS vevő, a PCM5102 hang-DAC, a végfok 2 A-es és a torony–löveg ág 10 A-es biztosítéka külön elem, és minden fogyasztó mínusza a közös pontra fut. A táp, a jel, a mínusz és a motorfázis külön színű és mintájú, jelmagyarázattal. A kikapcsolási szöveg megnevezi, hogy a bekapcsolva felejtett logika az akkut teszi tönkre.
- **Telepítés, Szerviz fül:** ide került a szervoteszter, a próbák, a hibaszimuláció és az eseménynapló.
- **Eltávolítva:** a régi Áttekintés és Irányítás teszt képernyő, a felülnézeti tankrajz és a három `e100_*.jpg`.
- **CI:** képernyőteszt emulált telefonon, valódi képernyőképekkel.
- **VÉSZSTOP visszaigazolás (app):** az app a parancsot a telemetria `E:1` mezőjéig ismétli, a fejléc jelzi, ha nincs visszaigazolás, és a vezérlő saját Fail-Safe állapota is megjelenik.
- **Direct Drive (app):** a `Pre-Flight` a tartott gázt ismételve küldi, így a vezérlő leállhat, ha elmarad a parancs.
- **AVR firmware (félkész, nem kiadott):** lásd [firmware/README.md](firmware/README.md).
- **Hibás beépített `.hex` eltávolítva** az appból.
- **USB-engedélykérés javítva:** Android 14-től a rendszer kivételt dobott rá, így a firmware-telepítés nem indulhatott el.
- **ESP32 firmware alapjai** (`firmware/tankvass_esp32`): az Arduino, a HC-05 és a Benedini helyett. Egyetlen párosított telefont fogad el. Hardveren még nem futott.
- **Túláram- és hővédelem:** oldalanként mért áram és hajtás-hőmérséklet az Áttekintésen; leálláskor az app kiírja az okot. Új telemetriamezők: `F:` (leállás oka), `I:bal,jobb` (A), `MT:` (°C), hiányzó mérésnél `-`.
- **Egy 3S akku** (`2026-12-28`, felhasználói döntés): egy akku táplálja a hajtást, a vezérlőt és a hangot. Ez az alapérték 10,5 V és 9,5 V riasztással; a külön vezérlőakku kikerült az appból, a 3D modellből és a firmware-ből. Az app külön jelzi, ha a hajtás főkapcsolója ki van kapcsolva (`D:`), és ha a vezérlő feszültségesés miatt újraindult (`BO:`).
- **Beállítások:** három profil, négy csúszka egymondatos magyarázattal, a ritkán használt elemek zárt „Haladó” részben. A módosított vezetési érzet magától az Egyéni profilba kerül.
- **Profilváltás javítva:** a motorirány, az egyenesfutás és a csatornabeállítás megmarad; korábban minden profilváltás visszaállította az alapértékre.
- **Egyenesfutás javítva (app és firmware):** középen álló karoknál a korrekció nem mozdíthatja meg a tankot.
- **Eltávolítva:** gázgörbe-ábra, mérés nélkül számolt fordulatszám, a 2S, ólom- és NiMH-akku választása. 13,2 V felett az app „Túl magas akkufeszültség” figyelmeztetést ad.
- **CI:** minden feltöltésnél app- és firmware-tesztek, lint, debug APK és ESP32 fordítás.
- **Fizikai padteszt (`v1.2.0`):** `v6.docx` 7.1 fizikai padteszt elvégzése a kész hardveren.

## [1.1.0] - 2026-12-27 — Next-Gen UI/UX Frissítés (Mind az 5 Képernyő Választott Irányai)

- **1. Áttekintés (`Spatial Cutaway HUD`):** Nagyított E-100 robbantott ábra a 3 fizikai réteghez igazított lebegő alrendszer-jelzőkkel (`Torony D9`, `5,0V Sín • MCU`, `R617FS • TBS5`, `12V Hajtás`).
- **2. Beállítások (`Live Drive Curve HUD`):** Valós idejű `Canvas` gázrámpa és holtsáv előnézeti grafikon közvetlenül a csúszkák fölött.
- **3. Teszt (`Tactical HUD Overlay`):** Nagyobb `HeroTankStage`, sarkokban lebegő `CH3 Kill` és `Torony 0°` HUD-gombokkal.
- **4. Hang (`MPC Sampler + D8 Sáv`):** Élő `D8` Encoder PWM sáv (`Pos 1–12 • µs`) a színkódolt padok fölött, összecsukható `UART Stream` kártyával.
- **5. Prog (`2-Tab Utility`):** Két külön al-fül (`TBS5 II Betanítás` | `Arduino USB-OTG`), ahol az USB-OTG telepítő azonnal teljes képernyőn nyílik meg.

## [1.0.0-beta.1] - 2026-12-23 — Béta Kiadás (R8 Optimalizálás, Biztonsági & UI/UX Audit Javítások + Működési Dokumentáció)

- **R8 & Béta Build (`F-01`, `F-06`):** `isMinifyEnabled = true` + `isShrinkResources = true` a `release` buildben (nem-debuggable APK, debug `PreviewActivity` / `ComponentActivity` kizárva, 0 fordítási warning).
- **Hardver & I/O Javítások (`F-02`..`F-05`):** Automatikus USB-OTG engedély-várakozás `BroadcastReceiver`-rel (`awaitUsbPermission`), `CP210x` (`0x10C4`) támogatás, elárvult HC-05 socket lezárása `> 1500 ms` timeoutnál (`BluetoothSppTransport`).
- **UI/UX Logikai Javítások:** Bluetooth ikon a felső sávban, kötelező **emelt lánctalp megerősítés** éles HC-05 `Auto Menet` / `Pre-Flight` előtt, `Egyéni` profil automatikus mentése, szimmetrikus `3×2` Soundboard + dedikált `Hangerő − / +` sor, letisztított `5. Prog` USB-OTG kártya, egységes `E-100 „145”` név a kapcsolási segédletben.
- **Működési Dokumentáció:** Elkészült az [OPERATION_MANUAL.md](file:///e:/Dev/AppVass/docs/OPERATION_MANUAL.md) eszköz kötési rajzzal és a [SHOPPING_LIST.md](file:///e:/Dev/AppVass/docs/SHOPPING_LIST.md) hivatkozással.

## [0.12.0] - 2026-12-21 — Valódi Plug & Play (Beépített Arduino `.hex`, USB-OTG Auto-nyitás & HC-05 Auto-csatlakozás)

- **Beépített Arduino `.hex` az APK-ban:** Telepítve az `arduino-cli` (`arduino:avr@1.8.8`), javítva a `SoftwareSerial` vs `PCINT2_vect` ütközés egy konfliktusmentes `BtSoftUart` (`bt_uart.h`, `PCINT0_vect`) osztállyal, és lefordítva a kész `maus_145_bridge.hex` (8 762 B flash) az `assets/firmware/` mappába.
- **USB-OTG Auto-felismerés:** A `device_filter.xml` + `MainActivity` (`USB_DEVICE_ATTACHED`) Arduino csatlakoztatásakor automatikusan megnyitja az `5. Prog` → `1-Gombos Plug & Play Telepítés` kártyát.
- **Csendes HC-05 Auto-csatlakozás:** Indításkor automatikusan megpróbál csatlakozni a mentett HC-05-höz (ha a tank ki van kapcsolva, csendben Szimulátorban marad), a Bluetooth dialógusban pedig kiemelt **„Gyors csatlakozás”** gomb vár.

## [0.11.0] - 2026-12-21 — Teljes Harckocsi-pilótafülke, Offline Lövés/Riasztás Hang & Hiba-szimulátor

- **Teljes Harckocsi-pilótafülke (`3. Teszt → Szimulátor`):** A 2D menet-botkormány mellé bekerült a kézi **`◄ Torony Bal` / `Torony Jobb ►`** (`D9` `1400–1600 µs` Hold), a **`Fő löveg (128mm)`** (torkolattűz + visszarúgás), a **`Géppuska (Hold)`**, valamint a **`CH3 Kill Switch`**, **`VMIN <9,5V`**, **`5V VCC Hiba`** (`5,38 V` túlfeszültség-teszt) és **`Fail-Safe`** hiba-szimulátor.
- **100% Offline PCM Hangmotor (`SimulatorAudioEngine`):** Lövés (`128 mm`), géppuska-sorozat (`MG-34`) és kritikus riasztóhang (`VÉSZSTOP`, `VMIN`, `VCC`) közvetlenül a telefonról Szimulátor módban, némító gombbal.
- **Fekvő `Áttekintés` javítás:** Javítva a `FS: 0` függőleges tördelése a `D6/D7/D9` telemetria sorban.

## [0.10.0] - 2026-12-21 — E-100 Sprite Szimulátor, Fekvő Mód Javítás, Bővített Telemetria & Bevásárlólista

- **Valós E-100 Felülnézeti Szimulátor Sprite-ok:** A [VirtualTankCanvas.kt](file:///e:/Dev/AppVass/android/app/src/main/java/hu/maus145/dashboard/ui/components/VirtualTankCanvas.kt) mostantól a generált `e100_top_hull` + `e100_top_turret` sprite-okat rendereli fekete-átlátszó kulcsolással, független toronyforgatással és löveg-visszarúgással.
- **Fekvő mód & Elforgatás-védelem:** Kompakt, görgethető 5-ikonos bal oldali sáv telefonos fekvő módban (`isShortHeight < 500 dp`), 2 oszlopos fekvő elrendezés az `Áttekintés` és `Szimulátor` füleken, `isChangingConfigurations` szűrés az `ON_STOP` `VÉSZSTOP`-hoz, valamint tiszta címketördelés a `2. Beállítások` és `5. Prog` füleken.
- **0 Ft-os Modul-diagnosztika (`VCC`, `MCU °C`, `R617FS Hz`):** Az Arduino firmware és a `TelemetryParser` kibővült az ATmega328P belső `5,0 V` logikai sín- és chiphőmérséklet-mérésével, továbbá az `Áttekintés` kijelzi a becsült `RPM`-et és a `ΔV` terheléses esést.
- **Hardver Bevásárlólista:** Elkészült a [SHOPPING_LIST.md](file:///e:/Dev/AppVass/docs/SHOPPING_LIST.md) az alap vezérléshez (`D12` PC817 optocsatolóval) és az opcionális `A1–A5` szenzor-bővítésekhez.

## [0.9.0] - 2026-12-21 — E-100 „145” Robbantott Ábra, Szimulátor Botkormány, Simple Beállítások & Plug & Play USB-OTG

- **E-100 „145” Ikon & Robbantott Műszaki Ábra:** Nano Banana által generált 1:1 taktikai app ikon (`ic_tankvass_logo`) és `1. Áttekintés` robbantott ábra (`e100_exploded`) élő alrendszer státusz chipekkel és tiszta 2-műszeres telemetriával.
- **Szimulátor & 2D Botkormány (`3. Teszt`):** Külön `Szimulátor` / `EK2-0939 Teszter` al-fülön érhető el az E-100-asra finomított `HeroTankStage`, az azonnal látható 2D botkormány és a 4 okos rutin (`Torony 0°`, `Auto Menet`, `Auto Lövés`, `Pre-Flight`).
- **Simple Beállítások (`2. Beállítások`):** Sima, visszaugrás-mentes csúszkák (`SmoothSliderParam`, `onValueChangeFinished` mentés), 4 fő hajtásparaméter + 2 motorirány elöl, haladó funkciók összecsukható kártyában.
- **Plug & Play Arduino & Benedini `D12`:** Automatikus `115200 -> 57600` bps STK500v1 USB-OTG flashelés (`flashHexAutoBaud`) és `D12` optocsatolós `Prog` gomb impulzus (`ACTION_CODE = 14`) a `maus_145_bridge.ino` firmware-ben.

## [0.8.0] - 2026-12-21 — Tactical AMOLED Cockpit UI/UX Modernizálás (Tesla / DJI Fly stílus)

- **AMOLED Cockpit (`#000000`):** Ultra-vékony 1 soros fejléc, `HeroTankStage` (nagyított, radiális fénnyel kiemelt Maus „145”), 240°-os `ArcGauge` műszerek (`AKKU` + `HAJTÁS`), 2×2 `ActionTile` okos funkciók, `SegmentedPillBar`, kör alakú `RotaryPwmDial` (`EK2-0939`), 2 oszlopos MPC `Soundboard` (`TBS5 II`), modern 4 lépéses `Teach` stepper és összecsukható segédletek.

## [0.7.0] - 2026-12-21 — `M1–M6` Teljes TankVass Android App & Arduino Firmware + USB-OTG Telepítő + Zöld Build-kapu

- **Verifikáció (`R15`, `JDK 17` + `Android SDK 36`):**
  - `testDebugUnitTest`, `lintDebug` és `assembleDebug` **BUILD SUCCESSFUL** (`1m 2s`); elkészült a telepíthető `android/app/build/outputs/apk/debug/app-debug.apk`.

- **Android (`TankVass`, `minSdk 26`, `targetSdk 35`, `33` Kotlin fájl):**
  - `M1`: Material 3 Aurora Dark/Light téma, adaptív telefon (`NavigationBar`) / tablet (`NavigationRail`) keret, `VÉSZSTOP 1500 µs`, `ON_STOP` Fail-Safe, `MausProtocol` (`10 B`/`7 B`/`5 B`/`4 B`/`6 B`) és `TelemetryParser` + JUnit tesztek.
  - `M2`: `TankTransport` (`BluetoothSppTransport` `Dispatchers.IO` + `SimulatorTankTransport` 60 FPS), `BatteryEstimator` (`V_CAL`, `3S LiPo`/`12 V Pb`/`10S NiMH`), `DataStore` profilok és `TankViewModel`.
  - `M3`: `1. Áttekintés` (4 KPI, `VirtualTankCanvas` + 2D botkormány, `Okos funkciók`: `Torony Home`, `Auto menet`, `Auto lövés`, `Pre-Flight`, `WiringGuideSheet` 6 pontos listával, CSV export) és `2. Beállítások`.
  - `M4`: `3. Irányítás teszt` (`EK2-0939` emuláció + `PwmOscilloscopeCanvas` + `D9` védelem) és `4. Hang teszt` (`TBS5 II` `D8` 12-állású Encoder konzol + `Hold` + UART napló).
  - `M5`: `5. Programozás` (`#1–#3` LED-asszisztens, 4 lépéses Futaba Teach varázsló, `MODELCRAFT ESC` kalibrációs segédlet) és `BluetoothDeviceDialog`.
  - `M6`: Beépített **USB-OTG Arduino Firmware Telepítő** (`IntelHexParser` + `Stk500v1Flasher` Uno/Nano `115200/57600 bps`, külső/beépített `.hex` támogatással).
- **Arduino Firmware (`firmware/maus_145_bridge/`):**
  - `protocol.h`, `rc_input.h` (`PCINT2_vect` nem-blokkoló `D2–D5` olvasás), `maus_145_bridge.ino` (`D6–D9`, `D10/D11` HC-05 `9600 bps`, `A0` `VBAT/VMIN`, `500 ms` watchdog Fail-Safe) és `build_hex.ps1`.

---

## [0.1.0] - 2026-12-21 — Specifikáció-elemzés, Architektúra-döntések & Projekt-dokumentáció Alapozása

- **Források teljes feldolgozása:**
  - Elemezve a `12 V-os RC Harckocsi (Panzer VIII Maus „145”) Elektronikai Rendszerintegráció és Fleet Dashboard Specifikáció (v6).docx` műszaki leírás, a `Panzer_VIII_Maus_145_-_Fleet_Dashboard___Teszter_(v2).html` interaktív dashboard prototípus és a 15 db helyszíni hardverfotó.
- **Kanonikus SSOT és eltérések feloldása:**
  - Rögzítve, hogy a `v6.docx` a műszaki SSOT (bináris `255..254` protokoll, `T:...;VMIN:...` telemetria, `CH1=Gáz / CH2=Kormány` + swap bit, `Pos 11=Vol+ / Pos 12=Vol−`, `v6` tartományok), míg a `v2.html` a vizuális és UX referencia.
- **Projekt-dokumentáció létrehozása (`AGENTS.md`, `GEMINI.md`, `ROADMAP.md`, `CHANGELOG.md`):**
  - Rögzítve a hardverbiztonsági szabályok (`R01–R18`: `VÉSZSTOP 1500 µs`, `D9` `1400–1600 µs` védelem, kettős `VMIN` küszöb, `FLAG_KEEP_SCREEN_ON`, `onStop` Fail-Safe), a `M1–M6` fejlesztési mérföldkövek és a `HW-01..05` nyitott hardverkérdések.
