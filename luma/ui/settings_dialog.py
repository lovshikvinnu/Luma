"""Preferences dialog for Luma background monitoring and blink reminder timing."""

from __future__ import annotations

from dataclasses import replace

from PySide6.QtCore import Qt
from PySide6.QtWidgets import (
    QCheckBox,
    QDialog,
    QDoubleSpinBox,
    QFormLayout,
    QFrame,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QVBoxLayout,
    QWidget,
)

from luma.config import AppConfig

THRESHOLD_MIN_S = 5.0
THRESHOLD_MAX_S = 120.0
THRESHOLD_PRESETS_S: tuple[int, ...] = (10, 15, 20, 30, 45, 60)

COOLDOWN_MIN_S = 10.0
COOLDOWN_MAX_S = 300.0

_DIALOG_STYLESHEET = """
QDialog {
    background-color: #0F172A;
    color: #F8FAFC;
    font-family: "Segoe UI", "Inter", sans-serif;
}

QLabel {
    color: #CBD5E1;
    font-size: 13px;
}

QLabel#DialogTitle {
    color: #F8FAFC;
    font-size: 18px;
    font-weight: 700;
}

QLabel#SectionTitle {
    color: #F8FAFC;
    font-size: 13px;
    font-weight: 700;
    letter-spacing: 0.3px;
}

QLabel#CurrentSummary {
    color: #7DD3FC;
    font-size: 12px;
    font-weight: 600;
}

QLabel#InfoValue {
    color: #94A3B8;
    font-size: 12px;
}

QFrame#SectionCard {
    background-color: #1E293B;
    border: 1px solid #334155;
    border-radius: 10px;
}

QCheckBox {
    color: #F8FAFC;
    font-size: 13px;
    spacing: 8px;
}

QCheckBox:disabled {
    color: #64748B;
}

QDoubleSpinBox {
    background-color: #0F172A;
    color: #F8FAFC;
    border: 1px solid #334155;
    border-radius: 6px;
    padding: 5px 8px;
    font-size: 13px;
    min-width: 110px;
}

QPushButton#PresetBtn {
    background-color: #0F172A;
    color: #CBD5E1;
    border: 1px solid #334155;
    border-radius: 6px;
    padding: 4px 9px;
    font-size: 12px;
    font-weight: 600;
}

QPushButton#PresetBtn:hover {
    border-color: #38BDF8;
    color: #F8FAFC;
}

QPushButton#PresetBtn[active="true"] {
    background-color: #0C4A6E;
    color: #7DD3FC;
    border: 1px solid #38BDF8;
}

QPushButton#SaveBtn {
    background-color: #38BDF8;
    color: #0F172A;
    border: none;
    border-radius: 8px;
    padding: 8px 18px;
    font-size: 13px;
    font-weight: 700;
}

QPushButton#SaveBtn:hover {
    background-color: #7DD3FC;
}

QPushButton#CancelBtn {
    background-color: #1E293B;
    color: #F8FAFC;
    border: 1px solid #475569;
    border-radius: 8px;
    padding: 8px 18px;
    font-size: 13px;
    font-weight: 600;
}

QPushButton#CancelBtn:hover {
    background-color: #334155;
}
"""


