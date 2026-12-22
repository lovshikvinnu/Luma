"""Unit tests for BlinkStateTracker and face-loss timer pausing."""

from __future__ import annotations

import math

from luma.core.blink_state import BlinkStateTracker
from luma.models import BlinkEvent


def test_tracks_blinks_and_resets_elapsed_timer() -> None:
    tracker = BlinkStateTracker()

    assert tracker.update(0.0, face_detected=True) == 0.0
    assert math.isclose(tracker.update(3.5, face_detected=True), 3.5)

    blink = BlinkEvent(timestamp=4.0, duration_s=0.14, min_ear=0.11)
    elapsed = tracker.update(4.0, face_detected=True, blink_event=blink)

    assert elapsed == 0.0
    assert tracker.total_blinks == 1
    assert tracker.last_blink_timestamp == 4.0

    assert math.isclose(tracker.update(6.2, face_detected=True), 2.2)


def test_pauses_elapsed_timer_when_face_is_lost() -> None:
    tracker = BlinkStateTracker()

    tracker.update(0.0, face_detected=True)
    assert math.isclose(tracker.update(5.0, face_detected=True), 5.0)

    # Face leaves frame at t=6.0 (elapsed becomes 6.0 s, then pauses).
    assert math.isclose(tracker.update(6.0, face_detected=False), 6.0)
    assert not tracker.tracking_active

    # 20 seconds pass with no face detected -> elapsed stays paused at 6.0 s.
    assert math.isclose(tracker.update(16.0, face_detected=False), 6.0)
    assert math.isclose(tracker.update(26.0, face_detected=False), 6.0)

    # Face returns at t=26.0 -> still 6.0 s elapsed.
    assert math.isclose(tracker.update(26.0, face_detected=True), 6.0)
    assert tracker.tracking_active

    # 2.5 seconds of active tracking later -> 8.5 s elapsed.
    assert math.isclose(tracker.update(28.5, face_detected=True), 8.5)


def test_does_not_count_time_before_first_face_detection() -> None:
    tracker = BlinkStateTracker()

    assert tracker.update(0.0, face_detected=False) == 0.0
    assert tracker.update(12.0, face_detected=False) == 0.0
    assert tracker.update(12.5, face_detected=True) == 0.0
    assert math.isclose(tracker.update(14.0, face_detected=True), 1.5)


def test_reset_clears_all_session_state() -> None:
    tracker = BlinkStateTracker()
    tracker.update(0.0, face_detected=True)
    tracker.update(2.0, face_detected=True, blink_event=BlinkEvent(2.0, 0.12, 0.13))
    tracker.update(5.0, face_detected=True)

    tracker.reset()
    assert tracker.total_blinks == 0
    assert tracker.last_blink_timestamp is None
    assert tracker.elapsed_without_blink_s == 0.0
    assert not tracker.tracking_active
