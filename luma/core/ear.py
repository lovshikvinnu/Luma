"""Eye Aspect Ratio (EAR) calculation utilities."""

from __future__ import annotations

import math
from typing import Sequence

from luma.models import EyeLandmarks, Point2D

# Standard 6-point EAR eye landmark indices for MediaPipe Face Landmarker (478 landmarks).
# Ordered as: (corner_a, upper_a, upper_b, corner_b, lower_b, lower_a).
RIGHT_EYE_INDICES: tuple[int, int, int, int, int, int] = (33, 160, 158, 133, 153, 144)
LEFT_EYE_INDICES: tuple[int, int, int, int, int, int] = (362, 385, 387, 263, 373, 380)

_MIN_HORIZONTAL_DISTANCE = 1e-6


def _euclidean_distance(a: Point2D, b: Point2D) -> float:
    return math.hypot(a[0] - b[0], a[1] - b[1])


def calculate_ear(eye_points: Sequence[Point2D]) -> float:
    """Calculate the Eye Aspect Ratio (EAR) from 6 ordered 2D eye landmarks.

    Formula (Soukupová & Čech, 2016):
        EAR = (||p2 - p6|| + ||p3 - p5||) / (2 * ||p1 - p4||)

    Raises:
        ValueError: If fewer/more than 6 points are provided, coordinates are
            non-finite, or the horizontal eye width is degenerate.
    """
    if len(eye_points) != 6:
        raise ValueError(f"Expected exactly 6 eye landmarks, got {len(eye_points)}")

    for idx, (x, y) in enumerate(eye_points):
        if not (math.isfinite(x) and math.isfinite(y)):
            raise ValueError(f"Landmark {idx} has non-finite coordinates: ({x}, {y})")

    p1, p2, p3, p4, p5, p6 = eye_points
    horizontal = _euclidean_distance(p1, p4)
    if horizontal <= _MIN_HORIZONTAL_DISTANCE:
        raise ValueError("Horizontal eye distance is zero or degenerate")

    vertical_a = _euclidean_distance(p2, p6)
    vertical_b = _euclidean_distance(p3, p5)
    return (vertical_a + vertical_b) / (2.0 * horizontal)


def calculate_eye_ears(landmarks: EyeLandmarks) -> tuple[float, float, float]:
    """Compute (left_ear, right_ear, average_ear) for a pair of eye landmarks."""
    left_ear = calculate_ear(landmarks.left)
    right_ear = calculate_ear(landmarks.right)
    avg_ear = (left_ear + right_ear) / 2.0
    return left_ear, right_ear, avg_ear
