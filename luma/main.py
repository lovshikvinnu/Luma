"""Application entry point for Luma."""

from __future__ import annotations

import argparse
import logging
import sys
from pathlib import Path

from PySide6.QtWidgets import QApplication

from luma.app_controller import LumaController
from luma.config import AppConfig, DEFAULT_CONFIG_PATH, load_config


def configure_logging(level: str = "INFO") -> None:
    """Configure structured console logging for Luma."""
    numeric_level = getattr(logging, level.upper(), logging.INFO)
    logging.basicConfig(
        level=numeric_level,
        format="%(asctime)s | %(levelname)-7s | %(name)s | %(message)s",
        datefmt="%H:%M:%S",
    )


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
    config_path = args.config if args.config is not None else DEFAULT_CONFIG_PATH
    try:
        config: AppConfig = load_config(args.config)
    except Exception as exc:
        logger.error("Failed to load configuration: %s", exc)
        return 1

    app = QApplication(sys.argv if argv is None else [sys.argv[0], *argv])
    app.setApplicationName("Luma")
    app.setOrganizationName("Luma")

    controller = LumaController(config, config_path=config_path)
    controller.start()
    logger.info("Luma launched.")
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
