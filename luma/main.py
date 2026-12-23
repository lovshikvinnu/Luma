"""Application entry point for Luma."""

from __future__ import annotations

import argparse
import logging
import sys
from logging.handlers import RotatingFileHandler
from pathlib import Path

from PySide6.QtWidgets import QApplication

from luma.app_controller import LumaController
from luma.config import load_or_initialize_user_config
from luma.paths import user_log_path
from luma.platform.single_instance import SingleInstanceGuard


def configure_logging(level: str = "INFO") -> None:
    """Configure file logging under %LOCALAPPDATA%\\Luma and optional console logging."""
    numeric_level = getattr(logging, level.upper(), logging.INFO)
    formatter = logging.Formatter(
        fmt="%(asctime)s | %(levelname)-7s | %(name)s | %(message)s",
        datefmt="%H:%M:%S",
    )
    handlers: list[logging.Handler] = []

    try:
        log_file = user_log_path()
        log_file.parent.mkdir(parents=True, exist_ok=True)
        file_handler = RotatingFileHandler(
            log_file, maxBytes=1_000_000, backupCount=2, encoding="utf-8"
        )
        file_handler.setFormatter(formatter)
        handlers.append(file_handler)
    except OSError:
        pass

    if sys.stderr is not None:
        stream_handler = logging.StreamHandler(sys.stderr)
        stream_handler.setFormatter(formatter)
        handlers.append(stream_handler)

    logging.basicConfig(level=numeric_level, handlers=handlers, force=True)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    """Parse optional CLI arguments."""
    parser = argparse.ArgumentParser(description="Luma — Real-time desktop blink monitor")
    parser.add_argument(
        "--config",
        type=Path,
        default=None,
        help="Path to a custom JSON configuration file.",
    )
    parser.add_argument(
        "--log-level",
        default="INFO",
        choices=["DEBUG", "INFO", "WARNING", "ERROR"],
        help="Logging verbosity level.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    """Launch the Luma desktop application."""
    args = parse_args(argv)
    configure_logging(args.log_level)

    logger = logging.getLogger(__name__)

    app = QApplication(sys.argv if argv is None else [sys.argv[0], *argv])
    app.setApplicationName("Luma")
    app.setOrganizationName("Luma")

    guard = SingleInstanceGuard()
    if not guard.acquire_or_notify():
        logger.info("Existing Luma instance activated; exiting duplicate launch.")
        return 0

    try:
        config, config_path = load_or_initialize_user_config(args.config)
    except Exception as exc:
        guard.release()
        logger.error("Failed to load configuration: %s", exc)
        return 1

    controller = LumaController(config, config_path=config_path, instance_guard=guard)
    guard.activate_requested.connect(controller.show_dashboard)
    app.aboutToQuit.connect(guard.release)
    controller.start()
    logger.info("Luma launched (config=%s).", config_path)
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
