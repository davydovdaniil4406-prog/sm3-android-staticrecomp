#include "touch_pad.h"

#include <algorithm>
#include <cmath>
#include <imgui.h>

#include <rex/cvar.h>
#include <rex/ui/ui_event.h>

REXCVAR_DEFINE_DOUBLE(sm3_touch_scale, 1.0, "Input", "On-screen gamepad scale");
REXCVAR_DEFINE_DOUBLE(sm3_touch_opacity, 1.0, "Input", "On-screen gamepad opacity");
REXCVAR_DEFINE_STRING(sm3_touch_controls, "on", "Input", "On-screen touch controls: auto, on, or off");

namespace sm3::ui {
namespace {

using rex::input::DeviceId;
using rex::X_RESULT;
using rex::X_STATUS;

constexpr DeviceId kTouchDevice = static_cast<DeviceId>(0x534D3354);
constexpr auto kVisibleAfterTouch = std::chrono::seconds(25);
constexpr float kStickTravel = 0.11f;

class TouchPadDriver final : public rex::input::InputDriver {
 public:
  explicit TouchPadDriver(TouchPad& pad) : InputDriver(nullptr, 0), pad_(pad) {}
  X_STATUS Setup() override { return X_STATUS_SUCCESS; }
  void EnumerateDevices(std::vector<rex::input::DeviceInfo>& out) override {
    rex::input::DeviceInfo info;
    info.id = kTouchDevice;
    info.name = "Spider-Man 3 touch controls";
    info.synthetic = true;
    out.push_back(std::move(info));
  }
  X_RESULT GetDeviceState(DeviceId id, rex::input::X_INPUT_STATE* out) override {
    if (id != kTouchDevice) return X_ERROR_DEVICE_NOT_CONNECTED;
    if (out) {
      *out = {};
      out->gamepad = pad_.State();
      out->packet_number = ++packet_;
    }
    return X_ERROR_SUCCESS;
  }
  X_RESULT GetDeviceCapabilities(DeviceId id, uint32_t,
                                 rex::input::X_INPUT_CAPABILITIES* out) override {
    if (id != kTouchDevice) return X_ERROR_DEVICE_NOT_CONNECTED;
    if (out) {
      *out = {};
      out->type = 1;
      out->sub_type = 1;
      out->gamepad.buttons = UINT16_MAX;
      out->gamepad.left_trigger = UINT8_MAX;
      out->gamepad.right_trigger = UINT8_MAX;
      out->gamepad.thumb_lx = INT16_MAX;
      out->gamepad.thumb_ly = INT16_MAX;
      out->gamepad.thumb_rx = INT16_MAX;
      out->gamepad.thumb_ry = INT16_MAX;
    }
    return X_ERROR_SUCCESS;
  }
  X_RESULT SetDeviceVibration(DeviceId id, rex::input::X_INPUT_VIBRATION*) override {
    return id == kTouchDevice ? X_ERROR_SUCCESS : X_ERROR_DEVICE_NOT_CONNECTED;
  }
  X_RESULT GetDeviceKeystroke(DeviceId id, uint32_t, rex::input::X_INPUT_KEYSTROKE*) override {
    return id == kTouchDevice ? X_ERROR_EMPTY : X_ERROR_DEVICE_NOT_CONNECTED;
  }
 private:
  TouchPad& pad_;
  uint32_t packet_ = 0;
};

}  // namespace

TouchPad& TouchPad::Get() {
  static TouchPad pad;
  return pad;
}

const std::vector<TouchPad::Layout>& TouchPad::Controls() {
  static const std::vector<Layout> controls = {
      {Control::kSwing, "SWING", 0.910f, 0.78f, 0.120f},
      {Control::kSense, "SENSE", 0.760f, 0.84f, 0.095f},
      {Control::kJump, "JUMP", 0.835f, 0.54f, 0.078f},
      {Control::kWeb, "WEB", 0.935f, 0.43f, 0.075f},
      {Control::kLight, "HIT", 0.735f, 0.44f, 0.075f},
      {Control::kHeavy, "HVY", 0.835f, 0.32f, 0.072f},
      {Control::kLeftBumper, "RAGE", 0.075f, 0.21f, 0.075f},
      {Control::kRightBumper, "DODGE", 0.925f, 0.20f, 0.075f},
      {Control::kBack, "MAP", 0.37f, 0.08f, 0.055f},
      {Control::kMenu, "MENU", 0.50f, 0.08f, 0.055f},
      {Control::kStart, "PAUSE", 0.63f, 0.08f, 0.055f},
  };
  return controls;
}

std::unique_ptr<rex::input::InputDriver> TouchPad::CreateDriver() {
  return std::make_unique<TouchPadDriver>(*this);
}

void TouchPad::SetChangedCallback(std::function<void()> callback) {
  std::lock_guard lock(mutex_);
  changed_ = std::move(callback);
}

void TouchPad::SetMenuCallback(std::function<void()> callback) {
  std::lock_guard lock(mutex_);
  menu_callback_ = std::move(callback);
}

void TouchPad::SetSuspended(bool suspended) {
  {
    std::lock_guard lock(mutex_);
    if (suspended_ == suspended) return;
    suspended_ = suspended;
    if (suspended) fingers_.clear();
  }
  Changed();
}

void TouchPad::Place(const Layout& control, float width, float height, float& x, float& y) const {
  const float safe_width = std::max(1.0f, width - safe_left_ - safe_right_);
  const float safe_height = std::max(1.0f, height - safe_top_ - safe_bottom_);
  x = safe_left_ + control.x * safe_width;
  y = safe_top_ + control.y * safe_height;
}

TouchPad::Control TouchPad::Hit(float x, float y, float width, float height) const {
  Control best = Control::kNone;
  float best_distance = 0.0f;
  const float sc = float(std::clamp(REXCVAR_GET(sm3_touch_scale), 0.7, 1.4));
  for (const Layout& control : Controls()) {
    float cx, cy;
    Place(control, width, height, cx, cy);
    const float dx = x - cx, dy = y - cy;
    const float reach = control.radius * height * sc * 1.25f;
    const float dist = std::sqrt(dx * dx + dy * dy);
    if (dist <= reach && (best == Control::kNone || dist < best_distance)) {
      best = control.control;
      best_distance = dist;
    }
  }
  if (best == Control::kNone) {
    if (x < width * 0.45f && y > height * 0.32f) return Control::kStick;
    if (x >= width * 0.45f && y > height * 0.16f) return Control::kCamDrag;
  }
  return best;
}

void TouchPad::OnTouchEvent(rex::ui::TouchEvent& e) {
  if (REXCVAR_GET(sm3_touch_controls) == "off") return;
  const auto* window = e.target();
  if (!window) return;
  const float width = float(window->GetActualPhysicalWidth());
  const float height = float(window->GetActualPhysicalHeight());
  if (width <= 0.0f || height <= 0.0f) return;
  std::function<void()> menu_cb;
  {
    std::lock_guard lock(mutex_);
    width_ = width;
    height_ = height;
    const auto insets = window->GetSafeAreaInsets();
    safe_left_ = float(insets.left);
    safe_top_ = float(insets.top);
    safe_right_ = float(insets.right);
    safe_bottom_ = float(insets.bottom);
    if (suspended_) return;
    last_touch_ = std::chrono::steady_clock::now();
    switch (e.action()) {
      case rex::ui::TouchEvent::Action::kDown: {
        Finger f;
        f.control = Hit(e.x(), e.y(), width, height);
        f.origin_x = f.x = e.x();
        f.origin_y = f.y = e.y();
        fingers_[e.pointer_id()] = f;
        break;
      }
      case rex::ui::TouchEvent::Action::kMove: {
        auto it = fingers_.find(e.pointer_id());
        if (it != fingers_.end()) {
          it->second.x = e.x();
          it->second.y = e.y();
        }
        break;
      }
      case rex::ui::TouchEvent::Action::kUp: {
        auto it = fingers_.find(e.pointer_id());
        if (it != fingers_.end()) {
          if (it->second.control == Control::kMenu) menu_cb = menu_callback_;
          fingers_.erase(it);
        }
        break;
      }
      case rex::ui::TouchEvent::Action::kCancel:
        fingers_.erase(e.pointer_id());
        break;
    }
  }
  Changed();
  if (menu_cb) menu_cb();
}

void TouchPad::Changed() {
  std::function<void()> changed;
  {
    std::lock_guard lock(mutex_);
    changed = changed_;
  }
  if (changed) changed();
}

bool TouchPad::Visible() const {
  const std::string mode = REXCVAR_GET(sm3_touch_controls);
  if (mode == "off") return false;
  std::lock_guard lock(mutex_);
  if (mode == "on") return !suspended_;
  return !suspended_ && last_touch_ != std::chrono::steady_clock::time_point{} &&
         std::chrono::steady_clock::now() - last_touch_ < kVisibleAfterTouch;
}

rex::input::X_INPUT_GAMEPAD TouchPad::State() const {
  rex::input::X_INPUT_GAMEPAD pad = {};
  std::lock_guard lock(mutex_);
  if (suspended_) return pad;
  uint16_t buttons = 0;
  for (const auto& [id, finger] : fingers_) {
    switch (finger.control) {
      case Control::kStick: {
        const float travel = std::max(1.0f, kStickTravel * height_);
        const float x = std::clamp((finger.x - finger.origin_x) / travel, -1.0f, 1.0f);
        const float y = std::clamp((finger.y - finger.origin_y) / travel, -1.0f, 1.0f);
        pad.thumb_lx = int16_t(x * 32767.0f);
        pad.thumb_ly = int16_t(-y * 32767.0f);
        break;
      }
      case Control::kCamDrag: {
        const float travel = std::max(1.0f, 0.14f * height_);
        const float x = std::clamp((finger.x - finger.origin_x) / travel, -1.0f, 1.0f);
        const float y = std::clamp((finger.y - finger.origin_y) / travel, -1.0f, 1.0f);
        pad.thumb_rx = int16_t(x * 32767.0f);
        pad.thumb_ry = int16_t(-y * 32767.0f);
        break;
      }
      case Control::kSwing: pad.right_trigger = 255; break;
      case Control::kSense: pad.left_trigger = 255; break;
      case Control::kJump: buttons |= rex::input::X_INPUT_GAMEPAD_A; break;
      case Control::kWeb: buttons |= rex::input::X_INPUT_GAMEPAD_B; break;
      case Control::kLight: buttons |= rex::input::X_INPUT_GAMEPAD_X; break;
      case Control::kHeavy: buttons |= rex::input::X_INPUT_GAMEPAD_Y; break;
      case Control::kLeftBumper: buttons |= rex::input::X_INPUT_GAMEPAD_LEFT_SHOULDER; break;
      case Control::kRightBumper: buttons |= rex::input::X_INPUT_GAMEPAD_RIGHT_SHOULDER; break;
      case Control::kBack: buttons |= rex::input::X_INPUT_GAMEPAD_BACK; break;
      case Control::kStart: buttons |= rex::input::X_INPUT_GAMEPAD_START; break;
      case Control::kMenu:
      case Control::kNone: break;
    }
  }
  pad.buttons = buttons;
  return pad;
}

std::vector<TouchPad::Shape> TouchPad::Shapes(float width, float height) const {
  std::vector<Shape> shapes;
  std::lock_guard lock(mutex_);
  const float sc = float(std::clamp(REXCVAR_GET(sm3_touch_scale), 0.7, 1.4));
  for (const Layout& control : Controls()) {
    Shape shape;
    Place(control, width, height, shape.x, shape.y);
    shape.radius = control.radius * height * sc;
    shape.label = control.label;
    for (const auto& [id, finger] : fingers_) {
      shape.pressed |= finger.control == control.control;
    }
    shapes.push_back(std::move(shape));
  }
  Shape stick;
  stick.stick = true;
  Place({Control::kStick, "", 0.16f, 0.70f, kStickTravel}, width, height, stick.x, stick.y);
  stick.radius = kStickTravel * height * sc;
  stick.stick_x = stick.x;
  stick.stick_y = stick.y;
  for (const auto& [id, finger] : fingers_) {
    if (finger.control == Control::kStick) {
      stick.pressed = true;
      stick.x = finger.origin_x;
      stick.y = finger.origin_y;
      const float dx = finger.x - finger.origin_x, dy = finger.y - finger.origin_y;
      const float len = std::sqrt(dx * dx + dy * dy);
      const float s = len > stick.radius ? stick.radius / len : 1.0f;
      stick.stick_x = stick.x + dx * s;
      stick.stick_y = stick.y + dy * s;
    }
  }
  shapes.push_back(std::move(stick));
  return shapes;
}

TouchOverlay::TouchOverlay(rex::ui::ImGuiDrawer* drawer, rex::ui::Window& window)
    : ImGuiDialog(drawer), window_(window) {
  if (drawer) drawer->AddDialog(this);
}

void TouchOverlay::OnDraw(ImGuiIO& io) {
  auto& pad = TouchPad::Get();
  if (!pad.Visible()) return;
  const float phys_w = float(window_.GetActualPhysicalWidth());
  const float phys_h = float(window_.GetActualPhysicalHeight());
  if (phys_w <= 0.0f || phys_h <= 0.0f || io.DisplaySize.x <= 0.0f || io.DisplaySize.y <= 0.0f) return;
  const float sx = io.DisplaySize.x / phys_w;
  const float sy = io.DisplaySize.y / phys_h;
  const float rs = std::min(sx, sy);

  const float op = float(std::clamp(REXCVAR_GET(sm3_touch_opacity), 0.2, 1.5));
  const int alpha_fill = std::clamp(int(70.0f * op), 12, 210);
  const int alpha_press = std::clamp(int(145.0f * op), 30, 235);
  const int alpha_ring = std::clamp(int(175.0f * op), 40, 255);

  ImDrawList* dl = ImGui::GetBackgroundDrawList();
  for (const auto& s : pad.Shapes(phys_w, phys_h)) {
    const float cx = s.x * sx;
    const float cy = s.y * sy;
    const float r = s.radius * rs;
    const ImU32 fill = s.pressed ? IM_COL32(176, 30, 49, alpha_press)
                                 : IM_COL32(25, 29, 36, alpha_fill);
    const ImU32 ring = s.pressed ? IM_COL32(235, 80, 96, alpha_ring)
                                 : IM_COL32(220, 226, 234, alpha_ring);
    dl->AddCircleFilled(ImVec2(cx, cy), r, fill, 28);
    dl->AddCircle(ImVec2(cx, cy), r, ring, 28, 1.5f);
    if (s.stick) {
      dl->AddCircleFilled(ImVec2(s.stick_x * sx, s.stick_y * sy), r * 0.42f,
                          s.pressed ? IM_COL32(176, 30, 49, 210) : IM_COL32(220, 226, 234, 175), 24);
    } else if (!s.label.empty()) {
      const float fs = std::max(9.0f, r * 0.36f);
      ImVec2 tsz = ImGui::GetFont()->CalcTextSizeA(fs, FLT_MAX, 0.0f, s.label.c_str());
      dl->AddText(ImGui::GetFont(), fs, ImVec2(cx - tsz.x * 0.5f, cy - tsz.y * 0.5f),
                  IM_COL32(245, 247, 250, alpha_ring), s.label.c_str());
    }
  }
}

}  // namespace sm3::ui
