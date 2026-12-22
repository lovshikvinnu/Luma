"""Temporal blink detector using Eye Aspect Ratio (EAR) state transitions."""

from __future__ import annotations

import logging
import math

from luma.config import BlinkDetectionConfig
from luma.models import BlinkEvent, EyeState

logger = logging.getLogger(__name__)


class BlinkDetector:
    """Detects blinks as temporally validated open -> closed -> open EAR transitions.

    After initialization or ``reset()``, the detector starts in ``EyeState.UNKNOWN``
    and requires an open-eye observation before it can begin tracking a blink. This
    prevents false positives when a face appears mid-blink or disappears while closed.
    """

    def __init__(self, config: BlinkDetectionConfig | None = None) -> None:
        cfg = config or BlinkDetectionConfig()
        if not 0.0 < cfg.ear_threshold < 1.0:
            raise ValueError(f"ear_threshold must be in (0, 1), got {cfg.ear_threshold}")
        if cfg.ear_hysteresis < 0.0:
            raise ValueError(f"ear_hysteresis must be >= 0, got {cfg.ear_hysteresis}")
        if cfg.min_blink_duration_s <= 0.0:
            raise ValueError(f"min_blink_duration_s must be > 0, got {cfg.min_blink_duration_s}")
        if cfg.max_blink_duration_s <= cfg.min_blink_duration_s:
            raise ValueError("max_blink_duration_s must exceed min_blink_duration_s")
        if cfg.min_consecutive_closed_frames < 1:
            raise ValueError(
                f"min_consecutive_closed_frames must be >= 1, got {cfg.min_consecutive_closed_frames}"
            )

        self._config = cfg
        self._close_threshold = cfg.ear_threshold
        self._open_threshold = cfg.ear_threshold + cfg.ear_hysteresis
        self._state: EyeState = EyeState.UNKNOWN
        self._closed_start_ts: float | None = None
        self._closed_frame_count: int = 0
        self._min_ear_in_closure: float = 1.0

    @property
    def state(self) -> EyeState:
        """Current eye state in the blink state machine."""
        return self._state

    @property
    def close_threshold(self) -> float:
        """EAR value below which eyes are classified as closed."""
        return self._close_threshold

    @property
    def open_threshold(self) -> float:
        """EAR value at or above which eyes are classified as open."""
        return self._open_threshold

    def reset(self) -> None:
        """Reset detector state (for example, on face loss or monitoring stop)."""
        self._state = EyeState.UNKNOWN
        self._closed_start_ts = None
        self._closed_frame_count = 0
        self._min_ear_in_closure = 1.0

    def update(self, ear: float | None, timestamp: float) -> BlinkEvent | None:
        """Feed one EAR observation and return a BlinkEvent if a valid blink finished.

        Passing ``ear=None`` signals missing eye tracking and resets the state machine.
        """
        if ear is None or not math.isfinite(ear):
            self.reset()
            return None

        if self._state is EyeState.UNKNOWN:
            if ear >= self._open_threshold:
                self._state = EyeState.OPEN
            return None

        if self._state is EyeState.OPEN:
            if ear < self._close_threshold:
                self._state = EyeState.CLOSED
                self._closed_start_ts = timestamp
                self._closed_frame_count = 1
                self._min_ear_in_closure = ear
            return None

        # Current state is CLOSED.
        if ear < self._open_threshold:
            self._closed_frame_count += 1
            if ear < self._min_ear_in_closure:
                self._min_ear_in_closure = ear
            return None

        # Transition CLOSED -> OPEN: validate duration and frame count.
        closed_start = self._closed_start_ts
        closed_frames = self._closed_frame_count
        min_ear = self._min_ear_in_closure

        self._state = EyeState.OPEN
        self._closed_start_ts = None
        self._closed_frame_count = 0
        self._min_ear_in_closure = 1.0

        if closed_start is None:
            return None

        duration = timestamp - closed_start
        if closed_frames < self._config.min_consecutive_closed_frames:
            logger.debug(
                "Rejected blink candidate: only %d closed frame(s) (min %d)",
                closed_frames,
                self._config.min_consecutive_closed_frames,
            )
            return None

        if duration < self._config.min_blink_duration_s:
            logger.debug(
                "Rejected blink candidate: duration %.3fs below min %.3fs",
                duration,
                self._config.min_blink_duration_s,
            )
            return None

        if duration > self._config.max_blink_duration_s:
            logger.debug(
                "Rejected blink candidate: duration %.3fs above max %.3fs",
                duration,
                self._config.max_blink_duration_s,
            )
            return None

        event = BlinkEvent(timestamp=timestamp, duration_s=duration, min_ear=min_ear)
        logger.debug(
            "Blink detected: duration=%.3fs frames=%d min_ear=%.3f",
            duration,
            closed_frames,
            min_ear,
        )
        return event
