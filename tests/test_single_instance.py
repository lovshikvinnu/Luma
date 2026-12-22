"""Tests for lightweight local single-instance protection."""

from __future__ import annotations

import os
import uuid

import pytest
from PySide6.QtWidgets import QApplication

from luma.platform.single_instance import SingleInstanceGuard

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")


@pytest.fixture(scope="module")
def qapp() -> QApplication:
    app = QApplication.instance()
    if app is None:
        app = QApplication([])
    return app  # type: ignore[return-value]


def test_single_instance_blocks_second_launch_and_activates_primary(
    qapp: QApplication,
) -> None:
    server_name = f"Luma_Test_Lock_{uuid.uuid4().hex}"
    primary = SingleInstanceGuard(server_name=server_name)
    secondary = SingleInstanceGuard(server_name=server_name)

    activated: list[bool] = []
    primary.activate_requested.connect(lambda: activated.append(True))

    try:
        assert primary.acquire_or_notify() is True
        assert primary.is_primary is True

        # Second launch detects primary, notifies it, and does not acquire lock
        assert secondary.acquire_or_notify() is False
        assert secondary.is_primary is False

        qapp.processEvents()
        assert activated == [True]
    finally:
        secondary.release()
        primary.release()

    # After primary releases cleanly, a fresh launch can acquire again
    restarted = SingleInstanceGuard(server_name=server_name)
    try:
        assert restarted.acquire_or_notify() is True
    finally:
        restarted.release()
