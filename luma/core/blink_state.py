"""Blink count and tracked-time state management with face-loss pausing."""

from __future__ import annotations

from luma.models import BlinkEvent


class BlinkStateTracker:
    """Tracks total blinks, last blink timestamp, and face-tracked time since last blink.

    Time since the last blink advances only while a face is actively tracked, so
    temporary face loss pauses the timer instead of causing false overdue states.
    """

    def __init__(self) -> None:
        self._total_blinks: int = 0
        self._last_blink_timestamp: float | None = None
        self._elapsed_without_blink_s: float = 0.0
        self._last_tick_ts: float | None = None
        self._tracking_active: bool = False

    @property
    def total_blinks(self) -> int:
        """Total valid blinks detected in the current session."""
        return self._total_blinks

    @property
    def last_blink_timestamp(self) -> float | None:
        """Timestamp of the most recent valid blink, or None if none detected yet."""
        return self._last_blink_timestamp

    @property
    def elapsed_without_blink_s(self) -> float:
        """Accumulated face-tracked seconds elapsed since the last blink."""
        return self._elapsed_without_blink_s

    @property
    def tracking_active(self) -> bool:
        """Whether the face-tracked timer is currently running."""
        return self._tracking_active

    def reset(self) -> None:
        """Reset all counters and timers for a new monitoring session."""
        self._total_blinks = 0
        self._last_blink_timestamp = None
        self._elapsed_without_blink_s = 0.0
        self._last_tick_ts = None
        self._tracking_active = False

    def update(
        self,
        timestamp: float,
        face_detected: bool,
        blink_event: BlinkEvent | None = None,
    ) -> float:
        """Advance state for a frame and return current elapsed seconds without a blink."""
        if self._last_tick_ts is not None and self._tracking_active:
            delta = timestamp - self._last_tick_ts
            if delta > 0.0:
                self._elapsed_without_blink_s += delta

        self._last_tick_ts = timestamp

        if not face_detected:
            self._tracking_active = False
            return self._elapsed_without_blink_s

        self._tracking_active = True
        if blink_event is not None:
            self._total_blinks += 1
            self._last_blink_timestamp = blink_event.timestamp
            self._elapsed_without_blink_s = 0.0

        return self._elapsed_without_blink_s
