"""Unit tests for Eye Aspect Ratio (EAR) calculation."""

from __future__ import annotations

import math

import pytest

from luma.core.ear import calculate_ear, calculate_eye_ears
from luma.models import EyeLandmarks


def _make_eye(horizontal_width: float = 10.0, vertical_opening: float = 3.0) -> tuple:
    """Build symmetric 6-point eye landmarks centered at the origin."""
    hw = horizontal_width / 2.0
    vo = vertical_opening / 2.0
    return (
        (-hw, 0.0),      # p1: outer corner
        (-hw / 2, -vo),  # p2: upper outer
        (hw / 2, -vo),   # p3: upper inner
        (hw, 0.0),       # p4: inner corner
        (hw / 2, vo),    # p5: lower inner
        (-hw / 2, vo),   # p6: lower outer
    )


def test_open_eye_ear_matches_formula() -> None:
    eye = _make_eye(horizontal_width=10.0, vertical_opening=3.0)
    # (3.0 + 3.0) / (2 * 10.0) = 0.30
    assert math.isclose(calculate_ear(eye), 0.30, rel_tol=1e-9)


def test_closed_eye_ear_is_low() -> None:
    eye = _make_eye(horizontal_width=10.0, vertical_opening=0.8)
    assert math.isclose(calculate_ear(eye), 0.08, rel_tol=1e-9)


def test_fully_closed_eye_ear_is_zero() -> None:
    eye = _make_eye(horizontal_width=10.0, vertical_opening=0.0)
    assert calculate_ear(eye) == 0.0


def test_ear_is_scale_invariant() -> None:
    small = _make_eye(horizontal_width=10.0, vertical_opening=2.8)
    large = _make_eye(horizontal_width=100.0, vertical_opening=28.0)
    assert math.isclose(calculate_ear(small), calculate_ear(large), rel_tol=1e-9)


def test_calculate_eye_ears_returns_left_right_and_average() -> None:
    left = _make_eye(horizontal_width=10.0, vertical_opening=3.2)   # 0.32
    right = _make_eye(horizontal_width=10.0, vertical_opening=2.4)  # 0.24
    landmarks = EyeLandmarks(left=left, right=right)

    left_ear, right_ear, avg_ear = calculate_eye_ears(landmarks)
    assert math.isclose(left_ear, 0.32, rel_tol=1e-9)
    assert math.isclose(right_ear, 0.24, rel_tol=1e-9)
    assert math.isclose(avg_ear, 0.28, rel_tol=1e-9)


def test_calculate_ear_rejects_wrong_landmark_count() -> None:
    with pytest.raises(ValueError, match="exactly 6"):
        calculate_ear([(0.0, 0.0)] * 5)


def test_calculate_ear_rejects_zero_horizontal_distance() -> None:
    degenerate = ((5.0, 0.0), (5.0, -1.0), (5.0, -1.0), (5.0, 0.0), (5.0, 1.0), (5.0, 1.0))
    with pytest.raises(ValueError, match="degenerate"):
        calculate_ear(degenerate)


def test_calculate_ear_rejects_non_finite_coordinates() -> None:
    bad = list(_make_eye())
    bad[2] = (float("nan"), 0.0)
    with pytest.raises(ValueError, match="non-finite"):
        calculate_ear(bad)
