"""Configuration schema, JSON loading, persistence, and validation for Luma."""

from __future__ import annotations

import json
import logging
import os
import tempfile
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Any

logger = logging.getLogger(__name__)

PROJECT_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CONFIG_PATH = PROJECT_ROOT / "config" / "default_config.json"


@dataclass(frozen=True, slots=True)
class CameraConfig:
    """Webcam capture settings."""

    device_index: int = 0
    width: int = 1280
    height: int = 720
    fps: int = 30
    mirror: bool = True
    backend: str = "auto"


@dataclass(frozen=True, slots=True)
class FaceDetectionConfig:
    """MediaPipe Face Landmarker settings."""

    model_path: str = "models/face_landmarker.task"
    min_face_detection_confidence: float = 0.5
    min_face_presence_confidence: float = 0.5
    min_tracking_confidence: float = 0.5

    def resolve_model_path(self, base_dir: Path = PROJECT_ROOT) -> Path:
        """Resolve model_path relative to base_dir when not absolute."""
        path = Path(self.model_path)
        return path if path.is_absolute() else base_dir / path


@dataclass(frozen=True, slots=True)
class BlinkDetectionConfig:
    """Eye Aspect Ratio blink detection and temporal validation settings."""

    ear_threshold: float = 0.21
    ear_hysteresis: float = 0.02
    min_blink_duration_s: float = 0.05
    max_blink_duration_s: float = 0.5
    min_consecutive_closed_frames: int = 2


@dataclass(frozen=True, slots=True)
class ReminderConfig:
    """Blink reminder timing settings."""

    threshold_seconds: float = 15.0
    cooldown_seconds: float = 30.0


@dataclass(frozen=True, slots=True)
class UIConfig:
    """Desktop interface display settings."""

    preview_width: int = 640
    preview_height: int = 360
    draw_eye_landmarks: bool = True


@dataclass(frozen=True, slots=True)
class PreferencesConfig:
    """User preferences for background monitoring, tray, and reminders.

    In Phase 2.1, Luma monitors silently in the background and surfaces
    temporary floating reminder notifications when the threshold is exceeded.
    The permanent floating widget is optional and disabled by default; sound
    alerts and Windows toast notifications are intentionally disabled.
    """

    notification_method: str = "reminder_notification"
    reminder_notification_enabled: bool = True
    floating_widget_enabled: bool = False
    floating_widget_visible: bool = False
    floating_widget_x: int | None = None
    floating_widget_y: int | None = None
    start_monitoring_on_launch: bool = False
    minimize_to_tray_on_close: bool = True
    sound_alerts_enabled: bool = False
    windows_toast_enabled: bool = False
    background_monitoring_enabled: bool = True


@dataclass(frozen=True, slots=True)
class AppConfig:
    """Root application configuration."""

    camera: CameraConfig = field(default_factory=CameraConfig)
    face_detection: FaceDetectionConfig = field(default_factory=FaceDetectionConfig)
    blink_detection: BlinkDetectionConfig = field(default_factory=BlinkDetectionConfig)
    reminder: ReminderConfig = field(default_factory=ReminderConfig)
    ui: UIConfig = field(default_factory=UIConfig)
    preferences: PreferencesConfig = field(default_factory=PreferencesConfig)


def _validate_probability(name: str, value: float) -> None:
    if not 0.0 < value <= 1.0:
        raise ValueError(f"{name} must be in (0, 1], got {value}")


