// simavr regresszios proba a maus_145_bridge firmware-hez (ATmega328P, 16 MHz).
// Forditas: gcc -O2 -Wall bridge_sim.c -o bridge_sim -lsimavr -lelf -lm
// Futtatas: ./bridge_sim maus_145_bridge.hex   (0 = minden proba sikeres)
#include <simavr/avr_adc.h>
#include <simavr/avr_ioport.h>
#include <simavr/sim_avr.h>
#include <simavr/sim_hex.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define BIT_US 104
#define NEUTRAL 1500
#define PULSE_TOL_US 25

static avr_t *avr;
static avr_irq_t *rc_pin[4], *rx_pin;
static uint64_t t0;

static uint64_t now_us(void) { return avr->cycle / 16; }

// --- Kimeneti impulzusok: D6, D7, D8, D9 ---
static uint64_t rise[4], last_pulse_at[4];
static int last_w[4], min_w[4], max_w[4];
static long pulses[4], off150[4];
static void on_out(struct avr_irq_t *irq, uint32_t v, void *p) {
  int k = (int)(intptr_t)p;
  if (v) { rise[k] = now_us(); return; }
  if (!rise[k]) return;
  int w = (int)(now_us() - rise[k]);
  last_w[k] = w;
  last_pulse_at[k] = now_us();
  if (!pulses[k] || w < min_w[k]) min_w[k] = w;
  if (!pulses[k] || w > max_w[k]) max_w[k] = w;
  if (abs(w - NEUTRAL) > 150) off150[k]++;
  pulses[k]++;
}
static void reset_stats(void) {
  memset(pulses, 0, sizeof pulses);
  memset(off150, 0, sizeof off150);
}

// --- Telemetria vetel (D11) ---
static int tx_level = 1, tx_state, tx_shift, line_len;
static uint64_t tx_next;
static char line[256];
static long good_lines, bad_lines;
static int tel[4], tel_e, tel_fs;
static void on_tx(struct avr_irq_t *irq, uint32_t v, void *p) { tx_level = v != 0; }
static void end_line(void) {
  int m6, m7;
  line[line_len] = 0;
  line_len = 0;
  char *e = strstr(line, ";E:"), *f = strstr(line, ";FS:"), *h = strstr(line, ";HZ:50");
  if (sscanf(line, "T:%d,%d,%d,%d;M:%d,%d;V:", tel, tel + 1, tel + 2, tel + 3, &m6, &m7) == 6 && f && h) {
    good_lines++;
    tel_fs = atoi(f + 4);
    tel_e = e ? atoi(e + 3) : -1;
  } else if (now_us() > 600000) {
    bad_lines++;
  }
}
static void poll_tx(void) {
  if (!tx_state) {
    if (!tx_level) { tx_state = 1; tx_shift = 0; tx_next = now_us() + BIT_US * 3 / 2; }
  } else if (now_us() >= tx_next) {
    tx_next += BIT_US;
    if (tx_state <= 8) { tx_shift |= tx_level << (tx_state - 1); tx_state++; return; }
    tx_state = 0;
    if (tx_shift == '\n') end_line();
    else if (tx_shift != '\r' && line_len < 255) line[line_len++] = (char)tx_shift;
  }
}

// --- Parancskuldes (D10) ---
static uint8_t txq[256];
static int q_len, rx_level = 1;
static uint64_t q_start;
static void send(const uint8_t *b, int n) { memcpy(txq, b, n); q_len = n; q_start = now_us() + BIT_US; }
static void poll_rx(void) {
  int level = 1;
  if (q_len && now_us() >= q_start) {
    int bit = (int)((now_us() - q_start) / BIT_US);
    if (bit >= q_len * 10) q_len = 0;
    else if (bit % 10 == 0) level = 0;
    else if (bit % 10 < 9) level = txq[bit / 10] >> (bit % 10 - 1) & 1;
  }
  if (level != rx_level) { rx_level = level; avr_raise_irq(rx_pin, level); }
}

