"""Webcam capture abstraction built on OpenCV."""

from __future__ import annotations

import logging
import sys
from typing import Any

import cv2
import numpy as np

from luma.config import CameraConfig

logger = logging.getLogger(__name__)


class CameraError(RuntimeError):
    """Raised when the webcam cannot be opened or configured."""


class CameraCapture:
    """Manages the lifecycle of a single local webcam device."""

    def __init__(self, config: CameraConfig | None = None) -> None:
        self._config = config or CameraConfig()
        self._capture: cv2.VideoCapture | None = None

    @property
    def is_open(self) -> bool:
        """Return True if the underlying capture device is open."""
        return self._capture is not None and bool(self._capture.isOpened())

    def _candidate_backends(self) -> list[int]:
        backend = self._config.backend
        if backend == "dshow":
            return [cv2.CAP_DSHOW]
        if backend == "msmf":
            return [cv2.CAP_MSMF]
        if backend == "default":
            return [cv2.CAP_ANY]
        # Auto mode: prefer DirectShow on Windows for faster open and reliable
        # release, falling back to OpenCV's default backend if needed.
        if sys.platform.startswith("win"):
            return [cv2.CAP_DSHOW, cv2.CAP_ANY]
        return [cv2.CAP_ANY]

    def open(self) -> None:
        """Open and configure the webcam device.

        Raises:
            CameraError: If no backend can open the configured camera index.
        """
        if self.is_open:
            return

        last_error: str | None = None
        for api_preference in self._candidate_backends():
            capture: cv2.VideoCapture | None = None
            try:
                capture = cv2.VideoCapture(self._config.device_index, api_preference)
                if not capture.isOpened():
                    last_error = (
                        f"Camera index {self._config.device_index} could not be opened "
                        f"(backend={api_preference})."
                    )
                    capture.release()
                    continue

                capture.set(cv2.CAP_PROP_BUFFERSIZE, 1.0)
                capture.set(cv2.CAP_PROP_FRAME_WIDTH, float(self._config.width))
                capture.set(cv2.CAP_PROP_FRAME_HEIGHT, float(self._config.height))
                capture.set(cv2.CAP_PROP_FPS, float(self._config.fps))

                self._capture = capture
                logger.info(
                    "Opened camera %d (backend=%d, target=%dx%d@%dfps)",
                    self._config.device_index,
                    api_preference,
                    self._config.width,
                    self._config.height,
                    self._config.fps,
                )
                return
            except Exception as exc:  # pragma: no cover - hardware/driver specific
                last_error = str(exc)
                if capture is not None:
                    capture.release()

        raise CameraError(last_error or f"Unable to open camera {self._config.device_index}.")

    def read(self) -> np.ndarray[Any, np.dtype[np.uint8]] | None:
        """Read a single BGR frame (mirrored horizontally if configured).

        Returns None when a frame cannot be read cleanly.
        """
        if not self.is_open or self._capture is None:
            return None

        ok, frame = self._capture.read()
        if not ok or frame is None or frame.size == 0:
            return None

        if self._config.mirror:
            frame = cv2.flip(frame, 1)
        return frame

    def release(self) -> None:
        """Release the webcam device safely and idempotently."""
        if self._capture is not None:
            try:
                self._capture.release()
                logger.info("Released camera %d", self._config.device_index)
            finally:
                self._capture = None

    def __enter__(self) -> "CameraCapture":
        self.open()
        return self

    def __exit__(self, exc_type: object, exc_val: object, exc_tb: object) -> None:
        self.release()
