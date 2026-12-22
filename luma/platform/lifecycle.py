"""Windows session lock/unlock and sleep/resume event listener for Luma.

Uses PySide6's ``QAbstractNativeEventFilter`` plus standard-library ``ctypes``
when running on Windows. On non-Windows platforms it acts as a safe no-op.
"""

from __future__ import annotations

import ctypes
import logging
import sys
from ctypes import wintypes
from typing import Any

from PySide6.QtCore import QAbstractNativeEventFilter, QCoreApplication, QObject, Signal

logger = logging.getLogger(__name__)

# Win32 message & notification constants
WM_POWERBROADCAST = 0x0218
PBT_APMSUSPEND = 0x0004
PBT_APMRESUMESUSPEND = 0x0007
PBT_APMRESUMEAUTOMATIC = 0x0012

WM_WTSSESSION_CHANGE = 0x02B1
WTS_SESSION_LOCK = 0x0007
WTS_SESSION_UNLOCK = 0x0008
NOTIFY_FOR_THIS_SESSION = 0


class _MSG(ctypes.Structure):
    _fields_ = [
        ("hwnd", wintypes.HWND),
        ("message", wintypes.UINT),
        ("wParam", wintypes.WPARAM),
        ("lParam", wintypes.LPARAM),
        ("time", wintypes.DWORD),
        ("pt", wintypes.POINT),
    ]


class _NativeLifecycleFilter(QAbstractNativeEventFilter):
    """Forwards Win32 power and session messages to WindowsLifecycleMonitor."""

    def __init__(self, monitor: "WindowsLifecycleMonitor") -> None:
        super().__init__()
        self._monitor = monitor

    def nativeEventFilter(self, event_type: Any, message: Any) -> tuple[bool, int]:
        try:
            event_bytes = bytes(event_type)
            if event_bytes not in (b"windows_generic_MSG", b"windows_dispatcher_MSG"):
                return False, 0
            address = int(message)
            msg = ctypes.cast(address, ctypes.POINTER(_MSG)).contents
            self._monitor.handle_win32_message(int(msg.message), int(msg.wParam))
        except Exception:
            logger.debug("Ignoring malformed native event", exc_info=True)
        return False, 0


class WindowsLifecycleMonitor(QObject):
    """Emits Qt signals for system suspend/resume and session lock/unlock events."""

    system_suspending = Signal()
    system_resumed = Signal()
    session_locked = Signal()
    session_unlocked = Signal()

    def __init__(self, parent: QObject | None = None) -> None:
        super().__init__(parent)
        self._filter: _NativeLifecycleFilter | None = None
        self._hwnd: int | None = None
        self._installed = False
        self._wts_registered = False

    def handle_win32_message(self, message: int, wparam: int) -> None:
        """Translate relevant Win32 messages into Qt lifecycle signals.

        Public for deterministic unit testing without live OS power transitions.
        """
        if message == WM_POWERBROADCAST:
            if wparam == PBT_APMSUSPEND:
                logger.info("Windows system suspending.")
                self.system_suspending.emit()
            elif wparam in (PBT_APMRESUMESUSPEND, PBT_APMRESUMEAUTOMATIC):
                logger.info("Windows system resumed.")
                self.system_resumed.emit()
        elif message == WM_WTSSESSION_CHANGE:
            if wparam == WTS_SESSION_LOCK:
                logger.info("Windows session locked.")
                self.session_locked.emit()
            elif wparam == WTS_SESSION_UNLOCK:
                logger.info("Windows session unlocked.")
                self.session_unlocked.emit()

    def install(self, hwnd: int | None = None) -> None:
        """Install the native event filter and register session notifications on Windows."""
        if not sys.platform.startswith("win") or self._installed:
            return

        app = QCoreApplication.instance()
        if app is None:
            return

        self._filter = _NativeLifecycleFilter(self)
        app.installNativeEventFilter(self._filter)
        self._installed = True

        if hwnd is not None:
            self._register_session_notifications(hwnd)

    def _register_session_notifications(self, hwnd: int) -> None:
        try:
            wtsapi32 = ctypes.windll.wtsapi32
            if wtsapi32.WTSRegisterSessionNotification(
                wintypes.HWND(hwnd), wintypes.DWORD(NOTIFY_FOR_THIS_SESSION)
            ):
                self._hwnd = hwnd
                self._wts_registered = True
                logger.info("Registered Windows session lock/unlock notifications.")
            else:
                logger.warning("WTSRegisterSessionNotification returned False.")
        except Exception:
            logger.warning("Could not register Windows session notifications.", exc_info=True)

    def uninstall(self) -> None:
        """Unregister session notifications and remove the native event filter."""
        if self._wts_registered and self._hwnd is not None:
            try:
                ctypes.windll.wtsapi32.WTSUnRegisterSessionNotification(
                    wintypes.HWND(self._hwnd)
                )
            except Exception:
                logger.debug("WTSUnRegisterSessionNotification failed during cleanup.", exc_info=True)
            finally:
                self._wts_registered = False
                self._hwnd = None

        if self._installed and self._filter is not None:
            app = QCoreApplication.instance()
            if app is not None:
                app.removeNativeEventFilter(self._filter)
            self._filter = None
            self._installed = False
