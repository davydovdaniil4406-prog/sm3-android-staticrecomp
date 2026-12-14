#pragma once

#include <filesystem>
#include <memory>

#include <rex/cvar.h>
#include <rex/filesystem.h>
#include <rex/input/input_system.h>
#include <rex/rex_app.h>
#include <rex/ui/keybinds.h>

#include "touch_pad.h"

class Spiderman3App : public rex::ReXApp {
 public:
  using rex::ReXApp::ReXApp;

  static std::unique_ptr<rex::ui::WindowedApp> Create(
      rex::ui::WindowedAppContext& ctx) {
    return std::unique_ptr<Spiderman3App>(
        new Spiderman3App(ctx, "spiderman3", PPCImageConfig));
  }

 protected:
  void OnPreSetup(rex::RuntimeConfig& config) override {
#if defined(__ANDROID__)
    config.gpu_plugin = "fh1";
    if (rex::cvar::GetFlagByName("sm3_touch_controls") != "off" && config.input_factory) {
      config.input_factory = [base = config.input_factory](bool tool_mode) {
        auto input = base(tool_mode);
        if (!tool_mode) {
          if (auto* sys = dynamic_cast<rex::input::InputSystem*>(input.get())) {
            sys->AddDriver(sm3::ui::TouchPad::Get().CreateDriver());
          }
        }
        return input;
      };
    }
#else
    if (config.gpu_plugin.empty()) {
      config.gpu_plugin = "xenos";
    }
#endif
  }

  void OnConfigurePaths(rex::PathConfig& paths) override {
    if (!paths.game_data_root.empty()) {
      return;
    }
    const auto exe_dir = rex::filesystem::GetExecutableFolder();
    const auto release_assets = exe_dir / "assets";
    if (std::filesystem::is_regular_file(release_assets / "default.xex")) {
      paths.game_data_root = release_assets;
      return;
    }
    const auto development_assets = exe_dir / ".." / ".." / ".." / "assets";
    if (std::filesystem::is_regular_file(development_assets / "default.xex")) {
      paths.game_data_root = development_assets;
    } else {
      paths.game_data_root = release_assets;
    }
  }

  void OnPostSetup() override {
    if (auto* game_window = window()) {
      game_window->SetCursorVisibility(rex::ui::Window::CursorVisibility::kAutoHidden);
#if defined(__ANDROID__)
      if (rex::cvar::GetFlagByName("sm3_touch_controls") != "off") {
        auto& pad = sm3::ui::TouchPad::Get();
        game_window->AddInputListener(&pad, 0);
        pad.SetMenuCallback([this] {
          if (window()) {
            window()->app_context().CallInUIThreadDeferred([] { rex::ui::TriggerBind("bind_game_menu"); });
          }
        });
        pad.SetChangedCallback([this] {
          if (window()) {
            window()->app_context().CallInUIThreadDeferred([this] {
              if (window()) window()->RequestPaint();
            });
          }
        });
        if (imgui_drawer()) {
          touch_overlay_ = std::make_unique<sm3::ui::TouchOverlay>(imgui_drawer(), *game_window);
        }
      }
#endif
    }
  }

  void OnWindowFocusChanged(bool focused) override {
    rex::ReXApp::OnWindowFocusChanged(focused);
    if (auto* game_window = window()) {
      game_window->SetCursorVisibility(
          focused ? rex::ui::Window::CursorVisibility::kAutoHidden
                  : rex::ui::Window::CursorVisibility::kVisible);
    }
  }

 private:
  std::unique_ptr<sm3::ui::TouchOverlay> touch_overlay_;
};