// --- Futaba csatornak (D2..D5), 0 = nincs jel ---
static int rc_us[4] = {1500, 1500, 1500, 1500}, rc_lv[4];
static void poll_rc(void) {
  uint64_t ph = now_us() % 14300;
  for (int k = 0; k < 4; k++) {
    uint64_t s = 100 + k * 2150;
    int x = rc_us[k] && ph >= s && ph < s + rc_us[k];
    if (x != rc_lv[k]) { rc_lv[k] = x; avr_raise_irq(rc_pin[k], x); }
  }
}

static void step(void) { avr_run(avr); poll_rc(); poll_tx(); poll_rx(); }
static void run_ms(double ms) {
  uint64_t end = now_us() + (uint64_t)(ms * 1000);
  while (now_us() < end) step();
}

static void boot(const uint8_t *hex, uint32_t size, uint32_t base) {
  if (avr) avr_terminate(avr);
  avr = avr_make_mcu_by_name("atmega328p");
  avr_init(avr);
  avr->frequency = 16000000;
  avr->vcc = avr->avcc = avr->aref = 5000;
  memcpy(avr->flash + base, hex, size);
  avr->pc = base;
  avr->codeend = avr->flashend;
  for (int k = 0; k < 4; k++) {
    rc_us[k] = NEUTRAL; rc_lv[k] = 0; rise[k] = 0;
    rc_pin[k] = avr_io_getirq(avr, AVR_IOCTL_IOPORT_GETIRQ('D'), 2 + k);
    avr_irq_register_notify(avr_io_getirq(avr, AVR_IOCTL_IOPORT_GETIRQ(k < 2 ? 'D' : 'B'), k < 2 ? 6 + k : k - 2),
                            on_out, (void *)(intptr_t)k);
  }
  rx_pin = avr_io_getirq(avr, AVR_IOCTL_IOPORT_GETIRQ('B'), 2);
  avr_irq_register_notify(avr_io_getirq(avr, AVR_IOCTL_IOPORT_GETIRQ('B'), 3), on_tx, NULL);
  avr_raise_irq(avr_io_getirq(avr, AVR_IOCTL_ADC_GETIRQ, ADC_IRQ_ADC0), 4100);
  avr_raise_irq(rx_pin, 1);
  rx_level = tx_level = 1;
  tx_state = line_len = q_len = 0;
  good_lines = bad_lines = 0;
  run_ms(1000);
  reset_stats();
  t0 = now_us();
}

static int failures;
static void check(int ok, const char *name) {
  printf("  [%s] %s\n", ok ? "OK" : "HIBA", name);
  if (!ok) failures++;
}
static void sys(uint8_t cmd) { send((uint8_t[]){255, 202, cmd, 254}, 4); }
static void drive(uint8_t l, uint8_t r) { send((uint8_t[]){255, 203, l, r, 150, 254}, 6); }

// Ennyi ms mulva all be mindket ESC jel (es marad is) semlegesbe; -1 = nem all be.
static double neutral_after(double limit_ms) {
  uint64_t s = now_us(), last_bad = s, end = s + (uint64_t)(limit_ms * 1000);
  while (now_us() < end) {
    step();
    for (int k = 0; k < 2; k++)
      if (last_pulse_at[k] == now_us() && abs(last_w[k] - NEUTRAL) > PULSE_TOL_US) last_bad = now_us();
  }
  return last_bad > end - 45000 ? -1 : (last_bad - s) / 1000.0;
}

