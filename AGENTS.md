# Panzer VIII Maus „145” — Fejlesztői & Hardverbiztonsági Szabálykönyv (`v1.0`)

Ez a szabálykönyv automatikusan érvényes a **Panzer VIII Maus „145”** monorepo minden fejlesztési, javítási és tesztelési feladatára (natív Android alkalmazás + Arduino Uno/Nano firmware). Minden fejlesztő és AI-ügynök köteles betartani az alábbi **`R01–R18`** szabályokat.

---

## 1. Hardverbiztonság & Fail-Safe (`R01–R05`)

* **R01 — VÉSZSTOP (`1500 µs`) elsőbbség & életciklus-védelem:**
  * A felső állapotsáv piros **`VÉSZSTOP (1500 µs)`** gombja minden nézetben egyetlen érintéssel elérhető, és azonnali prioritású. Aktiválásakor minden hajtás (`D6`, `D7`), torony/orsó (`D9`) és aktív tesztmód (`EK2-0939`) azonnal semleges **`1500 µs`** állapotba kerül, az aktív Hold hangtriggerek (pl. géppuska, torony) leállnak.
  * Bluetooth-kapcsolat szakadásakor vagy az Android alkalmazás háttérbe lépésekor (`Lifecycle.Event.ON_STOP`) az aktív tesztmód automatikusan **`KI`** állapotba és **`1500 µs`**-ra áll.
  * Az Arduino firmware-ben kötelező a kommunikációs watchdog timeout: ha tesztmódban megszakad a kapcsolat, a kimenetek önállóan **`1500 µs`** Fail-Safe állapotba térnek vissza.
* **R02 — `D9` Torony / Menetes orsó védelem:**
  * A `D9` (toronyforgatás / menetes lövegorsó) csatornán szoftveres biztonsági tartomány-korlát (**`1400–1600 µs`**) alapértelmezettként **`BE`** állapotú.
  * A `D9` tesztelése kizárólag **`N = 1500 µs`** (`150 ×10 µs`) semleges pozícióból indulhat.
  * A **`TO` (Auto Sweep)** üzemmód a `D9` kimeneten alapértelmezésben tiltott (csak külön megerősítéssel és explicit felhasználói felelősségvállalással oldható fel, mivel a végállás-ütközés menetszakadást okozhat).
* **R03 — 3000 KV hajtás- és tápvédelem:**
  * A két **3656-os (3000 KV)** BLDC motor (`~36 000 RPM @ 12 V`) és a fém/réz/bronz csigahajtómű védelmére az Arduino és az app kötelezően alkalmazza a **`SLEW_RATE`** lágyindítási gázrámpát (`1–100%`) és a **`MAX_SPD`** sebességkorlátot (`20–60%`; a felső határ a firmware kimeneti plafonja).
  * Kettős **`VMIN`** terhelési feszültség-riasztás: **`< 10,5 V`** (2S LiPo: `< 7,0 V`) esetén sárga figyelmeztetés, **`< 9,5 V`** (2S LiPo: `< 6,4 V`) esetén piros kritikus brownout riasztás és kötelező eseménynapló-bejegyzés.
  * **Fizikai hardverkorlátok (dokumentációs és UI-figyelmeztetési kötelezettség):** a **Benedini TBS5 II** és a **Futaba R617FS** miatt a logikai sín szigorúan **max. `5,0 V`** (`6,0 V` BEC/akku tilos); külső `5,0 V` UBEC használatakor **mindkét MODELCRAFT ESC** szervócsatlakozójából ki kell húzni és le kell szigetelni a piros (`+`) BEC szálat; a `2200 µF / 25 V` puffer max. **`17,5 V`**-ig biztonságos (`6S LiPo` tilos); az alsó hajtótér és a felső hangtér **kétzónás csillagpontos GND**-je kötelezően közösített; a HC-05 `RXD` lába kizárólag **`1 kΩ + 2 kΩ`** feszültségosztón át köthető az Arduino `D11` lábára.
