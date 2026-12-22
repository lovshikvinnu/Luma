"""Unit tests for ReminderEngine thresholds, cooldowns, blink resets, and live updates."""

from __future__ import annotations

import math

from luma.config import ReminderConfig
from luma.core.blink_state import BlinkStateTracker
from luma.core.reminder import ReminderEngine
from luma.models import BlinkEvent


def test_default_threshold_and_cooldown() -> None:
    engine = ReminderEngine()
    assert engine.threshold_seconds == 15.0
    assert engine.cooldown_seconds == 30.0


def test_reminder_triggers_only_when_threshold_reached() -> None:
    engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=30.0))

    assert engine.evaluate(timestamp=5.0, face_detected=True, elapsed_without_blink_s=5.0) is None
    assert engine.evaluate(timestamp=14.9, face_detected=True, elapsed_without_blink_s=14.9) is None

    event = engine.evaluate(timestamp=15.0, face_detected=True, elapsed_without_blink_s=15.0)
    assert event is not None
    assert event.timestamp == 15.0
    assert math.isclose(event.elapsed_without_blink_s, 15.0)
    assert "blink" in event.message.lower()


def test_different_inactivity_thresholds() -> None:
    for threshold in (5.0, 10.0, 20.0, 45.0, 60.0, 120.0):
        engine = ReminderEngine(ReminderConfig(threshold_seconds=threshold, cooldown_seconds=30.0))
        assert engine.evaluate(threshold - 0.1, True, threshold - 0.1) is None
        event = engine.evaluate(threshold, True, threshold)
        assert event is not None
        assert math.isclose(event.elapsed_without_blink_s, threshold)


def test_reminder_respects_different_cooldowns_and_avoids_repeats() -> None:
    for cooldown in (10.0, 30.0, 90.0, 300.0):
        engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=cooldown))

        first = engine.evaluate(timestamp=20.0, face_detected=True, elapsed_without_blink_s=15.0)
        assert first is not None

        # Condition unchanged inside cooldown -> must not repeat.
        assert engine.evaluate(timestamp=20.0 + 1.0, face_detected=True, elapsed_without_blink_s=16.0) is None
        assert engine.evaluate(
            timestamp=20.0 + cooldown - 0.1,
            face_detected=True,
            elapsed_without_blink_s=15.0 + cooldown - 0.1,
        ) is None

        # At cooldown expiration -> allowed to trigger again.
        second = engine.evaluate(
            timestamp=20.0 + cooldown,
            face_detected=True,
            elapsed_without_blink_s=15.0 + cooldown,
        )
        assert second is not None


def test_threshold_and_cooldown_are_independent_when_threshold_exceeds_cooldown() -> None:
    # Threshold (45s) > Cooldown (10s): after a blink, even once 10s cooldown expires,
    # the next reminder still waits for the full 45s inactivity threshold.
    engine = ReminderEngine(ReminderConfig(threshold_seconds=45.0, cooldown_seconds=10.0))
    tracker = BlinkStateTracker()

    tracker.update(0.0, face_detected=True)
    elapsed = tracker.update(45.0, face_detected=True)
    assert engine.evaluate(45.0, True, elapsed) is not None

    # User blinks at t=46.0 -> timer resets to 0.0 s.
    elapsed = tracker.update(46.0, face_detected=True, blink_event=BlinkEvent(46.0, 0.12, 0.11))
    assert elapsed == 0.0

    # At t=60.0 (14s after first reminder, so 10s cooldown already expired),
    # elapsed is only 14.0s (< 45.0s threshold) -> must NOT fire.
    elapsed = tracker.update(60.0, face_detected=True)
    assert engine.evaluate(60.0, True, elapsed) is None

    # At t=91.0 (45s since blink at t=46.0) -> fires.
    elapsed = tracker.update(91.0, face_detected=True)
    assert engine.evaluate(91.0, True, elapsed) is not None


def test_reminder_suppressed_when_face_not_detected() -> None:
    engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=30.0))

    assert engine.evaluate(timestamp=20.0, face_detected=False, elapsed_without_blink_s=20.0) is None
    assert engine.last_reminder_timestamp is None


def test_runtime_config_update_applies_without_resetting_cooldown_history() -> None:
    engine = ReminderEngine(ReminderConfig(threshold_seconds=15.0, cooldown_seconds=30.0))

    assert engine.evaluate(timestamp=15.0, face_detected=True, elapsed_without_blink_s=15.0) is not None

    # Increase threshold to 45s and cooldown to 60s at runtime.
    engine.update_config(ReminderConfig(threshold_seconds=45.0, cooldown_seconds=60.0))
    assert engine.threshold_seconds == 45.0
    assert engine.cooldown_seconds == 60.0

    # At t=45.0, elapsed=45s meets new threshold, but new 60s cooldown since t=15s blocks it.
    assert engine.evaluate(timestamp=45.0, face_detected=True, elapsed_without_blink_s=45.0) is None

    # At t=75.0 (60s after t=15.0), cooldown expires and threshold is met -> fires.
    assert engine.evaluate(timestamp=75.0, face_detected=True, elapsed_without_blink_s=75.0) is not None


def test_monotonic_clock_default_and_reset() -> None:
    engine = ReminderEngine(ReminderConfig(threshold_seconds=5.0, cooldown_seconds=10.0))

    assert engine.evaluate(timestamp=None, face_detected=True, elapsed_without_blink_s=5.0) is not None
    assert engine.remaining_cooldown_s(None) > 0.0
    assert engine.evaluate(timestamp=None, face_detected=True, elapsed_without_blink_s=6.0) is None

    engine.reset()
    assert engine.remaining_cooldown_s(None) == 0.0
