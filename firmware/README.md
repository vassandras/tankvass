# Firmware állapota (2026-12-28)

**Az itt lévő AVR (Uno/Nano) firmware nem használható motorral.** A vezérlő típusa még nincs eldöntve,
ezért az AVR-ág áll. A hibás v1.1.0-s `maus_145_bridge.hex` kikerült az appból, hogy ne lehessen feltölteni.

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