* **R04 — Aktív munkamenet ébrentartása & Hold-biztonság:**
  * Aktív HC-05 Bluetooth-kapcsolat vagy futó `EK2-0939` tesztmód közben a képernyő ébrentartása (**`FLAG_KEEP_SCREEN_ON`**) kötelező, hogy az eszköz ne zároljon vezérlés/teszt közben.
  * Minden nyomva tartós (**Hold**) gombnak (`Pos 4` Toronyforgatás, `Pos 5` Géppuska, `Pos 11/12` Hangerő) kezelnie kell az ujj elengedését, elhúzását és megszakítását (`onCancel` / `pointerUp`), garantált **`STOP`** parancs küldésével.
* **R05 — Szimulátor és éles HC-05 szigorú elkülönítése:**
  * Az alkalmazás absztrakt **`TankTransport`** interfészen keresztül kommunikál, két elkülönített implementációval: valódi **HC-05 Bluetooth Classic SPP** és beépített **Szimulátor mód**.
  * A felületnek minden nézetben egyértelműen jeleznie kell, hogy **`ÉLES HC-05`** vagy **`SZIMULÁTOR`** módban fut-e a munkamenet; szimulált adatok soha nem keveredhetnek valódi hardver-telemetriával.
  * A Vezérlés képernyő botkormányai csak **Szimulátor módban** élnek; éles módban a Futaba vezet. Hiányzó szenzornál a felület `–` jelet és „Nincs adat” állapotot mutat, soha nem egészséges értéket.

---

## 2. Protokoll & Architektúra SSOT (`R06–R10`)

* **R06 — Egyetlen Igazságforrás (`SSOT`):**
  * A rendszer műszaki igazságforrása a `v6.docx` specifikáció: **9600 bps, 8N1 UART**, bináris keretezett parancsok (`START_BYTE = 255`, `END_BYTE = 254` — Finomhangolás `10 B`, EK2-0939 `7 B`, Benedini `5 B`, dedikált VÉSZSTOP `4 B` `[255, 202, 1/0, 254]`), valamint az ASCII telemetria sor (`T:ch1,ch2,ch3,ch4;M:d6,d7;V:vbat;VMIN:vmin;S:slew;B:pos;FS:cnt`).
  * A csatornakiosztás, Encoder pozíciók (`Pos 11 = Vol+`, `Pos 12 = Vol−`) és bájttartományok pontosan egyszer, központi protokoll-definícióban szerepelhetnek (`android/` és `firmware/` szinkronban).
* **R07 — Bájttartomány- és keretvalidáció:**
  * Minden kimenő numerikus paramétert kötelező a `v6` határok közé szorítani (`coerceIn` / `clamp`): `DEADBAND` (`0–50`), `MAX_SPD` (`20–60`), `MIX_RATIO` (`20–100`), `SLEW_RATE` (`1–100`), `CH1_TRIM`/`CH2_TRIM`/`MIX_MODE_FLAGS`/`AUX_CH3_CH4_CFG` (`0–253`), `PULSE_X10US` (`80–220`), `SWEEP_SPD` (`1–100`), `ENCODER_POS` (`1–12`).
  * **Keret-ütközés tilalma:** adatbájt értéke soha nem lehet `254` vagy `255` (kizárólag `0–253` engedélyezett payloadként).
  * A telemetria-parser nem omolhat össze hiányos, zajos vagy csonka soros sorok esetén; hibás sort eldob és naplóz.
* **R08 — Tiszta Kotlin/Compose architektúra:**
  * Egyirányú adatfolyam (**MVVM / UDF**), **`StateFlow`** alapú állapotkezelés.
  * Minden Bluetooth SPP socket I/O és soros olvasás/írás **`Dispatchers.IO`** szálon fut; a Main (UI) szálon hálózati/BT blokkoló művelet szigorúan tilos.
* **R09 — Hibakezelés & halott kód tilalma:**
  * Üres `catch` blokk tilos; minden kivételt legalább strukturált naplóval és felhasználói állapotjelzéssel kell kezelni.
  * Halott, kikommentelt vagy használaton kívüli kódrészletek nem maradhatnak a kódbázisban.
