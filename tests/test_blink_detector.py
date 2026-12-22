"""Unit tests for temporal EAR blink detection."""

from __future__ import annotations

import math

from luma.config import BlinkDetectionConfig
from luma.core.blink_detector import BlinkDetector
from luma.models import BlinkEvent, EyeState


def _feed_sequence(
    detector: BlinkDetector,
    sequence: list[tuple[float, float | None]],
) -> list[BlinkEvent]:
    events: list[BlinkEvent] = []
    for timestamp, ear in sequence:
        event = detector.update(ear, timestamp)
        if event is not None:
            events.append(event)
    return events


def test_detects_single_valid_blink() -> None:
    cfg = BlinkDetectionConfig(
        ear_threshold=0.21,
        ear_hysteresis=0.02,
        min_blink_duration_s=0.05,
        max_blink_duration_s=0.50,
        min_consecutive_closed_frames=2,
    )
    detector = BlinkDetector(cfg)

    sequence = [
        (0.00, 0.30),  # open baseline
        (0.04, 0.29),
        (0.08, 0.16),  # close starts
        (0.12, 0.12),  # closed frame 2
        (0.16, 0.15),  # closed frame 3
        (0.20, 0.28),  # reopens -> duration 0.12 s
        (0.24, 0.30),
    ]
    events = _feed_sequence(detector, sequence)

    assert len(events) == 1
    assert math.isclose(events[0].duration_s, 0.12, rel_tol=1e-6)
    assert math.isclose(events[0].min_ear, 0.12, rel_tol=1e-6)
    assert detector.state is EyeState.OPEN


def test_detects_multiple_blinks_in_sequence() -> None:
    detector = BlinkDetector(BlinkDetectionConfig(min_consecutive_closed_frames=2))

    # ~30 FPS synthetic EAR stream with two valid blinks.
    seq = [
        (0.00, 0.30),
        (0.03, 0.30),
        # Blink 1 (duration 0.12 s)
        (0.06, 0.15),
        (0.10, 0.11),
        (0.14, 0.14),
        (0.18, 0.29),
        # Open interval
        (0.50, 0.31),
        (0.80, 0.30),
        # Blink 2 (duration 0.10 s)
        (0.84, 0.18),
        (0.88, 0.13),
        (0.94, 0.28),
    ]
    events = _feed_sequence(detector, seq)
    assert len(events) == 2


def test_rejects_single_frame_noise_glitch() -> None:
    detector = BlinkDetector(
        BlinkDetectionConfig(
            ear_threshold=0.21,
            min_blink_duration_s=0.05,
            max_blink_duration_s=0.50,
            min_consecutive_closed_frames=2,
        )
    )

    seq = [
        (0.00, 0.30),
        (0.06, 0.12),  # only 1 closed frame (even though duration=0.06s)
        (0.12, 0.29),
    ]
    assert _feed_sequence(detector, seq) == []


def test_rejects_blink_shorter_than_min_duration() -> None:
    detector = BlinkDetector(
        BlinkDetectionConfig(
            ear_threshold=0.21,
            min_blink_duration_s=0.08,
            max_blink_duration_s=0.50,
            min_consecutive_closed_frames=2,
        )
    )

    seq = [
        (0.00, 0.30),
        (0.01, 0.15),
        (0.03, 0.14),
        (0.05, 0.30),  # duration 0.04 s < 0.08 s
    ]
    assert _feed_sequence(detector, seq) == []


def test_rejects_prolonged_closure_above_max_duration() -> None:
    detector = BlinkDetector(
        BlinkDetectionConfig(
            ear_threshold=0.21,
            min_blink_duration_s=0.05,
            max_blink_duration_s=0.45,
            min_consecutive_closed_frames=2,
        )
    )

    seq = [
        (0.00, 0.30),
        (0.10, 0.14),
        (0.30, 0.12),
        (0.50, 0.13),
        (0.70, 0.30),  # duration 0.60 s > 0.45 s
    ]
    assert _feed_sequence(detector, seq) == []


def test_hysteresis_prevents_boundary_chatter_false_blinks() -> None:
    detector = BlinkDetector(
        BlinkDetectionConfig(
            ear_threshold=0.21,
            ear_hysteresis=0.03,  # open >= 0.24
            min_blink_duration_s=0.05,
            max_blink_duration_s=0.50,
            min_consecutive_closed_frames=2,
        )
    )

    seq = [
        (0.00, 0.30),
        (0.04, 0.20),  # drops below close threshold (0.21)
        (0.08, 0.22),  # hovers between 0.21 and 0.24 -> still CLOSED
        (0.12, 0.20),
        (0.16, 0.22),
        (0.20, 0.28),  # finally opens above 0.24 -> ONE blink, not two
    ]
    events = _feed_sequence(detector, seq)
    assert len(events) == 1
    assert math.isclose(events[0].duration_s, 0.16, rel_tol=1e-6)


def test_face_loss_during_closure_does_not_create_false_blink() -> None:
    detector = BlinkDetector(BlinkDetectionConfig(min_consecutive_closed_frames=2))

    seq: list[tuple[float, float | None]] = [
        (0.00, 0.30),  # open
        (0.04, 0.12),  # closed
        (0.08, 0.11),  # closed
        (0.12, None),  # face lost!
        (0.50, 0.30),  # face returns open -> must NOT emit blink
    ]
    assert _feed_sequence(detector, seq) == []


def test_starting_with_closed_eyes_does_not_emit_false_blink() -> None:
    detector = BlinkDetector(BlinkDetectionConfig(min_consecutive_closed_frames=2))

    seq = [
        (0.00, 0.12),  # unknown -> still closed
        (0.04, 0.11),
        (0.08, 0.12),
        (0.12, 0.30),  # first open observation -> establishes baseline, no blink
    ]
    assert _feed_sequence(detector, seq) == []
    assert detector.state is EyeState.OPEN


def test_non_finite_ear_resets_safely() -> None:
    detector = BlinkDetector(BlinkDetectionConfig(min_consecutive_closed_frames=2))
    detector.update(0.30, 0.0)
    detector.update(0.12, 0.04)
    detector.update(0.12, 0.08)
    assert detector.update(float("nan"), 0.12) is None
    assert detector.state is EyeState.UNKNOWN
    assert detector.update(0.30, 0.16) is None
    assert detector.state is EyeState.OPEN
