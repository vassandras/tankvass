#pragma once
#include <stddef.h>
#include <stdint.h>

// App -> vezerlo keretek: [255, ... , 254], payload 0..253 (docs/DEVELOPMENT_SPEC.md 2. fejezet).
namespace protocol {
constexpr uint8_t START = 255;
constexpr uint8_t END = 254;
constexpr uint8_t TESTER = 200;
constexpr uint8_t SOUND = 201;
constexpr uint8_t SYSTEM = 202;
constexpr uint8_t DIRECT_DRIVE = 203;

class FrameParser {
public:
  // true, ha a bajttal egy teljes keret zarult: data() / size()
  bool push(uint8_t b) {
    if (b == START) {
      buf_[0] = b;
      len_ = 1;
      return false;
    }
    if (len_ == 0) return false;
    if (len_ == sizeof(buf_)) {
      len_ = 0;
      return false;
    }
    buf_[len_++] = b;
    if (b != END) return false;
    size_ = len_;
    len_ = 0;
    return true;
  }
  const uint8_t *data() const { return buf_; }
  size_t size() const { return size_; }

private:
  uint8_t buf_[12] = {};
  size_t len_ = 0;
  size_t size_ = 0;
};
}