int main(int argc, char **argv) {
  if (argc < 2) { fprintf(stderr, "hasznalat: %s firmware.hex\n", argv[0]); return 2; }
  uint32_t size, base;
  uint8_t *hex = read_ihex_file(argv[1], &size, &base);
  if (!hex) return 2;
  srand(1);

  puts("1. Semleges bemenet, folyamatos telemetria es heartbeat");
  boot(hex, size, base);
  int rc_err = 0;
  for (int i = 0; i < 40; i++) {
    sys(3);
    run_ms(100 + rand() % 7);
    for (int k = 0; k < 4; k++)
      if (good_lines && abs(tel[k] - NEUTRAL) > rc_err) rc_err = abs(tel[k] - NEUTRAL);
  }
  int in_tol = 1;
  for (int k = 0; k < 4; k++) {
    printf("  D%d: %ld impulzus, %d..%d us, >150 us elteres: %ld\n", 6 + k, pulses[k], min_w[k], max_w[k], off150[k]);
    in_tol &= pulses[k] > 150 && min_w[k] >= NEUTRAL - PULSE_TOL_US && max_w[k] <= NEUTRAL + PULSE_TOL_US;
  }
  printf("  telemetria: %ld jo, %ld hibas sor; legnagyobb RC meresi hiba: %d us\n", good_lines, bad_lines, rc_err);
  check(in_tol, "minden kimenet 1500 +-25 us");
  check(good_lines >= 20 && bad_lines == 0, "minden telemetriasor ep, legalabb 4 Hz");
  check(rc_err <= PULSE_TOL_US, "Futaba meres +-25 us");

  puts("2. VESZSTOP egyetlen kerettel, veletlen idopontban");
  int accepted = 0, acked = 0, released = 0, fs0 = tel_fs, n = 25;
  for (int i = 0; i < n; i++) {
    run_ms(rand() % 170);
    sys(1);
    run_ms(330);
    acked += tel_e == 1;
    accepted += tel_fs == fs0 + 1;
    fs0 = tel_fs;
    sys(0);
    run_ms(330);
    released += tel_e == 0;
  }
  printf("  vegrehajtva %d/%d, visszaigazolva %d/%d, feloldva %d/%d\n", accepted, n, acked, n, released, n);
  check(accepted == n && acked == n && released == n, "minden VESZSTOP vegrehajtva es visszaigazolva");

  puts("3. Teljes gaz, majd leallitas");
  const char *how[] = {"VESZSTOP keret", "CH3 kill switch", "Futaba jelvesztes"};
  const double limit[] = {80, 80, 600};
  for (int c = 0; c < 3; c++) {
    boot(hex, size, base);
    rc_us[0] = 2000;
    run_ms(1500);
    int moving = last_w[0] > 1600 && last_w[1] > 1600;
    if (c == 0) sys(1);
    if (c == 1) rc_us[2] = 1000;
    if (c == 2) memset(rc_us, 0, sizeof rc_us);
    double ms = neutral_after(1500);
    printf("  %s: semleges %.0f ms utan\n", how[c], ms);
    check(moving && ms >= 0 && ms <= limit[c], how[c]);
  }

  puts("4. Direct Drive: beragadt parancs, csak heartbeat jon");
  boot(hex, size, base);
  for (int i = 0; i < 8; i++) { drive(165, 165); run_ms(150); }
  int moving = last_w[0] > 1600;
  uint64_t s = now_us();
  double stop_ms = -1;
  for (int i = 0; i < 8; i++) {
    sys(3);
    run_ms(200);
    if (stop_ms < 0 && abs(last_w[0] - NEUTRAL) <= PULSE_TOL_US) stop_ms = (now_us() - s) / 1000.0;
  }
  printf("  megallt legkesobb %.0f ms utan\n", stop_ms);
  check(moving && stop_ms >= 0 && stop_ms <= 800, "heartbeat nem tart eletben beragadt gazt");

  puts("5. Direct Drive utan a teszter KI visszaadja a vezerlest a Futabanak");
  boot(hex, size, base);
  for (int i = 0; i < 4; i++) { drive(150, 150); run_ms(150); }
  send((uint8_t[]){255, 200, 0, 0, 150, 40, 254}, 7);
  rc_us[0] = 2000;
  run_ms(1500);
  check(last_w[0] > 1600 && last_w[1] > 1600, "Futaba gaz ujra el");

  printf("\n%s (%d hiba)\n", failures ? "SIKERTELEN" : "SIKERES", failures);
  return failures != 0;
}
