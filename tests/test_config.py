"""Unit tests for JSON configuration loading, Phase 2 defaults, and persistence."""

from __future__ import annotations

import json
from dataclasses import replace
from pathlib import Path

import pytest

from luma.config import (
    DEFAULT_CONFIG_PATH,
    config_from_dict,
    load_config,
    save_config,
)


def test_loads_repository_default_config() -> None:
    cfg = load_config(DEFAULT_CONFIG_PATH)
    assert cfg.camera.mirror is True
    assert cfg.camera.width == 640
    assert cfg.camera.height == 480
    assert cfg.camera.fps == 15
    assert cfg.face_detection.active_inference_fps == 13.5
    assert cfg.face_detection.no_face_inference_fps == 4.0
    assert cfg.reminder.threshold_seconds == 15.0
    assert cfg.reminder.cooldown_seconds == 30.0
    assert cfg.blink_detection.ear_threshold == 0.21

    # Mandatory Phase 2.1 defaults
    assert not hasattr(cfg.reminder, "display_duration_seconds")
    assert cfg.preferences.notification_method == "reminder_notification"
    assert cfg.preferences.reminder_notification_enabled is True
    assert cfg.preferences.screen_break_reminder_enabled is True
    assert cfg.preferences.floating_widget_enabled is False
    assert cfg.preferences.floating_widget_visible is False
    assert cfg.preferences.sound_alerts_enabled is False
    assert cfg.preferences.windows_toast_enabled is False
    assert cfg.preferences.background_monitoring_enabled is True
    assert cfg.preferences.start_monitoring_on_launch is False
    assert cfg.preferences.minimize_to_tray_on_close is True


def test_missing_explicit_config_raises_file_not_found(tmp_path: Path) -> None:
    with pytest.raises(FileNotFoundError):
        load_config(tmp_path / "does_not_exist.json")


def test_invalid_threshold_raises_value_error() -> None:
    with pytest.raises(ValueError, match="ear_threshold"):
        config_from_dict({"blink_detection": {"ear_threshold": 1.2}})


def test_invalid_reminder_cooldown_raises_value_error() -> None:
    with pytest.raises(ValueError, match="cooldown_seconds"):
        config_from_dict({"reminder": {"cooldown_seconds": -5.0}})


def test_unknown_config_field_raises_value_error() -> None:
    with pytest.raises(ValueError, match="Unknown or invalid"):
        config_from_dict({"camera": {"nonexistent_key": 123}})


def test_sound_alerts_and_windows_toast_cannot_be_enabled_in_phase2() -> None:
    with pytest.raises(ValueError, match="sound_alerts_enabled"):
        config_from_dict({"preferences": {"sound_alerts_enabled": True}})

    with pytest.raises(ValueError, match="windows_toast_enabled"):
        config_from_dict({"preferences": {"windows_toast_enabled": True}})

    with pytest.raises(ValueError, match="notification_method"):
        config_from_dict({"preferences": {"notification_method": "windows_toast"}})


def test_loads_custom_json_config(tmp_path: Path) -> None:
    custom_path = tmp_path / "custom.json"
    custom_path.write_text(
        json.dumps(
            {
                "camera": {"device_index": 1, "mirror": False},
                "reminder": {"threshold_seconds": 12.0, "cooldown_seconds": 45.0},
            }
        ),
        encoding="utf-8",
    )
    cfg = load_config(custom_path)
    assert cfg.camera.device_index == 1
    assert cfg.camera.mirror is False
    assert cfg.reminder.threshold_seconds == 12.0
    assert cfg.reminder.cooldown_seconds == 45.0


def test_save_config_persists_preferences_atomically(tmp_path: Path) -> None:
    target = tmp_path / "prefs.json"
    base = load_config(DEFAULT_CONFIG_PATH)
    updated = replace(
        base,
        reminder=replace(
            base.reminder,
            threshold_seconds=10.5,
            cooldown_seconds=45.0,
        ),
        preferences=replace(
            base.preferences,
            reminder_notification_enabled=True,
            screen_break_reminder_enabled=False,
            floating_widget_enabled=True,
            floating_widget_visible=False,
            floating_widget_x=120,
            floating_widget_y=340,
            start_monitoring_on_launch=True,
            minimize_to_tray_on_close=False,
        ),
    )
    save_config(updated, target)

    reloaded = load_config(target)
    assert reloaded.reminder.threshold_seconds == 10.5
    assert reloaded.reminder.cooldown_seconds == 45.0
    assert reloaded.preferences.reminder_notification_enabled is True
    assert reloaded.preferences.screen_break_reminder_enabled is False
    assert reloaded.preferences.floating_widget_enabled is True
    assert reloaded.preferences.floating_widget_visible is False
    assert reloaded.preferences.floating_widget_x == 120
    assert reloaded.preferences.floating_widget_y == 340
    assert reloaded.preferences.start_monitoring_on_launch is True
    assert reloaded.preferences.minimize_to_tray_on_close is False
    assert reloaded.preferences.sound_alerts_enabled is False
    assert reloaded.preferences.windows_toast_enabled is False


def test_backward_compatible_with_legacy_phase1_and_phase2_configs(tmp_path: Path) -> None:
    # Phase 1 JSON without a 'preferences' section and legacy 8s threshold
    phase1_path = tmp_path / "phase1.json"
    phase1_path.write_text(
        json.dumps(
            {
                "camera": {"device_index": 0},
                "reminder": {"threshold_seconds": 8.0, "cooldown_seconds": 30.0},
            }
        ),
        encoding="utf-8",
    )
    cfg1 = load_config(phase1_path)
    assert cfg1.reminder.threshold_seconds == 8.0
    assert cfg1.reminder.cooldown_seconds == 30.0
    assert cfg1.preferences.notification_method == "reminder_notification"
    assert cfg1.preferences.sound_alerts_enabled is False

    # Phase 2 JSON using notification_method='floating_widget'
    phase2_path = tmp_path / "phase2.json"
    phase2_path.write_text(
        json.dumps(
            {
                "preferences": {
                    "notification_method": "floating_widget",
                    "floating_widget_enabled": True,
                    "floating_widget_visible": True,
                }
            }
        ),
        encoding="utf-8",
    )
    cfg2 = load_config(phase2_path)
    assert cfg2.preferences.notification_method == "floating_widget"
    assert cfg2.preferences.floating_widget_enabled is True

    # Legacy JSON containing removed display_duration_seconds is ignored cleanly
    legacy_duration_path = tmp_path / "legacy_duration.json"
    legacy_duration_path.write_text(
        json.dumps(
            {
                "reminder": {
                    "threshold_seconds": 12.0,
                    "cooldown_seconds": 25.0,
                    "display_duration_seconds": 2.0,
                }
            }
        ),
        encoding="utf-8",
    )
    cfg3 = load_config(legacy_duration_path)
    assert cfg3.reminder.threshold_seconds == 12.0
    assert cfg3.reminder.cooldown_seconds == 25.0
