"""Lightweight local single-instance guard using Qt local IPC sockets."""

from __future__ import annotations

import logging

from PySide6.QtCore import QObject, Signal
from PySide6.QtNetwork import QLocalServer, QLocalSocket

logger = logging.getLogger(__name__)

_DEFAULT_SERVER_NAME = "Luma_SingleInstance_LocalSocket"
_ACTIVATE_MESSAGE = b"SHOW\n"


class SingleInstanceGuard(QObject):
    """Ensures only one Luma instance runs per user session.

    When a second instance starts, it notifies the running instance to surface
    its dashboard and exits cleanly without opening a duplicate webcam worker.
    """

    activate_requested = Signal()

    def __init__(
        self,
        server_name: str = _DEFAULT_SERVER_NAME,
        parent: QObject | None = None,
    ) -> None:
        super().__init__(parent)
        self._server_name = server_name
        self._server: QLocalServer | None = None

    @property
    def is_primary(self) -> bool:
        """Return True if this instance owns the single-instance lock."""
        return self._server is not None and self._server.isListening()

    def acquire_or_notify(self, connect_timeout_ms: int = 250) -> bool:
        """Acquire primary lock, or signal an already-running instance and return False."""
        probe = QLocalSocket()
        probe.connectToServer(self._server_name)
        if probe.waitForConnected(connect_timeout_ms):
            probe.write(_ACTIVATE_MESSAGE)
            probe.waitForBytesWritten(connect_timeout_ms)
            probe.disconnectFromServer()
            probe.close()
            logger.info("Another Luma instance is already running; forwarded activation request.")
            return False
        probe.close()

        # No live listener; clear any stale socket left by an unclean exit and listen.
        QLocalServer.removeServer(self._server_name)
        server = QLocalServer(self)
        server.newConnection.connect(self._on_new_connection)
        if not server.listen(self._server_name):
            logger.warning(
                "Could not bind single-instance socket %r: %s",
                self._server_name,
                server.errorString(),
            )
            return False

        self._server = server
        logger.debug("Acquired single-instance lock (%s).", self._server_name)
        return True

    def _on_new_connection(self) -> None:
        if self._server is None:
            return
        while self._server.hasPendingConnections():
            socket = self._server.nextPendingConnection()
            if socket is None:
                continue
            socket.waitForReadyRead(100)
            payload = bytes(socket.readAll())
            socket.disconnectFromServer()
            socket.deleteLater()
            if b"SHOW" in payload or payload == b"":
                logger.info("Received activation request from secondary Luma launch.")
                self.activate_requested.emit()

    def release(self) -> None:
        """Close the local IPC server cleanly on exit."""
        if self._server is not None:
            self._server.close()
            self._server = None
            QLocalServer.removeServer(self._server_name)
