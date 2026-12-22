"""Windows system tray integration for Luma using QSystemTrayIcon.

Reminders are intentionally NOT sent through ``QSystemTrayIcon.showMessage``
so Windows toast notifications remain disabled in Phase 2.
"""

from __future__ import annotations

import logging
from typing import Callable

from PySide6.QtCore import QObject, Signal
from PySide6.QtGui import QAction
from PySide6.QtWidgets import QMenu, QSystemTrayIcon

from luma.ui.icon import build_luma_icon

logger = logging.getLogger(__name__)


class LumaTrayController(QObject):
    """Manages the Luma system tray icon, tooltip, and context menu."""

    open_dashboard_requested = Signal()
    show_widget_requested = Signal()
    hide_widget_requested = Signal()
    toggle_monitoring_requested = Signal()
    exit_requested = Signal()

    def __init__(
        self,
        parent: QObject | None = None,
        *,
        availability_check: Callable[[], bool] | None = None,
        tray_factory: Callable[..., QSystemTrayIcon] | None = None,
    ) -> None:
        super().__init__(parent)
        self._availability_check = availability_check or QSystemTrayIcon.isSystemTrayAvailable
        self._tray_factory = tray_factory or QSystemTrayIcon
        self._tray: QSystemTrayIcon | None = None
        self._menu: QMenu | None = None

        self._open_action: QAction | None = None
        self._show_widget_action: QAction | None = None
        self._hide_widget_action: QAction | None = None
        self._toggle_monitoring_action: QAction | None = None
        self._exit_action: QAction | None = None

    @property
    def is_available(self) -> bool:
        """Return True if the system tray icon was initialized successfully."""
        return self._tray is not None

    @property
    def actions_map(self) -> dict[str, QAction]:
        """Expose tray menu actions cleanly for verification and testing."""
        actions: dict[str, QAction] = {}
        if self._open_action is not None:
            actions["open"] = self._open_action
        if self._show_widget_action is not None:
            actions["show_widget"] = self._show_widget_action
        if self._hide_widget_action is not None:
            actions["hide_widget"] = self._hide_widget_action
        if self._toggle_monitoring_action is not None:
            actions["toggle_monitoring"] = self._toggle_monitoring_action
        if self._exit_action is not None:
            actions["exit"] = self._exit_action
        return actions

    def initialize(self) -> bool:
        """Create and show the tray icon if the OS supports a system tray."""
        if self._tray is not None:
            return True

        try:
            available = bool(self._availability_check())
        except Exception:
            logger.warning("Failed checking system tray availability.", exc_info=True)
            return False

        if not available:
            logger.warning("System tray is not available on this system.")
            return False

        menu = QMenu()
        self._open_action = QAction("Open Luma", menu)
        self._open_action.triggered.connect(self.open_dashboard_requested.emit)
        menu.addAction(self._open_action)

        menu.addSeparator()

        self._show_widget_action = QAction("Show Floating Widget", menu)
        self._show_widget_action.triggered.connect(self.show_widget_requested.emit)
        menu.addAction(self._show_widget_action)

        self._hide_widget_action = QAction("Hide Floating Widget", menu)
        self._hide_widget_action.triggered.connect(self.hide_widget_requested.emit)
        menu.addAction(self._hide_widget_action)

        menu.addSeparator()

        self._toggle_monitoring_action = QAction("Start Monitoring", menu)
        self._toggle_monitoring_action.triggered.connect(self.toggle_monitoring_requested.emit)
        menu.addAction(self._toggle_monitoring_action)

        menu.addSeparator()

        self._exit_action = QAction("Exit Luma", menu)
        self._exit_action.triggered.connect(self.exit_requested.emit)
        menu.addAction(self._exit_action)

        tray = self._tray_factory(build_luma_icon("idle"), self)
        tray.setToolTip("Luma — Idle")
        tray.setContextMenu(menu)
        tray.activated.connect(self._on_activated)
        tray.show()

        self._menu = menu
        self._tray = tray
        logger.info("System tray icon initialized.")
        return True

    def _on_activated(self, reason: QSystemTrayIcon.ActivationReason) -> None:
        if reason in (
            QSystemTrayIcon.ActivationReason.Trigger,
            QSystemTrayIcon.ActivationReason.DoubleClick,
        ):
            self.open_dashboard_requested.emit()

    def update_state(
        self,
        *,
        monitoring_running: bool,
        widget_enabled: bool,
        widget_visible: bool,
        tooltip: str,
        icon_state: str = "idle",
    ) -> None:
        """Update menu item labels/enabled states, icon accent, and tooltip."""
        if self._toggle_monitoring_action is not None:
            self._toggle_monitoring_action.setText(
                "Stop Monitoring" if monitoring_running else "Start Monitoring"
            )
        if self._show_widget_action is not None:
            self._show_widget_action.setEnabled(widget_enabled and not widget_visible)
        if self._hide_widget_action is not None:
            self._hide_widget_action.setEnabled(widget_visible)

        if self._tray is not None:
            self._tray.setToolTip(tooltip)
            self._tray.setIcon(build_luma_icon(icon_state))

    def hide(self) -> None:
        """Hide and clean up the system tray icon."""
        if self._tray is not None:
            self._tray.hide()
