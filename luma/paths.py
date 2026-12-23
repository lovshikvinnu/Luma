"""Runtime path resolution for development and PyInstaller packaged builds."""

from __future__ import annotations

import os
import sys
from pathlib import Path

APP_FOLDER_NAME = "Luma"


def is_frozen() -> bool:
    """Return True when running inside a PyInstaller packaged executable."""
    return bool(getattr(sys, "frozen", False) and hasattr(sys, "_MEIPASS"))


def resource_root() -> Path:
    """Return the read-only root containing bundled assets (models, default config)."""
    if is_frozen():
        return Path(sys._MEIPASS)  # type: ignore[attr-defined]
    return Path(__file__).resolve().parent.parent


def user_data_dir() -> Path:
    """Return the writable per-user Luma data directory under %LOCALAPPDATA%\\Luma."""
    local_app_data = os.environ.get("LOCALAPPDATA")
    if local_app_data:
        return Path(local_app_data) / APP_FOLDER_NAME
    if sys.platform.startswith("win"):
        return Path.home() / "AppData" / "Local" / APP_FOLDER_NAME
    return Path.home() / ".local" / "share" / APP_FOLDER_NAME


def user_config_path() -> Path:
    """Return the writable per-user JSON config path."""
    return user_data_dir() / "config.json"


def user_log_path() -> Path:
    """Return the writable per-user rotating log file path."""
    return user_data_dir() / "logs" / "luma.log"


def bundled_default_config_path() -> Path:
    """Return the bundled read-only default configuration template path."""
    return resource_root() / "config" / "default_config.json"
