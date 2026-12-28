#pragma once
#include <stdint.h>

// Egyetlen telefon vezerelheti a tankot. Az elso csatlakozo lesz a tulajdonos; uj telefon
// csak a tulajdonos torlese (BOOT gomb) utan parosithat. A 0 cim jelentese: nincs tulajdonos.
class PhoneGate {
public:
  explicit PhoneGate(uint64_t owner = 0) : owner_(owner) {}
  bool pairingOpen() const { return owner_ == 0; }
  bool onConnect(uint64_t address) {
    if (owner_ == 0) owner_ = address;
    return isOwner(address);
  }
  bool isOwner(uint64_t address) const { return address != 0 && address == owner_; }
  uint64_t owner() const { return owner_; }
  void clear() { owner_ = 0; }

private:
  uint64_t owner_;
};