* **R10 — Offline-first & Zero-PII:**
  * Az alkalmazás 100%-ban offline működik internet-hozzáférés nélkül, külső analitika és PII gyűjtése nélkül.
  * Csak a minimálisan szükséges Bluetooth jogosultságok kérhetők (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` `neverForLocation` flaggel Android 12+-on; `BLUETOOTH`, `BLUETOOTH_ADMIN` Android 8–11-en).

---

## 3. UI/UX & Reszponzivitás (`R11–R13`)

* **R11 — Téma-paritás & vizuális konvenciók (`v2.html` UX referencia):**
  * Kötelező a teljes **Dark Mode (`#121314`)** és **Light Mode (`#F4F5F7`)** paritás a Material 3 tokenrendszerben (**Deep Petrol `#03494E`** és **Steel Cyan `#5E8D9C`** akcentusokkal; állapotok: `#47C993`/`#167A52`, `#E5A93C`/`#B36B00`, `#F05A5A`/`#C92A2A`).
  * Minden interaktív elem legalább **`48 dp`** érintési felülettel készül; minden µs, V, RPM és bájt érték **`tabular-nums`** / monospace stílussal jelenik meg.
* **R12 — Adaptív Telefon + Tablet elrendezés:**
  * Célplatform: **`minSdk 26` (Android 8.0+)** / **`targetSdk 35`**.
  * Kompakt képernyőn (telefon) alsó **`NavigationBar`** + függőlegesen görgethető kártyák; közepes/bővített képernyőn (tablet) bal oldali **`NavigationRail`** + többoszlopos kártyarács, álló és fekvő tájolás támogatásával.
* **R13 — Kéretlen UI tilalma:**
  * Az 5 kanonikus menüpont (`Áttekintés`, `Beállítások`, `Vezérlés`, `Hang`, `Telepítés`), a tartós felső állapotsáv (a teljes képernyős Vezérlésen a saját kijelzősáv), valamint a jóváhagyott kiegészítő nézetek (az Áttekintés **robbantott E-100-a** és az onnan nyíló **Bekötési rajz**, a Telepítés **Szerviz** füle és a **Beállítási segédlet**) struktúrája rögzített. Új képernyő, gomb vagy szekció csak előzetes felhasználói egyeztetéssel adható hozzá.

---

## 4. Verziózás, Tesztkapu & Dokumentáció (`R14–R18`)

* **R14 — Szemantikus verziózás (`MAJOR.MINOR.PATCH`):**
  * Induló verzió: **`v0.1.0`**. A Gradle `versionName` / `versionCode` és az Arduino firmware verziója egyetlen központi verzió-definícióból dolgozik.
* **R15 — Kötelező verifikációs kapu:**
  * Minden kódmódosítás után kötelezően futtatni kell a célzott ellenőrzéseket:
    * Android: `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` (+ Compose UI tesztek UI-módosításnál).
    * Firmware (ha érintett és telepítve van az eszköz): `arduino-cli compile`.
  * A protokoll encode/decode, tartomány-clamping, `D9` védelem és `VÉSZSTOP` / `onStop` Fail-Safe logika kötelezően unit-tesztelt.
* **R16 — Két hiba → visszaállítás & gyökérok-elemzés (`RCA`):**
  * Ha egy javítás második kísérlete is sikertelen, tilos tovább foltozni: meg kell állni, és gyökérok-elemzést (RCA) kell végezni újratervezéssel.
* **R17 — Élő `ROADMAP.md` & `CHANGELOG.md` karbantartás:**
  * Minden új nyitott kérdést, hibát, mérföldkő-haladást és döntést a `ROADMAP.md`-ben, minden lezárt kiadást pedig a `CHANGELOG.md`-ben kell rögzíteni.
* **R18 — Kommunikáció & kódnyelv:**
  * A felhasználóval való kommunikáció magyar nyelvű, tömör és őszinte. A forráskódban angol szimbólumnevek, a felhasználói felületen magyar szövegek és szakszerű kommentek használandók.
