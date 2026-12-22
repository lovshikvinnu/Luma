"""Blink reminder engine with independent threshold, cooldown, and face-loss pausing."""

from __future__ import annotations

import logging
import time

from luma.config import ReminderConfig
from luma.models import ReminderEvent

logger = logging.getLogger(__name__)


class ReminderEngine:
    """Decides when to emit a gentle blink reminder notification.

    Reminders fire only when:
    - A face is currently tracked (pauses during face loss).
    - Face-tracked time since the last blink meets or exceeds ``threshold_seconds``.
    - At least ``cooldown_seconds`` (measured on a monotonic clock) have passed
      since the previous reminder.

    ``threshold_seconds`` and ``cooldown_seconds`` are evaluated independently.
    """

    def __init__(self, config: ReminderConfig | None = None) -> None:
        cfg = config or ReminderConfig()
        if cfg.threshold_seconds <= 0.0:
            raise ValueError(f"threshold_seconds must be > 0, got {cfg.threshold_seconds}")
        if cfg.cooldown_seconds < 0.0:
            raise ValueError(f"cooldown_seconds must be >= 0, got {cfg.cooldown_seconds}")
        self._config = cfg
        self._last_reminder_ts: float | None = None

    @property
    def threshold_seconds(self) -> float:
        """Seconds without a blink required before issuing a reminder."""
        return self._config.threshold_seconds

    @property
    def cooldown_seconds(self) -> float:
        """Minimum monotonic seconds between consecutive reminder notifications."""
        return self._config.cooldown_seconds

    @property
    def last_reminder_timestamp(self) -> float | None:
        """Monotonic timestamp of the last emitted reminder, if any."""
        return self._last_reminder_ts

    def update_config(self, config: ReminderConfig) -> None:
        """Update reminder timing configuration safely without losing cooldown history."""
        if config.threshold_seconds <= 0.0:
            raise ValueError(f"threshold_seconds must be > 0, got {config.threshold_seconds}")
        if config.cooldown_seconds < 0.0:
            raise ValueError(f"cooldown_seconds must be >= 0, got {config.cooldown_seconds}")
        self._config = config
        logger.info(
            "Updated reminder settings live: threshold=%.1fs, cooldown=%.1fs",
            config.threshold_seconds,
            config.cooldown_seconds,
        )

    def reset(self) -> None:
        """Clear reminder cooldown history for a new monitoring session."""
        self._last_reminder_ts = None

    def remaining_cooldown_s(self, timestamp: float | None = None) -> float:
        """Monotonic seconds remaining before another reminder is permitted."""
        if self._last_reminder_ts is None:
            return 0.0
        now = time.monotonic() if timestamp is None else timestamp
        elapsed = now - self._last_reminder_ts
        return max(0.0, self._config.cooldown_seconds - elapsed)

    def evaluate(
        self,
        timestamp: float | None,
        face_detected: bool,
        elapsed_without_blink_s: float,
    ) -> ReminderEvent | None:
        """Evaluate whether a reminder should fire at monotonic ``timestamp``."""
        if not face_detected:
            return None

        if elapsed_without_blink_s < self._config.threshold_seconds:
            return None

        now = time.monotonic() if timestamp is None else timestamp
        if self._last_reminder_ts is not None:
            since_last = now - self._last_reminder_ts
            if since_last < self._config.cooldown_seconds:
                return None

        self._last_reminder_ts = now
        message = (
            f"Time to blink — no blink detected for {elapsed_without_blink_s:.1f} s."
        )
        logger.info(
            "Triggering blink reminder at %.2fs (elapsed=%.2fs, threshold=%.1fs, cooldown=%.1fs)",
            now,
            elapsed_without_blink_s,
            self._config.threshold_seconds,
            self._config.cooldown_seconds,
        )
        return ReminderEvent(
            timestamp=now,
            elapsed_without_blink_s=elapsed_without_blink_s,
            message=message,
        )
