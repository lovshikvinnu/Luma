"""QThread monitoring worker coordinating camera, landmarks, blink logic, and reminders."""

from __future__ import annotations

import logging
import threading
import time
from typing import Any

import cv2
import numpy as np
from PySide6.QtCore import QThread, Signal
from PySide6.QtGui import QImage

from luma.config import AppConfig, ReminderConfig
from luma.core.blink_detector import BlinkDetector
from luma.core.blink_state import BlinkStateTracker
from luma.core.ear import calculate_eye_ears
from luma.core.reminder import ReminderEngine
from luma.models import (
    CameraStatus,
    EyeLandmarks,
    MonitoringSnapshot,
    MonitoringStatus,
)
from luma.vision.camera import CameraCapture, CameraError
from luma.vision.face_landmarker import FaceLandmarkerAdapter, FaceLandmarkerError

logger = logging.getLogger(__name__)

_MAX_CONSECUTIVE_READ_FAILURES = 30
_READ_RETRY_SLEEP_S = 0.02
_EYE_OVERLAY_COLOR_BGR = (94, 197, 34)  # Soft emerald green
_UI_EMIT_MIN_INTERVAL_S = 0.033  # ~30 Hz max UI snapshot emission


def _draw_eye_landmarks(
    frame: np.ndarray[Any, np.dtype[np.uint8]],
    landmarks: EyeLandmarks,
) -> None:
    """Draw subtle 2D landmark dots over both eyes on the preview frame."""
    for x, y in landmarks.all_points:
        cv2.circle(frame, (int(round(x)), int(round(y))), 2, _EYE_OVERLAY_COLOR_BGR, -1, cv2.LINE_AA)


def _bgr_to_qimage(frame: np.ndarray[Any, np.dtype[np.uint8]]) -> QImage:
    """Convert a BGR OpenCV frame to a detached RGB QImage for safe cross-thread delivery."""
    rgb = np.ascontiguousarray(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))
    height, width, channels = rgb.shape
    bytes_per_line = channels * width
    return QImage(rgb.data, width, height, bytes_per_line, QImage.Format.Format_RGB888).copy()


