# Bevásárlólista — E-100 „145” (1:6 RC Harckocsi) Elektronikai Integráció & Szenzorbővítés

Ez a lista két részre oszlik: az **1. Alap vezérlés, tápvédelem és Benedini `D12` programozás** (a biztonságos `v6` + `v0.10.0` működéshez közvetlenül szükséges tételek), valamint a **2. Opcionális `A1–A5` telemetria-bővítések** (későbbi valós áram-, hőmérséklet- és toronyszög-méréshez).

---

## 1. Alap vezérlés, tápvédelem & `D12` TBS5 II `Prog` optocsatoló (Kötelező / Ajánlott)

| Tétel | Mennyiség | Arduino láb / Szerep | Becsült ár (Ft) | Megjegyzés |
|---|---:|---|---:|---|
| **Arduino Uno R3** vagy **Nano V3 (5V / 16 MHz)** | 1 db | Központi híd (`D2–D12`, `A0`) | 2 500 – 4 500 Ft | `maus_145_bridge.ino` |
| **HC-05 Bluetooth Classic SPP modul** | 1 db | `D10` (RX) / `D11` (TX) | 2 200 – 3 500 Ft | 9600 bps, 8N1 UART |
| **Külső 5,0 V UBEC (min. 3 A – 5 A)** | 1 db | Logikai sín (`R617FS` + `TBS5 II` + `Arduino`) | 2 500 – 4 500 Ft | **Szigorúan max. 5,0 V!** (6,0 V tilos!) |
| **2200 µF / 25 V Low-ESR elektrolit kondenzátor** | 1–2 db | 12 V fő tápág puffer | 400 – 800 Ft | Max. `17,5 V`-ig (`6S LiPo` tilos) |
| **Feszültségosztó ellenállások `A0`-hoz** (`10 kΩ + 3,3 kΩ` vagy `22 kΩ + 10 kΩ` 1%) | 1 szett | `A0` (`12 V` főakku mérés) | 200 – 400 Ft | Max. `5,0 V` juthat az `A0`-ra |
| **Feszültségosztó ellenállások `HC-05 RXD`-hez** (`1 kΩ + 2 kΩ`) | 1 szett | `D11` → `HC-05 RXD` (`3,3 V` szintillesztés) | 150 – 300 Ft | Kötelező a HC-05 védelmére |
| **PC817 optocsatoló + `330 Ω` előtét-ellenállás** | 1 szett | `D12` → `TBS5 II Prog` nyomógomb | 300 – 600 Ft | Galvanikusan leválasztott távoli `Prog` gomb |
| **USB-OTG adapter (USB-C / Micro-USB → USB-A/B)** | 1 db | Telefon → Arduino közvetlen flashelés | 1 200 – 2 500 Ft | Plug & Play appból (`115200/57600`) |
| **Fő biztosíték-tartó + 30 A / 40 A késes biztosíték** | 1 szett | 12 V akku főág védelem | 600 – 1 200 Ft | Zárlatvédelem |
| **Szervó hosszabbító / JST / Dupont kábelkészlet** | 1 csomag | `R617FS` ↔ `Arduino` ↔ `ESC/TBS5` | 1 000 – 2 000 Ft | **ESC piros `+` BEC szál kihúzva!** |

**1. rész becsült összköltség:** ~**11 050 – 19 800 Ft** *(ha az Arduino, HC-05, UBEC már megvan, akkor csak az apró alkatrészek ~2 500 Ft)*.

---

## 2. Opcionális `A1–A5` szenzor-bővítések (Valós áram-, hő- és szög-telemetriához)

*(Jelenleg az Arduino az ATmega328P belső referenciájából szoftveresen már kiolvassa a `5,0 V` logikai sínt, a chip hőmérsékletet és a vevő `Hz` ütemét nulla plusz alkatrésszel. Ha valódi motoráramot, ESC-hőfokot és pontos toronyszöget is szeretnél:)*

| Szenzor / Modul | Mennyiség | Arduino láb | Mit mér? | Becsült ár (Ft) |
|---|---:|---|---|---:|
| **ACS758LCB-050B** (50 A Hall áramérzékelő) vagy **INA226** (+ sönt) | 1 db | `A1` (analóg) vagy `A4/A5` (I2C) | Valós akku/motor áram (A), teljesítmény (W), fogyasztott `mAh` | 2 200 – 4 500 Ft |
| **DS18B20** vízálló digitális hőmérő + `4,7 kΩ` felhúzó ellenállás | 2 db | `A2` (1-Wire busz) | Bal/jobb `3656` motor és `MODELCRAFT` ESC hőmérséklet (`°C`) | 1 600 – 2 800 Ft |
| **AS5600** mágneses forgás-enkóder + diametrális mágnes | 1 szett | `A4/A5` (I2C `SDA/SCL`) | Valódi torony szög (`0–360°`) pontos `Torony 0°` visszatéréshez | 1 800 – 3 200 Ft |
| **MPU6050** 6-tengelyes giroszkóp / gyorsulásmérő | 1 db | `A4/A5` (I2C `SDA/SCL`) | Harckocsi dőlésszög (emelkedő/oldaldőlés) & gyorsulás | 1 200 – 2 000 Ft |

**2. rész becsült összköltség:** ~**6 800 – 12 500 Ft**.
