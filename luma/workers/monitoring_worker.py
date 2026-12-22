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
_PREVIEW_EMIT_INTERVAL_S = 1.0 / 15.0  # ~15 Hz preview when dashboard is visible
_BACKGROUND_SNAPSHOT_INTERVAL_S = 0.5  # 2 Hz routine snapshot rate when preview is hidden
_BLOCKING_READ_THRESHOLD_S = 0.005
_HARDWARE_JITTER_FACTOR = 0.90


def _draw_eye_landmarks(
    frame: np.ndarray[Any, np.dtype[np.uint8]],
    landmarks: EyeLandmarks,
) -> None:
    """Draw subtle 2D landmark dots over both eyes on the preview frame."""
    for x, y in landmarks.all_points:
        cv2.circle(
            frame,
            (int(round(x)), int(round(y))),
            2,
            _EYE_OVERLAY_COLOR_BGR,
            -1,
            cv2.LINE_AA,
        )


def _bgr_to_qimage(frame: np.ndarray[Any, np.dtype[np.uint8]]) -> QImage:
    """Convert a BGR OpenCV frame to a detached QImage without an intermediate RGB copy."""
    contiguous = frame if frame.flags["C_CONTIGUOUS"] else np.ascontiguousarray(frame)
    height, width = contiguous.shape[:2]
    bytes_per_line = int(contiguous.strides[0])
    return QImage(
        contiguous.data,
        width,
        height,
        bytes_per_line,
        QImage.Format.Format_BGR888,
    ).copy()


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

        self._active_inference_interval_s = (
            1.0 / config.face_detection.active_inference_fps
        )
        self._no_face_inference_interval_s = (
            1.0 / config.face_detection.no_face_inference_fps
        )

        # Lightweight runtime telemetry for diagnostics and benchmarking
        self.capture_count: int = 0
        self.inference_count: int = 0
        self.dropped_frames_count: int = 0
        self.capture_fps: float = 0.0
        self.inference_fps: float = 0.0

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
        self.capture_count = 0
        self.inference_count = 0
        self.dropped_frames_count = 0
        self.capture_fps = 0.0
        self.inference_fps = 0.0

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
        loop_start_ts = time.monotonic()
        next_inference_ts: float | None = None
        last_preview_ts = 0.0
        last_snapshot_ts = 0.0
        last_emitted_status: MonitoringStatus | None = None
        face_present = True  # Start at normal active rate to find initial face quickly

        try:
            while not self._stop_event.is_set():
                read_started = time.monotonic()
                frame = self._camera.read()
                capture_ts = time.monotonic()
                read_elapsed = capture_ts - read_started

                if frame is None:
                    consecutive_failures += 1
                    self._detector.reset()
                    self._state.update(capture_ts, face_detected=False)
                    face_present = False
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
                self.capture_count += 1
                total_elapsed = capture_ts - loop_start_ts
                if total_elapsed > 0.0:
                    self.capture_fps = self.capture_count / total_elapsed

                # Adaptive deadline-paced inference throttling: drop stale frames rather than queuing
                target_interval = (
                    self._active_inference_interval_s
                    if face_present
                    else self._no_face_inference_interval_s
                )
                jitter_grace = (
                    target_interval * 0.08
                    if read_elapsed >= _BLOCKING_READ_THRESHOLD_S
                    else 0.0
                )

                if next_inference_ts is not None and capture_ts < (next_inference_ts - jitter_grace):
                    self.dropped_frames_count += 1
                    if (
                        self._preview_enabled.is_set()
                        and (capture_ts - last_preview_ts) >= _PREVIEW_EMIT_INTERVAL_S
                    ):
                        last_preview_ts = capture_ts
                        self.frame_ready.emit(_bgr_to_qimage(frame))
                    # Avoid busy-waiting on non-blocking synthetic cameras
                    if read_elapsed < 0.002:
                        remaining = next_inference_ts - capture_ts
                        self._stop_event.wait(min(0.015, max(0.001, remaining)))
                    continue

                if next_inference_ts is None:
                    next_inference_ts = capture_ts + target_interval
                else:
                    # Advance by one interval without burst-catching-up across skipped slots
                    next_inference_ts += target_interval
                    if next_inference_ts <= capture_ts:
                        next_inference_ts = capture_ts + target_interval

                self.inference_count += 1
                if total_elapsed > 0.0:
                    self.inference_fps = self.inference_count / total_elapsed

                try:
                    eye_landmarks = self._landmarker.detect_eyes(frame, capture_ts)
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

                face_present = face_detected

                if face_detected and avg_ear is not None:
                    blink_event = self._detector.update(avg_ear, capture_ts)
                    if blink_event is not None:
                        self.blink_detected.emit(blink_event)
                    elapsed_s = self._state.update(
                        capture_ts, face_detected=True, blink_event=blink_event
                    )
                    with self._reminder_lock:
                        reminder_event = self._reminder.evaluate(
                            capture_ts,
                            face_detected=True,
                            elapsed_without_blink_s=elapsed_s,
                        )
                    mon_status = MonitoringStatus.MONITORING
                    status_msg = "Monitoring active — tracking both eyes locally."
                else:
                    self._detector.reset()
                    self._state.update(capture_ts, face_detected=False)
                    reminder_event = None
                    mon_status = MonitoringStatus.FACE_NOT_DETECTED
                    status_msg = "No face detected — timer paused."

                preview_on = self._preview_enabled.is_set()
                if preview_on and (capture_ts - last_preview_ts) >= _PREVIEW_EMIT_INTERVAL_S:
                    last_preview_ts = capture_ts
                    if self._config.ui.draw_eye_landmarks and eye_landmarks is not None:
                        _draw_eye_landmarks(frame, eye_landmarks)
                    self.frame_ready.emit(_bgr_to_qimage(frame))

                snapshot_interval = (
                    _PREVIEW_EMIT_INTERVAL_S
                    if preview_on
                    else _BACKGROUND_SNAPSHOT_INTERVAL_S
                )
                status_changed = mon_status is not last_emitted_status
                should_emit_snapshot = (
                    status_changed
                    or reminder_event is not None
                    or blink_event is not None
                    or (capture_ts - last_snapshot_ts) >= snapshot_interval
                )
                if should_emit_snapshot:
                    last_snapshot_ts = capture_ts
                    last_emitted_status = mon_status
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
