# E-100 „145” (`TankVass`) — Működési Dokumentáció, Kötési Rajz & Bevásárlólista

**Alkalmazásverzió:** `v1.0.0-beta.1` (`hu.maus145.dashboard`, `minSdk 26` / `targetSdk 35`)  
**Firmware:** `maus_145_bridge.ino` (`Arduino Uno R3 / Nano V3`, `9600 bps 8N1`)

---

## 1. Rendszerarchitektúra & Biztonsági Alapelvek

Az E-100 „145” (1:6 méretarányú, kétmotoros `2× 3656 3000 KV` BLDC + csigahajtómű) elektronikája **kétzónás tápellátással** és egy központi **Arduino Uno/Nano** híddal működik:

1. **12 V Hajtási Zóna:** Főakkumulátor (`3S LiPo` / `12 V Pb` / `10S NiMH`, max. `17,5 V` — `6S LiPo` TILOS!) → `30–40 A` biztosíték → `2200 µF / 25 V` puffer → `2× MODELCRAFT` ventilátoros ESC → `2× 3656 (3000 KV)` BLDC motor.
2. **Szigorúan max. 5,0 V Logikai & Hang Zóna:** Külső `5,0 V` UBEC (`3–5 A`) táplálja a **Futaba R617FS** vevőt, az **Arduino Uno/Nano**-t (`5V` láb), a **HC-05** Bluetooth modult és a **Benedini TBS5 II** hangmodult.
   * **KÖTELEZŐ:** Mindkét MODELCRAFT ESC 3-eres szervókábeléből **húzd ki és szigeteld le a piros (`+`) BEC szálat**, különben a külső UBEC és az ESC belső BEC összeakad!
   * **Közös Csillagpontos GND:** Az alsó hajtótér (`12 V`) és a felső hangtér (`5,0 V`) negatív (`GND`) sínje egyetlen közös csillagpontban találkozik.

---

## 2. Eszköz Kötési Rajz & Arduino Lábkiosztás

```mermaid
flowchart LR
    BAT["12V Főakku (max 17.5V)"] --> FUSE["30-40A Biztosíték + 2200uF/25V"]
    FUSE --> ESC_L["Bal MODELCRAFT ESC (piros + LEKÖTVE!)"]
    FUSE --> ESC_R["Jobb MODELCRAFT ESC (piros + LEKÖTVE!)"]
    FUSE --> UBEC["Külső 5.0V UBEC (max 5.0V!)"]
    FUSE --> DIV_A0["10kΩ + 3.3kΩ feszültségosztó"] -->|"A0"| ARD["Arduino Uno / Nano"]

    UBEC -->|"5.0V"| R617["Futaba R617FS (FASST 7CH)"]
    UBEC -->|"5.0V"| ARD
    UBEC -->|"5.0V"| TBS5["Benedini TBS5 II"]
    UBEC -->|"5.0V"| HC05["HC-05 Bluetooth (9600 bps)"]

    R617 -->|"CH1 Gáz -> D2"| ARD
    R617 -->|"CH2 Kormány -> D3"| ARD
    R617 -->|"CH3 Kill/FS -> D4"| ARD
    R617 -->|"CH4 Hang/Torony -> D5"| ARD

    ARD -->|"D6 Bal ESC + TBS5 Speed1"| ESC_L
    ARD -->|"D7 Jobb ESC + TBS5 Speed2"| ESC_R
    ARD -->|"D8 12-állású Encoder PWM"| TBS5
    ARD -->|"D9 Torony/Orsó (1400-1600us)"| TUR["Torony / Menetes Orsó"]
    ARD -->|"D10 (RX) <- TXD"| HC05
    ARD -->|"D11 (TX) -> 1kΩ + 2kΩ -> RXD"| HC05
    ARD -->|"D12 (opc.) -> PC817 optocsatoló -> Prog"| TBS5
```

### Lábkiosztási Táblázat

