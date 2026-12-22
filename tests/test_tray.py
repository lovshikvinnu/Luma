"""Unit tests for LumaTrayController initialization, menu, and unavailable-tray handling."""

from __future__ import annotations

import os

import pytest
from PySide6.QtCore import QObject, Signal
from PySide6.QtWidgets import QApplication, QSystemTrayIcon

from luma.ui.tray import LumaTrayController

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


class _FakeTrayIcon(QObject):
    activated = Signal(object)

    def __init__(self, icon, parent=None) -> None:
        super().__init__(parent)
        self.icon = icon
        self.tooltip = ""
        self.menu = None
        self.shown = False
        self.show_message_calls = 0

    def setToolTip(self, text: str) -> None:
        self.tooltip = text

    def setContextMenu(self, menu) -> None:
        self.menu = menu

    def setIcon(self, icon) -> None:
        self.icon = icon

    def show(self) -> None:
        self.shown = True

    def hide(self) -> None:
        self.shown = False

    def showMessage(self, *args, **kwargs) -> None:
        self.show_message_calls += 1


def test_tray_unavailable_is_handled_gracefully(qapp: QApplication) -> None:
    controller = LumaTrayController(availability_check=lambda: False)
    assert controller.initialize() is False
    assert controller.is_available is False
    # Updating state or hiding must safely no-op.
    controller.update_state(
        monitoring_running=True,
        widget_enabled=True,
        widget_visible=True,
        tooltip="Luma — Monitoring",
        icon_state="active",
    )
    controller.hide()


def test_tray_menu_contains_required_actions_and_emits_signals(qapp: QApplication) -> None:
    created: list[_FakeTrayIcon] = []

    def factory(icon, parent=None):
        fake = _FakeTrayIcon(icon, parent)
        created.append(fake)
        return fake

    controller = LumaTrayController(availability_check=lambda: True, tray_factory=factory)
    assert controller.initialize() is True
    assert controller.is_available is True
    assert len(created) == 1
    fake_tray = created[0]
    assert fake_tray.shown is True

    actions = controller.actions_map
    assert [
        actions["open"].text(),
        actions["show_widget"].text(),
        actions["hide_widget"].text(),
        actions["toggle_monitoring"].text(),
        actions["exit"].text(),
    ] == [
        "Open Luma",
        "Show Floating Widget",
        "Hide Floating Widget",
        "Start Monitoring",
        "Exit Luma",
    ]

    emitted: list[str] = []
    controller.open_dashboard_requested.connect(lambda: emitted.append("open"))
    controller.show_widget_requested.connect(lambda: emitted.append("show"))
    controller.hide_widget_requested.connect(lambda: emitted.append("hide"))
    controller.toggle_monitoring_requested.connect(lambda: emitted.append("toggle"))
    controller.exit_requested.connect(lambda: emitted.append("exit"))

    fake_tray.activated.emit(QSystemTrayIcon.ActivationReason.Trigger)
    actions["show_widget"].trigger()
    actions["hide_widget"].trigger()
    actions["toggle_monitoring"].trigger()
    actions["exit"].trigger()

    assert emitted == ["open", "show", "hide", "toggle", "exit"]
    assert fake_tray.show_message_calls == 0


def test_tray_state_updates_toggle_label_widget_buttons_and_tooltip(qapp: QApplication) -> None:
    created: list[_FakeTrayIcon] = []
    controller = LumaTrayController(
        availability_check=lambda: True,
        tray_factory=lambda icon, parent=None: (created.append(_FakeTrayIcon(icon, parent)), created[-1])[1],
    )
    controller.initialize()

    controller.update_state(
        monitoring_running=True,
        widget_enabled=True,
        widget_visible=True,
        tooltip="Luma — Monitoring (7 blinks)",
        icon_state="active",
    )
    actions = controller.actions_map
    assert actions["toggle_monitoring"].text() == "Stop Monitoring"
    assert actions["show_widget"].isEnabled() is False
    assert actions["hide_widget"].isEnabled() is True
    assert created[0].tooltip == "Luma — Monitoring (7 blinks)"

    controller.update_state(
        monitoring_running=False,
        widget_enabled=True,
        widget_visible=False,
        tooltip="Luma — Idle",
        icon_state="idle",
    )
    assert actions["toggle_monitoring"].text() == "Start Monitoring"
    assert actions["show_widget"].isEnabled() is True
    assert actions["hide_widget"].isEnabled() is False
    controller.hide()
    assert created[0].shown is False