def validate_config(config: AppConfig) -> AppConfig:
    """Validate configuration values and raise ValueError on invalid inputs."""
    cam = config.camera
    if cam.device_index < 0:
        raise ValueError(f"camera.device_index must be >= 0, got {cam.device_index}")
    if cam.width <= 0 or cam.height <= 0:
        raise ValueError(f"camera resolution must be positive, got {cam.width}x{cam.height}")
    if cam.fps <= 0:
        raise ValueError(f"camera.fps must be > 0, got {cam.fps}")
    if cam.backend not in {"auto", "dshow", "msmf", "default"}:
        raise ValueError(
            f"camera.backend must be one of auto/dshow/msmf/default, got {cam.backend!r}"
        )

    fd = config.face_detection
    if not fd.model_path.strip():
        raise ValueError("face_detection.model_path must not be empty")
    _validate_probability(
        "face_detection.min_face_detection_confidence", fd.min_face_detection_confidence
    )
    _validate_probability(
        "face_detection.min_face_presence_confidence", fd.min_face_presence_confidence
    )
    _validate_probability(
        "face_detection.min_tracking_confidence", fd.min_tracking_confidence
    )

    bd = config.blink_detection
    if not 0.0 < bd.ear_threshold < 1.0:
        raise ValueError(f"blink_detection.ear_threshold must be in (0, 1), got {bd.ear_threshold}")
    if bd.ear_hysteresis < 0.0 or bd.ear_threshold + bd.ear_hysteresis >= 1.0:
        raise ValueError(
            f"blink_detection.ear_hysteresis invalid with threshold {bd.ear_threshold}: {bd.ear_hysteresis}"
        )
    if bd.min_blink_duration_s <= 0.0:
        raise ValueError(
            f"blink_detection.min_blink_duration_s must be > 0, got {bd.min_blink_duration_s}"
        )
    if bd.max_blink_duration_s <= bd.min_blink_duration_s:
        raise ValueError(
            "blink_detection.max_blink_duration_s must be greater than min_blink_duration_s"
        )
    if bd.min_consecutive_closed_frames < 1:
        raise ValueError(
            f"blink_detection.min_consecutive_closed_frames must be >= 1, got {bd.min_consecutive_closed_frames}"
        )

    rem = config.reminder
    if rem.threshold_seconds <= 0.0:
        raise ValueError(f"reminder.threshold_seconds must be > 0, got {rem.threshold_seconds}")
    if rem.cooldown_seconds < 0.0:
        raise ValueError(f"reminder.cooldown_seconds must be >= 0, got {rem.cooldown_seconds}")

    ui = config.ui
    if ui.preview_width <= 0 or ui.preview_height <= 0:
        raise ValueError(
            f"ui preview size must be positive, got {ui.preview_width}x{ui.preview_height}"
        )

    prefs = config.preferences
    if prefs.notification_method not in {"reminder_notification", "floating_widget"}:
        raise ValueError(
            f"preferences.notification_method must be 'reminder_notification' or 'floating_widget', "
            f"got {prefs.notification_method!r}"
        )
    if prefs.sound_alerts_enabled:
        raise ValueError("preferences.sound_alerts_enabled must be false")
    if prefs.windows_toast_enabled:
        raise ValueError("preferences.windows_toast_enabled must be false")
    if prefs.floating_widget_x is not None and not isinstance(prefs.floating_widget_x, int):
        raise ValueError("preferences.floating_widget_x must be an integer or null")
    if prefs.floating_widget_y is not None and not isinstance(prefs.floating_widget_y, int):
        raise ValueError("preferences.floating_widget_y must be an integer or null")

    return config


def _section_dict(raw: dict[str, Any], key: str) -> dict[str, Any]:
    value = raw.get(key, {})
    if not isinstance(value, dict):
        raise ValueError(f"Configuration section {key!r} must be a JSON object")
    return value


def config_from_dict(raw: dict[str, Any]) -> AppConfig:
    """Build and validate an AppConfig from a dictionary."""
    if not isinstance(raw, dict):
        raise ValueError("Configuration root must be a JSON object")

    cam_raw = _section_dict(raw, "camera")
    fd_raw = _section_dict(raw, "face_detection")
    bd_raw = _section_dict(raw, "blink_detection")
    rem_raw = dict(_section_dict(raw, "reminder"))
    # Backward compatibility: ignore legacy auto-dismiss duration field removed in favor of blink dismissal.
    rem_raw.pop("display_duration_seconds", None)
    ui_raw = _section_dict(raw, "ui")
    prefs_raw = _section_dict(raw, "preferences")

    try:
        config = AppConfig(
            camera=CameraConfig(**cam_raw),
            face_detection=FaceDetectionConfig(**fd_raw),
            blink_detection=BlinkDetectionConfig(**bd_raw),
            reminder=ReminderConfig(**rem_raw),
            ui=UIConfig(**ui_raw),
            preferences=PreferencesConfig(**prefs_raw),
        )
    except TypeError as exc:
        raise ValueError(f"Unknown or invalid configuration field: {exc}") from exc

    return validate_config(config)


def config_to_dict(config: AppConfig) -> dict[str, Any]:
    """Serialize a validated AppConfig into a JSON-compatible dictionary."""
    validate_config(config)
    return asdict(config)


def load_config(path: Path | str | None = None) -> AppConfig:
    """Load application configuration from a JSON file.

    Falls back to built-in defaults only if ``path`` is ``None`` and the default
    config file does not exist. Explicit missing paths raise ``FileNotFoundError``.
    """
    target = Path(path) if path is not None else DEFAULT_CONFIG_PATH
    if not target.exists():
        if path is None:
            logger.warning("Default config not found at %s; using built-in defaults.", target)
            return validate_config(AppConfig())
        raise FileNotFoundError(f"Configuration file not found: {target}")

    logger.info("Loading configuration from %s", target)
    with target.open("r", encoding="utf-8") as handle:
        raw = json.load(handle)
    return config_from_dict(raw)


def save_config(config: AppConfig, path: Path | str | None = None) -> Path:
    """Atomically persist a validated AppConfig to a JSON file."""
    target = Path(path) if path is not None else DEFAULT_CONFIG_PATH
    payload = json.dumps(config_to_dict(config), indent=2) + "\n"
    target.parent.mkdir(parents=True, exist_ok=True)

    fd, tmp_name = tempfile.mkstemp(
        dir=str(target.parent),
        prefix=f".{target.stem}_",
        suffix=".tmp",
    )
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            handle.write(payload)
        os.replace(tmp_name, target)
    except Exception:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise

    logger.info("Saved configuration to %s", target)
    return target
