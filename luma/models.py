"""Shared data models and enumerations for Luma."""

from __future__ import annotations

from dataclasses import dataclass
from enum import Enum
from typing import Sequence


Point2D = tuple[float, float]


class CameraStatus(str, Enum):
    """Represents the lifecycle state of the webcam device."""

    DISCONNECTED = "disconnected"
    CONNECTING = "connecting"
    ACTIVE = "active"
    UNAVAILABLE = "unavailable"
    ERROR = "error"


class MonitoringStatus(str, Enum):
    """Represents the high-level monitoring status displayed in the UI."""

    IDLE = "idle"
    STARTING = "starting"
    MONITORING = "monitoring"
    FACE_NOT_DETECTED = "face_not_detected"
    STOPPING = "stopping"
    ERROR = "error"


class EyeState(str, Enum):
    """Internal eye-openness state used by the blink detector."""

    UNKNOWN = "unknown"
    OPEN = "open"
    CLOSED = "closed"


@dataclass(frozen=True, slots=True)
class EyeLandmarks:
    """Six ordered 2D eye landmark points in pixel coordinates.

    Point ordering follows the standard EAR convention:
    (corner_a, upper_a, upper_b, corner_b, lower_b, lower_a),
    where upper_a aligns vertically with lower_a and upper_b with lower_b.
    """

    left: tuple[Point2D, Point2D, Point2D, Point2D, Point2D, Point2D]
    right: tuple[Point2D, Point2D, Point2D, Point2D, Point2D, Point2D]

    @property
    def all_points(self) -> Sequence[Point2D]:
        """Return all 12 eye landmark coordinates."""
        return (*self.left, *self.right)


@dataclass(frozen=True, slots=True)
class BlinkEvent:
    """Emitted when a temporally valid blink completes."""

    timestamp: float
    duration_s: float
    min_ear: float


@dataclass(frozen=True, slots=True)
class ReminderEvent:
    """Emitted when the user has not blinked for the configured threshold."""

    timestamp: float
    elapsed_without_blink_s: float
    message: str


@dataclass(frozen=True, slots=True)
class ScreenBreakEvent:
    """Emitted after every 20 minutes of accumulated active monitoring."""

    timestamp: float
    accumulated_active_s: float
    title: str
    message: str


@dataclass(frozen=True, slots=True)
class MonitoringSnapshot:
    """Thread-safe snapshot sent from the monitoring worker to the UI."""

    monitoring_status: MonitoringStatus
    camera_status: CameraStatus
    face_detected: bool
    total_blinks: int
    time_since_last_blink_s: float
    timer_paused: bool
    current_ear: float | None
    left_ear: float | None
    right_ear: float | None
    status_message: str
    last_blink_timestamp: float | None = None
    reminder_event: ReminderEvent | None = None
    blink_event: BlinkEvent | None = None
