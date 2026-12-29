# Firmware

**A tank vezérlője az eredeti ESP32 (WROOM-32) lesz.** A firmware a `tankvass_esp32/` mappában van.
Lefordul, a vezérlési logikája PC-n tesztelt, de **valódi hardveren még nem futott**.

## Mit tud most

- Futaba CH1–CH4 mérés és ESC-, toronykimenet hardveres időzítéssel.
- Bluetooth SPP a meglévő parancsokkal és telemetriával, `TankVass` néven. HC-05 nem kell.
- VÉSZSTOP visszaigazolással, CH3 kill switch, jelvesztés, beragadt parancs: azonnali, folyamatos 1500 µs.
- Leállás vagy a hajtás bekapcsolása után csak semleges parancs után indul, RC-ről és appból is.
- A logika kap előbb tápot: az ESC-k már stabil 1500 µs mellett kapcsolhatók be. A bal INA226 figyeli, kap-e áramot a hajtás.
- Tolatás előre menet után csak 2 s semleges után (ESC-függő, állítható).
- Oldalanként legfeljebb 60% kimenet, amíg a motor KV-ja ismeretlen (`OUTPUT_CEILING_PCT`).
- Egyetlen telefon vezérelheti: az első csatlakozó. Telefoncsere vagy a párosítás törlése után az ESP32 BOOT gombját 3 s-ig nyomva kell tartani.
- Oldalanként mért áram: 30 A felett 0,5 s után leállás. Leáll akkor is, ha egy már működő árammérő kiesik.
- A legmelegebb DS18B20 70 °C felett leállít. Az áram- és hőhatár óvatos kezdőérték, az ESC valódi határa ismeretlen.
- Áram- vagy hőleállás az appból oldható fel, telefon nélkül újraindítással.
- **Bekötetlen szenzorral elindul, de az adott védelem nélkül.** Az app ilyenkor kötőjelet mutat.
- Az egyetlen 3S akkut a GPIO32 méri, kikapcsolt főkapcsolónál is. Az app 10,5 V alatt figyelmeztet, 9,5 V alatt kritikusat jelez.
- Jelzi, ha feszültségesés (brownout) miatt indult újra. Teljes áramkimaradás után ezt nem tudja megkülönböztetni a bekapcsolástól.
- Lefagyáskor a watchdog újraindít; ehhez kell a 74HCT125 `/OE` külső felhúzása.

## Mi hiányzik

- Hang, fordulatmérés, dőlés- és toronyszög-mérés.
- A löveg-orsó tiltva van, amíg a végállások nincsenek bekötve.
- ESC-tanítás az appból, vezeték nélküli frissítés.

## Fordítás

```
arduino-cli lib install OneWire DallasTemperature
arduino-cli compile --fqbn esp32:esp32:esp32:PartitionScheme=min_spiffs firmware/tankvass_esp32
g++ -std=c++17 firmware/tests/control_test.cpp -o control_test && ./control_test
```

# A régi AVR-firmware (leállítva)

**Az itt lévő AVR (Uno/Nano) firmware nem használható motorral.** A vezérlő az ESP32 lett,
ezért az AVR-ág leállt. A hibás v1.1.0-s `maus_145_bridge.hex` kikerült az appból, hogy ne lehessen feltölteni.

`sim/bridge_sim.c` a firmware-t simavr szimulátorban futtatja (nem valódi hardver).

| Próba | v1.1.0 `.hex` | Jelenlegi forrás* |
|---|---|---|
| Semleges ESC-jelek (D6, D7) | 1407..3137 µs | 1499..1507 µs |
| Legnagyobb Futaba-mérési hiba | 500 µs | 8 µs |
| Megállás CH3 kill switch után | nem állt be 1500 µs-ra | 4 ms |
| Beragadt Direct Drive megáll | nem | igen |
| VÉSZSTOP visszaigazolva | nincs ilyen funkció | **15/25, hibás** |

\* A `Servo` könyvtárat a mérésnél azonos elvű helyi helyettesítő pótolta, nem az eredeti.

**Nyitott hiba:** az új `bt_uart.h` mellett a bejövő parancsok kb. 40%-a elvész, és ritkán egy telemetriasor
is sérül. Az ok ismeretlen; lehet firmware-hiba vagy a szimulátor Timer2-kezelése. Ha mégis AVR lesz a
vezérlő, ezt kell először tisztázni, és a `bridge_sim` minden próbájának sikerülnie kell.

## Más vezérlőre átvihető

- Átvihető: parancskeretek (`protocol.h`), keverés, holtsáv, rámpa, VÉSZSTOP- és watchdog-logika.
- Újraírandó: `bt_uart.h`, `rc_input.h`, a `Servo` kimenetek, a belső VCC- és hőmérsékletmérés.