| Arduino Láb | Irány | Csatlakozó eszköz / Szerep | Biztonsági / Villamos megkötés |
|---|---|---|---|
| `D2` | Bemenet | Futaba R617FS `CH1` (Gáz) | `PCINT2_vect` hardveres olvasás |
| `D3` | Bemenet | Futaba R617FS `CH2` (Kormány) | Szoftverből felcserélhető (`CH1/CH2`) |
| `D4` | Bemenet | Futaba R617FS `CH3` (Kill Switch) | `< 1200 µs` azonnal `1500 µs`-ra zár |
| `D5` | Bemenet | Futaba R617FS `CH4` (Hang / Torony) | `Beállítások → Haladó`-ban választható |
| `D6` | Kimenet | Bal ESC + TBS5 II `Speed 1` | **ESC piros `+` szál lekötve!** `SLEW_RATE` védett |
| `D7` | Kimenet | Jobb ESC + TBS5 II `Speed 2` | **ESC piros `+` szál lekötve!** `SLEW_RATE` védett |
| `D8` | Kimenet | Benedini TBS5 II `Receiver Control` | `1120–1890 µs` 12-állású Encoder PWM |
| `D9` | Kimenet | Torony / Menetes lövegorsó | Alapértelmezett `1400–1600 µs` szoftveres korlát (`R02`) |
| `D10` / `D11` | UART | HC-05 `TXD` / `RXD` (`9600 bps`) | `D11 → 1 kΩ + 2 kΩ` osztó a `HC-05 RXD` (`3,3 V`) felé! |
| `D12` | Kimenet | Benedini `Prog` gomb (opcionális) | `PC817` optocsatoló + `330 Ω` (`250 ms` impulzus) |
| `A0` | Analóg | 12 V Főakku feszültségosztó | Max. `5,0 V` juthat az `A0`-ra |

---

## 3. Első Üzembe Helyezés & Plug & Play Használat

1. **Arduino Firmware Feltöltése (1 gombnyomással telefonról):**
   * Kösd össze a telefont és az Arduinót **USB-OTG** kábellel.
   * A `TankVass` automatikusan megnyitja az **`5. Prog`** fület és betölti a beépített `maus_145_bridge.hex` firmware-t.
   * Nyomd meg az **`1-Gombos Plug & Play Telepítés`** gombot (automatikusan kér USB engedélyt és próbálja a `115200` / `57600 bps` sebességet).
2. **Bluetooth HC-05 Párosítás:**
   * Párosítsd a `HC-05` modult az Android Bluetooth menüben (PIN: `1234` vagy `0000`).
   * A `TankVass` indításkor csendben megpróbál csatlakozni a mentett HC-05-höz; ha a tank ki van kapcsolva, automatikusan **Szimulátor módban** marad. A felső sáv bal oldalára (Bluetooth ikon) koppintva bármikor válthatsz a **Gyors csatlakozás** és a **Szimulátor** között.
3. **Első Padteszt (Emelt lánctalppal!):**
   * Kapcsold be az `5,0 V` UBEC-et, ellenőrizd a **`1. Áttekintés`** fülön, hogy az **`5,0V Sín`** `4,80–5,10 V` között van, és `VÉSZSTOP (1500 µs)` készenlétben áll.
   * Állítsd a **`2. Beállítások`**-ban a profilt **`Beltéri`** (`35%`) állásra.
   * A **`3. Teszt → EK2-0939 Teszter`** fülön ellenőrizd a `D6`, `D7` és `D9` (`N = 1500 µs` → `1400–1600 µs`) kimeneteket.

---

## 4. Az App UI Elemeinek Részletes Működése

### 4.1. Tartós Felső Állapotsáv & Navigáció (Minden képernyőn elérhető)
* **Kapcsolat & Telep mód chip (bal oldal, Bluetooth ikonnal):** Mutatja az aktív módot (`SZIM` vagy `HC-05`), az akkufeszültséget (`V`, `%`) és a `GND` jelzést. **Koppintásra** megnyitja a Bluetooth / Szimulátor választó ablakot (`Gyors csatlakozás` a mentett HC-05-re vagy váltás `Szimulátor` módra).
* **Téma gomb (Nap/Hold ikon):** Azonnali váltás az AMOLED fekete (`#000000`) éjszakai és a világos (`#F4F5F7`) nappali téma között.
* **Piros `VÉSZSTOP (1500 µs)` / `STOP` gomb:** Egyetlen érintéssel minden hajtást (`D6`, `D7`), tornyot (`D9`), aktív `EK2-0939` tesztet és `Hold` hangot azonnal semleges `1500 µs`-ra zár. Aktív állapotban piros figyelmeztető sáv jelenik meg a **`Feloldás`** gombbal.
* **Adaptív navigáció:** Álló telefonon alsó `NavigationBar`, fekvő telefonon kompakt görgethető 5-ikonos bal oldali sáv, tableten ikon + szöveg.

### 4.2. Az 5 Menüpont UI Elemei
* **`1. Áttekintés`:**
  * *Rendszerstátusz kártya:* `ÜZEMKÉSZ` / `VÉSZSTOP` badge, az E-100 „145” robbantott műszaki ábrája és 5 élő állapot-chip (`Torony D9`, `R617FS Hz`, `5,0V Sín`, `MCU °C`, `12V Hajtás`).
  * *Cockpit műszerek:* `AKKU` (aktuális `V` + `VMIN` mélypont, `< 10,5 V` sárga / `< 9,5 V` piros) és `HAJTÁS` (`%`, becsült `~RPM`, terheléses `ΔV`).
  * *Műveleti sáv:* Élő `D6 / D7 / D9 / FS` sor, **`VMIN Reset`** (lenullázza a feszültség-mélypontot). A bekötési rajz az Áttekintés robbantott ábrájáról nyílik (**`Bekötési rajz`**).
  * *Eseménynapló (összecsukható):* Lenyitva mutatja az utolsó eseményeket; a fejlécben CSV megosztás és naplótörlés ikon található.
