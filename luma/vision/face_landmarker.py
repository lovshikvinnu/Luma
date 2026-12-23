"""MediaPipe Face Landmarker wrapper for extracting eye landmarks."""

from __future__ import annotations

import logging
from pathlib import Path
from typing import Any

import cv2
import numpy as np

from luma.config import FaceDetectionConfig
from luma.paths import resource_root
from luma.core.ear import LEFT_EYE_INDICES, RIGHT_EYE_INDICES
from luma.models import EyeLandmarks, Point2D

logger = logging.getLogger(__name__)

_REQUIRED_MAX_INDEX = max(*LEFT_EYE_INDICES, *RIGHT_EYE_INDICES)


class FaceLandmarkerError(RuntimeError):
    """Raised when the MediaPipe Face Landmarker cannot be initialized."""


def extract_eye_landmarks(
    normalized_landmarks: Any,
    frame_width: int,
    frame_height: int,
) -> EyeLandmarks | None:
    """Convert MediaPipe normalized face landmarks into pixel-space EyeLandmarks.

    Scaling to pixel coordinates preserves aspect ratio on non-square frames
    (e.g. 1280x720) so EAR calculations remain geometrically accurate.
    """
    if len(normalized_landmarks) <= _REQUIRED_MAX_INDEX:
        return None

    def _to_points(indices: tuple[int, int, int, int, int, int]) -> tuple[
        Point2D, Point2D, Point2D, Point2D, Point2D, Point2D
    ]:
        pts = tuple(
            (
                float(normalized_landmarks[idx].x) * frame_width,
                float(normalized_landmarks[idx].y) * frame_height,
            )
            for idx in indices
        )
        return pts  # type: ignore[return-value]

    return EyeLandmarks(
        left=_to_points(LEFT_EYE_INDICES),
        right=_to_points(RIGHT_EYE_INDICES),
    )


class FaceLandmarkerAdapter:
    """Thin adapter around ``mediapipe.tasks.python.vision.FaceLandmarker``."""

    def __init__(
        self,
        config: FaceDetectionConfig | None = None,
        base_dir: Path | None = None,
    ) -> None:
        self._config = config or FaceDetectionConfig()
        self._base_dir = base_dir if base_dir is not None else resource_root()
        self._landmarker: Any = None
        self._mp: Any = None
        self._last_timestamp_ms: int = -1
        self._rgb_buffer: np.ndarray[Any, np.dtype[np.uint8]] | None = None

    @property
    def is_initialized(self) -> bool:
        """Return True when the underlying MediaPipe landmarker is open."""
        return self._landmarker is not None

    def model_path(self) -> Path:
        """Return the resolved local path to the Face Landmarker task model."""
        return self._config.resolve_model_path(self._base_dir)

    def open(self) -> None:
        """Initialize the MediaPipe Face Landmarker in VIDEO running mode.

        Raises:
            FaceLandmarkerError: If the model file is missing or initialization fails.
        """
        if self.is_initialized:
            return

        resolved_model = self.model_path()
        if not resolved_model.is_file():
            raise FaceLandmarkerError(
                f"Face Landmarker model not found at '{resolved_model}'. "
                "See README.md for instructions to download face_landmarker.task."
            )

        try:
            import mediapipe as mp
            from mediapipe.tasks import python as mp_python
            from mediapipe.tasks.python import vision as mp_vision
        except ImportError as exc:
            raise FaceLandmarkerError(f"MediaPipe is not installed: {exc}") from exc

        try:
            options = mp_vision.FaceLandmarkerOptions(
                base_options=mp_python.BaseOptions(model_asset_path=str(resolved_model)),
                running_mode=mp_vision.RunningMode.VIDEO,
                num_faces=1,
                min_face_detection_confidence=self._config.min_face_detection_confidence,
                min_face_presence_confidence=self._config.min_face_presence_confidence,
                min_tracking_confidence=self._config.min_tracking_confidence,
            )
            self._landmarker = mp_vision.FaceLandmarker.create_from_options(options)
            self._mp = mp
            self._last_timestamp_ms = -1
            logger.info("Initialized MediaPipe Face Landmarker from %s", resolved_model)
        except Exception as exc:
            raise FaceLandmarkerError(f"Failed to initialize Face Landmarker: {exc}") from exc

    def detect_eyes(
        self,
        bgr_frame: np.ndarray[Any, np.dtype[np.uint8]],
        timestamp_s: float,
    ) -> EyeLandmarks | None:
        """Detect a single face and return pixel-space eye landmarks, or None."""
        if not self.is_initialized:
            raise FaceLandmarkerError("FaceLandmarkerAdapter must be opened before detection.")

        frame_height, frame_width = bgr_frame.shape[:2]
        if (
            self._rgb_buffer is None
            or self._rgb_buffer.shape[0] != frame_height
            or self._rgb_buffer.shape[1] != frame_width
        ):
            self._rgb_buffer = np.empty((frame_height, frame_width, 3), dtype=np.uint8)
        cv2.cvtColor(bgr_frame, cv2.COLOR_BGR2RGB, dst=self._rgb_buffer)

        timestamp_ms = int(timestamp_s * 1000.0)
        if timestamp_ms <= self._last_timestamp_ms:
            timestamp_ms = self._last_timestamp_ms + 1
        self._last_timestamp_ms = timestamp_ms

        mp_image = self._mp.Image(image_format=self._mp.ImageFormat.SRGB, data=self._rgb_buffer)
        result = self._landmarker.detect_for_video(mp_image, timestamp_ms)

        if not result.face_landmarks:
            return None

        return extract_eye_landmarks(result.face_landmarks[0], frame_width, frame_height)

    def close(self) -> None:
        """Release MediaPipe resources safely and idempotently."""
        if self._landmarker is not None:
            try:
                self._landmarker.close()
                logger.info("Closed MediaPipe Face Landmarker")
            finally:
                self._landmarker = None
                self._mp = None
                self._last_timestamp_ms = -1
                self._rgb_buffer = None

    def __enter__(self) -> "FaceLandmarkerAdapter":
        self.open()
        return self

    def __exit__(self, exc_type: object, exc_val: object, exc_tb: object) -> None:
        self.close()
