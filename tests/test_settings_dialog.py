"""Tests for Blink Reminder Settings UI, presets, custom values, and live runtime updates."""

from __future__ import annotations

import os
from pathlib import Path

import pytest
from PySide6.QtCore import QObject, Signal
from PySide6.QtGui import QImage
from PySide6.QtWidgets import QApplication

from luma.app_controller import LumaController
from luma.config import AppConfig, ReminderConfig, load_config
from luma.ui.settings_dialog import (
    COOLDOWN_MAX_S,
    COOLDOWN_MIN_S,
    THRESHOLD_MAX_S,
    THRESHOLD_MIN_S,
    THRESHOLD_PRESETS_S,
    SettingsDialog,
)
from luma.ui.tray import LumaTrayController

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


class _FakeWorker(QObject):
    frame_ready = Signal(QImage)
    snapshot_ready = Signal(object)
    finished = Signal()

    def __init__(self, config: AppConfig) -> None:
        super().__init__()
        self.config = config
        self.running = False
        self.updated_reminders: list[ReminderConfig] = []

    def isRunning(self) -> bool:
        return self.running

    def start(self) -> None:
        self.running = True

    def request_stop(self) -> None:
        self.running = False

    def wait(self, timeout_ms: int = 0) -> bool:
        self.running = False
        return True

    def set_preview_enabled(self, enabled: bool) -> None:
        pass

    def update_reminder_config(self, config: ReminderConfig) -> None:
        self.updated_reminders.append(config)


def test_settings_dialog_bounds_presets_and_custom_values(qapp: QApplication) -> None:
    cfg = load_config()
    dialog = SettingsDialog(cfg)

    assert dialog._threshold_spin.minimum() == THRESHOLD_MIN_S == 5.0
    assert dialog._threshold_spin.maximum() == THRESHOLD_MAX_S == 120.0
    assert dialog._threshold_spin.value() == 15.0

    assert dialog._cooldown_spin.minimum() == COOLDOWN_MIN_S == 10.0
    assert dialog._cooldown_spin.maximum() == COOLDOWN_MAX_S == 300.0
    assert dialog._cooldown_spin.value() == 30.0

    assert THRESHOLD_PRESETS_S == (10, 15, 20, 30, 45, 60)

    # Clicking preset updates spinbox and summary text.
    dialog._preset_buttons[45].click()
    assert dialog._threshold_spin.value() == 45.0
    assert "45.0 s" in dialog._current_summary_label.text()

    # Custom values outside presets are accepted within bounds.
    dialog._threshold_spin.setValue(22.5)
    dialog._cooldown_spin.setValue(75.0)

    updated = dialog.updated_config()
    assert updated.reminder.threshold_seconds == 22.5
    assert updated.reminder.cooldown_seconds == 75.0
    assert updated.preferences.sound_alerts_enabled is False
    assert updated.preferences.windows_toast_enabled is False
    dialog.close()


def test_runtime_settings_update_applies_live_without_restarting_worker(
    qapp: QApplication, tmp_path: Path
) -> None:
    workers: list[_FakeWorker] = []
    cfg_path = tmp_path / "luma_settings.json"
    cfg = load_config()

    tray = LumaTrayController(availability_check=lambda: False)
    controller = LumaController(
        cfg,
        config_path=cfg_path,
        worker_factory=lambda c: (workers.append(_FakeWorker(c)), workers[-1])[1],
        tray_controller=tray,
        notification_animation_ms=0,
        quit_on_exit=False,
    )
    controller.start()
    controller.start_monitoring()
    assert len(workers) == 1
    initial_worker = workers[0]

    # Edit settings via dialog model and apply live while worker is running.
    dialog = SettingsDialog(controller.config)
    dialog._preset_buttons[30].click()
    dialog._cooldown_spin.setValue(60.0)
    new_cfg = dialog.updated_config()
    dialog.close()

    controller.apply_config(new_cfg)

    # Worker was NOT restarted, still single worker, and received updated reminder config live.
    assert len(workers) == 1
    assert controller.active_worker is initial_worker
    assert len(initial_worker.updated_reminders) == 1
    assert initial_worker.updated_reminders[0].threshold_seconds == 30.0
    assert initial_worker.updated_reminders[0].cooldown_seconds == 60.0
    assert "30 s" in controller.dashboard._timer_hint.text()
    assert "60 s" in controller.dashboard._timer_hint.text()

    # Persisted to JSON file.
    reloaded = load_config(cfg_path)
    assert reloaded.reminder.threshold_seconds == 30.0
    assert reloaded.reminder.cooldown_seconds == 60.0

    controller.exit_application()