class MonitoringWorker(QThread):
    """Runs webcam capture, MediaPipe landmarking, blink detection, and reminders off the UI thread."""

    frame_ready = Signal(QImage)
    snapshot_ready = Signal(object)  # MonitoringSnapshot
    blink_detected = Signal(object)  # BlinkEvent

    def __init__(self, config: AppConfig, parent: Any = None) -> None:
        super().__init__(parent)
        self._config = config
        self._stop_event = threading.Event()
        self._preview_enabled = threading.Event()
        self._preview_enabled.set()
        self._reminder_lock = threading.Lock()
        self._camera = CameraCapture(config.camera)
        self._landmarker = FaceLandmarkerAdapter(config.face_detection)
        self._detector = BlinkDetector(config.blink_detection)
        self._state = BlinkStateTracker()
        self._reminder = ReminderEngine(config.reminder)

    def set_preview_enabled(self, enabled: bool) -> None:
        """Enable or pause QImage preview emission without interrupting monitoring."""
        if enabled:
            self._preview_enabled.set()
        else:
            self._preview_enabled.clear()

    def update_reminder_config(self, config: ReminderConfig) -> None:
        """Apply updated reminder threshold/cooldown while monitoring is running."""
        with self._reminder_lock:
            self._reminder.update_config(config)

    def request_stop(self) -> None:
        """Signal the worker loop to stop cleanly and release resources."""
        self._stop_event.set()

    def _emit_snapshot(
        self,
        *,
        monitoring_status: MonitoringStatus,
        camera_status: CameraStatus,
        face_detected: bool,
        current_ear: float | None,
        left_ear: float | None,
        right_ear: float | None,
        status_message: str,
        reminder_event: Any = None,
        blink_event: Any = None,
    ) -> None:
        snapshot = MonitoringSnapshot(
            monitoring_status=monitoring_status,
            camera_status=camera_status,
            face_detected=face_detected,
            total_blinks=self._state.total_blinks,
            time_since_last_blink_s=self._state.elapsed_without_blink_s,
            timer_paused=not face_detected,
            current_ear=current_ear,
            left_ear=left_ear,
            right_ear=right_ear,
            status_message=status_message,
            last_blink_timestamp=self._state.last_blink_timestamp,
            reminder_event=reminder_event,
            blink_event=blink_event,
        )
        self.snapshot_ready.emit(snapshot)

    def run(self) -> None:
        """Main worker thread entry point."""
        self._stop_event.clear()
        self._detector.reset()
        self._state.reset()
        self._reminder.reset()

        self._emit_snapshot(
            monitoring_status=MonitoringStatus.STARTING,
            camera_status=CameraStatus.CONNECTING,
            face_detected=False,
            current_ear=None,
            left_ear=None,
            right_ear=None,
            status_message="Opening camera and loading Face Landmarker...",
        )

        try:
            self._landmarker.open()
            self._camera.open()
        except FaceLandmarkerError as exc:
            logger.error("Face landmarker startup error: %s", exc)
            self._emit_snapshot(
                monitoring_status=MonitoringStatus.ERROR,
                camera_status=CameraStatus.DISCONNECTED,
                face_detected=False,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message=str(exc),
            )
            self._cleanup()
            return
        except CameraError as exc:
            logger.error("Camera startup error: %s", exc)
            self._emit_snapshot(
                monitoring_status=MonitoringStatus.ERROR,
                camera_status=CameraStatus.UNAVAILABLE,
                face_detected=False,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message=str(exc),
            )
            self._cleanup()
            return
        except Exception as exc:
            logger.exception("Unexpected error during monitoring startup")
            self._emit_snapshot(
                monitoring_status=MonitoringStatus.ERROR,
                camera_status=CameraStatus.ERROR,
                face_detected=False,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message=f"Unexpected startup error: {exc}",
            )
            self._cleanup()
            return

        consecutive_failures = 0
        last_emit_ts = 0.0

        try:
            while not self._stop_event.is_set():
                frame = self._camera.read()
                now = time.monotonic()

                if frame is None:
                    consecutive_failures += 1
                    self._detector.reset()
                    self._state.update(now, face_detected=False)
                    if consecutive_failures >= _MAX_CONSECUTIVE_READ_FAILURES:
                        logger.error("Webcam stopped providing frames; stopping worker.")
                        self._emit_snapshot(
                            monitoring_status=MonitoringStatus.ERROR,
                            camera_status=CameraStatus.UNAVAILABLE,
                            face_detected=False,
                            current_ear=None,
                            left_ear=None,
                            right_ear=None,
                            status_message="Camera stopped sending frames. Please check your webcam.",
                        )
                        break
                    self._stop_event.wait(_READ_RETRY_SLEEP_S)
                    continue

                consecutive_failures = 0

                try:
                    eye_landmarks = self._landmarker.detect_eyes(frame, now)
                except Exception:
                    logger.exception("Face landmark detection failed on frame")
                    eye_landmarks = None

                left_ear: float | None = None
                right_ear: float | None = None
                avg_ear: float | None = None
                face_detected = eye_landmarks is not None
                blink_event = None

                if eye_landmarks is not None:
                    try:
                        left_ear, right_ear, avg_ear = calculate_eye_ears(eye_landmarks)
                    except ValueError:
                        logger.debug("Skipping frame with degenerate eye geometry")
                        face_detected = False

                if face_detected and avg_ear is not None:
                    blink_event = self._detector.update(avg_ear, now)
                    if blink_event is not None:
                        self.blink_detected.emit(blink_event)
                    elapsed_s = self._state.update(now, face_detected=True, blink_event=blink_event)
                    with self._reminder_lock:
                        reminder_event = self._reminder.evaluate(
                            now, face_detected=True, elapsed_without_blink_s=elapsed_s
                        )
                    if (
                        self._preview_enabled.is_set()
                        and self._config.ui.draw_eye_landmarks
                        and eye_landmarks is not None
                    ):
                        _draw_eye_landmarks(frame, eye_landmarks)
                    mon_status = MonitoringStatus.MONITORING
                    status_msg = "Monitoring active — tracking both eyes locally."
                else:
                    self._detector.reset()
                    self._state.update(now, face_detected=False)
                    reminder_event = None
                    mon_status = MonitoringStatus.FACE_NOT_DETECTED
                    status_msg = "No face detected — timer paused."

                should_emit = (
                    reminder_event is not None
                    or blink_event is not None
                    or (now - last_emit_ts) >= _UI_EMIT_MIN_INTERVAL_S
                )
                if should_emit:
                    last_emit_ts = now
                    if self._preview_enabled.is_set():
                        self.frame_ready.emit(_bgr_to_qimage(frame))
                    self._emit_snapshot(
                        monitoring_status=mon_status,
                        camera_status=CameraStatus.ACTIVE,
                        face_detected=face_detected,
                        current_ear=avg_ear,
                        left_ear=left_ear,
                        right_ear=right_ear,
                        status_message=status_msg,
                        reminder_event=reminder_event,
                        blink_event=blink_event,
                    )
        finally:
            self._cleanup()

        if self._stop_event.is_set():
            self._emit_snapshot(
                monitoring_status=MonitoringStatus.IDLE,
                camera_status=CameraStatus.DISCONNECTED,
                face_detected=False,
                current_ear=None,
                left_ear=None,
                right_ear=None,
                status_message="Monitoring stopped. Camera released.",
            )

    def _cleanup(self) -> None:
        """Guarantee camera and MediaPipe resources are released."""
        self._camera.release()
        self._landmarker.close()
