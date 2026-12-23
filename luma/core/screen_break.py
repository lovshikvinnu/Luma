"""Independent 20-minute screen-break timer using a monotonic clock."""

from __future__ import annotations

import logging
import time

from luma.models import ScreenBreakEvent

logger = logging.getLogger(__name__)

SCREEN_BREAK_INTERVAL_SECONDS = 20.0 * 60.0  # 1200.0 s
SCREEN_BREAK_TITLE = "Time for a break!"
SCREEN_BREAK_MESSAGE = (
    "You've been at your screen for 20 minutes. Look away, get up, and take a "
    "short walk. Your eyes and body deserve a little break."
)


class ScreenBreakTracker:
    """Accumulates active monitoring time and emits recurring 20-minute break events.

    Completely independent from blink detection and ``ReminderEngine``.
    Counts only while monitoring is actively running and pauses when monitoring
    stops, the Windows session locks, or the system enters sleep.
    """

    def __init__(
        self,
        *,
        enabled: bool = True,
        interval_seconds: float = SCREEN_BREAK_INTERVAL_SECONDS,
    ) -> None:
        if interval_seconds <= 0.0:
            raise ValueError(f"interval_seconds must be > 0, got {interval_seconds}")
        self._enabled = enabled
        self._interval_seconds = interval_seconds
        self._accumulated_s: float = 0.0
        self._running: bool = False
        self._last_tick_ts: float | None = None

    @property
    def enabled(self) -> bool:
        """Return True if the 20-minute screen-break reminder is enabled."""
        return self._enabled

    @property
    def interval_seconds(self) -> float:
        """Active monitoring seconds required per screen-break reminder."""
        return self._interval_seconds

    @property
    def accumulated_active_s(self) -> float:
        """Accumulated active monitoring seconds in the current interval."""
        return self._accumulated_s

    @property
    def is_running(self) -> bool:
        """Return True while the active monitoring timer is currently counting."""
        return self._running

    def set_enabled(self, enabled: bool, timestamp: float | None = None) -> None:
        """Enable or disable the screen-break reminder cleanly."""
        if enabled == self._enabled:
            return
        self._enabled = enabled
        if not enabled:
            self._accumulated_s = 0.0
            self._last_tick_ts = None
            logger.info("20-minute screen-break reminder disabled.")
        else:
            now = time.monotonic() if timestamp is None else timestamp
            self._accumulated_s = 0.0
            self._last_tick_ts = now if self._running else None
            logger.info("20-minute screen-break reminder enabled.")

    def start(self, timestamp: float | None = None) -> None:
        """Start or resume counting active monitoring time."""
        if self._running:
            return
        now = time.monotonic() if timestamp is None else timestamp
        self._running = True
        self._last_tick_ts = now if self._enabled else None

    def pause(self, timestamp: float | None = None) -> None:
        """Pause counting and preserve accumulated time up to ``timestamp``."""
        if not self._running:
            return
        now = time.monotonic() if timestamp is None else timestamp
        if self._enabled and self._last_tick_ts is not None:
            delta = now - self._last_tick_ts
            if delta > 0.0:
                self._accumulated_s += delta
        self._running = False
        self._last_tick_ts = None

    def reset(self) -> None:
        """Reset accumulated time and stop the timer."""
        self._accumulated_s = 0.0
        self._running = False
        self._last_tick_ts = None

    def tick(self, timestamp: float | None = None) -> ScreenBreakEvent | None:
        """Advance elapsed active time and emit a ScreenBreakEvent every interval."""
        if not self._running or not self._enabled:
            return None

        now = time.monotonic() if timestamp is None else timestamp
        if self._last_tick_ts is not None:
            delta = now - self._last_tick_ts
            if delta > 0.0:
                self._accumulated_s += delta
        self._last_tick_ts = now

        if self._accumulated_s < self._interval_seconds:
            return None

        triggered_s = self._accumulated_s
        self._accumulated_s = 0.0
        logger.info("Triggering 20-minute screen-break reminder (active=%.1fs)", triggered_s)
        return ScreenBreakEvent(
            timestamp=now,
            accumulated_active_s=triggered_s,
            title=SCREEN_BREAK_TITLE,
            message=SCREEN_BREAK_MESSAGE,
        )