* **`2. Beállítások`:**
  * *Hajtás Profil:* `Beltéri` (`35%`), `Kültéri` (`100%`), `Egyéni` szegmentált választó + **`Mentés Egyéni profilként`** gomb (a `Szinkronban` / `Küldés…` jelző mutatja az UART küldést).
  * *Alapvető hajtásbeállítások:* 4 sima csúszka (`Végsebesség`, `Lágyindítás`, `Kormányzás arány`, `Holtsáv` — felengedéskor mentődik és küldődik) + 2 lánctalp-irányváltó kapcsoló (`D6`, `D7`).
  * *Haladó beállítások (összecsukható):* `CH1/CH2 Trim`, `Egykaros/Kétkaros` keverés, `CH1/CH2` csere, `CH3` (Kill/Fail-Safe), `CH4` (TBS5/D9), `Akkukémia`, `A0 V_CAL`, `Torony Home` mód és **`Aktuális torony pozíció = 0°`** gomb.
* **`3. Teszt` (`Szimulátor` & `EK2-0939 Teszter` al-fülek):**
  * *Szimulátor:* E-100 felülnézeti színpad (`HDG`, `TORONY`, `L/R` HUD + jobb felső `Középre` gomb); `2D Adó Botkormány` (elengedéskor automatikusan `1500 µs`-ra tér vissza); `Torony (D9) & Fegyverzet` (`◄ Torony Bal` / `Torony Jobb ►` nyomva tartós gombok `1400–1600 µs`-ban, `Fő löveg 128mm`, `Géppuska Hold`, hangnémító ikon); `4 Okos rutin` (`Torony 0°`, `Auto Menet`, `Auto Lövés`, `Pre-Flight` — éles HC-05 módban emelt lánctalp megerősítő ablakkal!); Hiba-szimulátor (`CH3 Kill`, `VMIN <9,5V`, `5V VCC Hiba`, `Fail-Safe`).
  * *EK2-0939 Teszter:* Célkimenet (`Mind`, `D6`, `D7`, `D8`, `D9`), Mód (`KI`, `N 1500`, `M Kézi`, `TO Sweep`), kör alakú `Rotary Dial` + `-100/-10/1500/+10/+100` gombok, `D9 védelem (1400–1600 µs)` kapcsoló, `Sweep sebesség` csúszka és élő 50 Hz-es oszcilloszkóp.
* **`4. Hang`:**
  * *Benedini Soundboard (`D8`):* Szimmetrikus `3×2` pad-rács (`Motor Indít`, `Gázfröccs`, `128mm Ágyú`, `Torony`, `MG-34 Géppuska`, `Kürt / Jelzés`) haptikus visszajelzéssel (a `Hold` gombok csak nyomva tartás alatt aktívak, elengedéskor azonnal `STOP`-ot küldenek) + dedikált **`Hangerő −` / `Hangerő +`** sor + élő `UART / TBS5` napló `Törlés` gombbal.
* **`5. Prog`:**
  * *TBS5 II Betanító Varázsló:* 4 lépéses vizuális stepper (`Semleges → Gyorsítási pont → Teljes gáz → Pos 1–5 rögzítése / Kihagyás / Pos 6–10 átugrása`), `Readjustment` és **`Prog gomb (D12)`** (`250 ms` optocsatoló-impulzus).
  * *Paraméter-asszisztens (`#1–#3`):* `#1 Enc/Dig/Tog`, `#2 Nincs/Fény`, `#3 OIL/WATER` választók és `#1/#2/#3 LED` villogás-szimulátor.
  * *Segédletek & USB-OTG Telepítő:* Összecsukható `Beállítási & MODELCRAFT ESC Segédlet` és **`Arduino Firmware Telepítő (USB-OTG)`** (`Auto / Uno 115200 / Nano 57600`, `Másik .hex`, `USB keresés`, **`1-Gombos Plug & Play Telepítés`** + folyamatjelző).

---

## 5. Bevásárlólista

A tételes hazai ár- és alkatrészlistát (1. Alap vezérlés & `D12` PC817 optocsatoló; 2. Opcionális `A1–A5` szenzor-bővítések: `ACS758`/`INA226`, `DS18B20`, `AS5600`, `MPU6050`) lásd: [SHOPPING_LIST.md](file:///e:/Dev/AppVass/docs/SHOPPING_LIST.md).