class SettingsDialog(QDialog):
    """Modal dialog for editing Luma user preferences and blink reminder timing."""

    def __init__(self, config: AppConfig, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self._config = config
        self._preset_buttons: dict[int, QPushButton] = {}
        self.setWindowTitle("Luma — Preferences")
        self.setModal(True)
        self.setMinimumWidth(480)
        self.setStyleSheet(_DIALOG_STYLESHEET)
        self._build_ui()

    def _build_ui(self) -> None:
        root = QVBoxLayout(self)
        root.setContentsMargins(20, 18, 20, 18)
        root.setSpacing(14)

        title = QLabel("Preferences")
        title.setObjectName("DialogTitle")
        root.addWidget(title)

        prefs = self._config.preferences
        rem = self._config.reminder

        # Section: Blink Reminder Settings
        reminder_card = QFrame()
        reminder_card.setObjectName("SectionCard")
        rem_layout = QVBoxLayout(reminder_card)
        rem_layout.setContentsMargins(14, 12, 14, 12)
        rem_layout.setSpacing(10)

        section_title = QLabel("Blink Reminder Settings")
        section_title.setObjectName("SectionTitle")
        rem_layout.addWidget(section_title)

        self._current_summary_label = QLabel("")
        self._current_summary_label.setObjectName("CurrentSummary")
        self._current_summary_label.setWordWrap(True)
        rem_layout.addWidget(self._current_summary_label)

        form = QFormLayout()
        form.setSpacing(10)

        self._threshold_spin = QDoubleSpinBox()
        self._threshold_spin.setRange(THRESHOLD_MIN_S, THRESHOLD_MAX_S)
        self._threshold_spin.setSingleStep(1.0)
        self._threshold_spin.setDecimals(1)
        self._threshold_spin.setSuffix(" s")
        self._threshold_spin.setValue(
            max(THRESHOLD_MIN_S, min(THRESHOLD_MAX_S, rem.threshold_seconds))
        )
        self._threshold_spin.valueChanged.connect(self._on_timing_changed)
        form.addRow("Time without blinking before reminder:", self._threshold_spin)

        presets_row = QHBoxLayout()
        presets_row.setSpacing(6)
        for seconds in THRESHOLD_PRESETS_S:
            btn = QPushButton(f"{seconds}s")
            btn.setObjectName("PresetBtn")
            btn.setCursor(Qt.CursorShape.PointingHandCursor)
            btn.clicked.connect(lambda _checked=False, s=seconds: self._apply_threshold_preset(s))
            self._preset_buttons[seconds] = btn
            presets_row.addWidget(btn)
        presets_row.addStretch(1)
        form.addRow("Quick presets:", presets_row)

        self._cooldown_spin = QDoubleSpinBox()
        self._cooldown_spin.setRange(COOLDOWN_MIN_S, COOLDOWN_MAX_S)
        self._cooldown_spin.setSingleStep(5.0)
        self._cooldown_spin.setDecimals(1)
        self._cooldown_spin.setSuffix(" s")
        self._cooldown_spin.setValue(
            max(COOLDOWN_MIN_S, min(COOLDOWN_MAX_S, rem.cooldown_seconds))
        )
        self._cooldown_spin.valueChanged.connect(self._on_timing_changed)
        form.addRow("Reminder cooldown:", self._cooldown_spin)

        notif_label = QLabel("Floating reminder notification (dismisses on blink)")
        notif_label.setObjectName("InfoValue")
        form.addRow("Notification method:", notif_label)

        rem_layout.addLayout(form)
        root.addWidget(reminder_card)

        # General background & notification preferences
        self._reminder_notif_cb = QCheckBox("Show temporary floating reminder notification")
        self._reminder_notif_cb.setChecked(prefs.reminder_notification_enabled)
        root.addWidget(self._reminder_notif_cb)

        self._screen_break_cb = QCheckBox("Enable 20-minute screen-break reminder")
        self._screen_break_cb.setChecked(prefs.screen_break_reminder_enabled)
        root.addWidget(self._screen_break_cb)

        self._widget_enabled_cb = QCheckBox("Enable permanent floating widget (optional)")
        self._widget_enabled_cb.setChecked(prefs.floating_widget_enabled)
        root.addWidget(self._widget_enabled_cb)

        self._widget_visible_cb = QCheckBox("Show permanent floating widget now")
        self._widget_visible_cb.setChecked(
            prefs.floating_widget_visible and prefs.floating_widget_enabled
        )
        self._widget_visible_cb.setEnabled(prefs.floating_widget_enabled)
        self._widget_enabled_cb.toggled.connect(self._on_widget_enabled_toggled)
        root.addWidget(self._widget_visible_cb)

        self._autostart_cb = QCheckBox("Start monitoring automatically on launch")
        self._autostart_cb.setChecked(prefs.start_monitoring_on_launch)
        root.addWidget(self._autostart_cb)

        self._minimize_tray_cb = QCheckBox("Minimize to system tray when closing dashboard")
        self._minimize_tray_cb.setChecked(prefs.minimize_to_tray_on_close)
        root.addWidget(self._minimize_tray_cb)

        self._sound_cb = QCheckBox("Sound alerts (disabled and unavailable)")
        self._sound_cb.setChecked(False)
        self._sound_cb.setEnabled(False)
        root.addWidget(self._sound_cb)

        buttons = QHBoxLayout()
        buttons.addStretch(1)

        cancel_btn = QPushButton("Cancel")
        cancel_btn.setObjectName("CancelBtn")
        cancel_btn.clicked.connect(self.reject)
        buttons.addWidget(cancel_btn)

        save_btn = QPushButton("Save Preferences")
        save_btn.setObjectName("SaveBtn")
        save_btn.clicked.connect(self.accept)
        buttons.addWidget(save_btn)

        root.addLayout(buttons)

        self._sync_timing_display()

    def _apply_threshold_preset(self, seconds: int) -> None:
        self._threshold_spin.setValue(float(seconds))

    def _on_timing_changed(self, _value: float) -> None:
        self._sync_timing_display()

    def _sync_timing_display(self) -> None:
        threshold = float(self._threshold_spin.value())
        cooldown = float(self._cooldown_spin.value())
        self._current_summary_label.setText(
            f"Configured: {self._config.reminder.threshold_seconds:.1f} s threshold / "
            f"{self._config.reminder.cooldown_seconds:.1f} s cooldown  ·  "
            f"Selected: {threshold:.1f} s / {cooldown:.1f} s"
        )
        for sec, btn in self._preset_buttons.items():
            is_active = abs(threshold - float(sec)) < 1e-6
            btn.setProperty("active", "true" if is_active else "false")
            btn.style().unpolish(btn)
            btn.style().polish(btn)

    def _on_widget_enabled_toggled(self, checked: bool) -> None:
        self._widget_visible_cb.setEnabled(checked)
        if not checked:
            self._widget_visible_cb.setChecked(False)

    def updated_config(self) -> AppConfig:
        """Return a new AppConfig reflecting the user's edited preferences."""
        widget_enabled = self._widget_enabled_cb.isChecked()
        widget_visible = widget_enabled and self._widget_visible_cb.isChecked()
        new_prefs = replace(
            self._config.preferences,
            notification_method="reminder_notification",
            reminder_notification_enabled=self._reminder_notif_cb.isChecked(),
            screen_break_reminder_enabled=self._screen_break_cb.isChecked(),
            floating_widget_enabled=widget_enabled,
            floating_widget_visible=widget_visible,
            start_monitoring_on_launch=self._autostart_cb.isChecked(),
            minimize_to_tray_on_close=self._minimize_tray_cb.isChecked(),
            sound_alerts_enabled=False,
            windows_toast_enabled=False,
        )
        new_reminder = replace(
            self._config.reminder,
            threshold_seconds=float(self._threshold_spin.value()),
            cooldown_seconds=float(self._cooldown_spin.value()),
        )
        return replace(self._config, preferences=new_prefs, reminder=new_reminder)
