"""Tests for AppData config/log paths, migration, and frozen bundle path resolution."""

from __future__ import annotations

import json
import sys
from pathlib import Path

from luma import paths
from luma.config import (
    FaceDetectionConfig,
    load_or_initialize_user_config,
)


def test_user_data_paths_use_localappdata(monkeypatch, tmp_path: Path) -> None:
    monkeypatch.setenv("LOCALAPPDATA", str(tmp_path))
    assert paths.user_data_dir() == tmp_path / "Luma"
    assert paths.user_config_path() == tmp_path / "Luma" / "config.json"
    assert paths.user_log_path() == tmp_path / "Luma" / "logs" / "luma.log"


def test_load_or_initialize_migrates_seed_without_writing_to_seed(
    monkeypatch, tmp_path: Path
) -> None:
    monkeypatch.setenv("LOCALAPPDATA", str(tmp_path / "appdata"))

    seed_dir = tmp_path / "readonly_bundle"
    seed_dir.mkdir()
    seed_cfg = seed_dir / "default_config.json"
    seed_cfg.write_text(
        json.dumps(
            {
                "reminder": {"threshold_seconds": 25.0, "cooldown_seconds": 40.0},
                "preferences": {"screen_break_reminder_enabled": False},
            }
        ),
        encoding="utf-8",
    )
    seed_mtime = seed_cfg.stat().st_mtime_ns

    target_cfg = tmp_path / "appdata" / "Luma" / "config.json"
    cfg, resolved_path = load_or_initialize_user_config(
        target_path=target_cfg, seed_path=seed_cfg
    )

    assert resolved_path == target_cfg
    assert target_cfg.is_file()
    assert cfg.reminder.threshold_seconds == 25.0
    assert cfg.reminder.cooldown_seconds == 40.0
    assert cfg.preferences.screen_break_reminder_enabled is False
    # Seed file in read-only/bundle location was never modified
    assert seed_cfg.stat().st_mtime_ns == seed_mtime

    # Subsequent launches load directly from writable AppData config (ignoring seed changes)
    target_cfg.write_text(
        json.dumps({"reminder": {"threshold_seconds": 45.0, "cooldown_seconds": 60.0}}),
        encoding="utf-8",
    )
    cfg2, _ = load_or_initialize_user_config(target_path=target_cfg, seed_path=seed_cfg)
    assert cfg2.reminder.threshold_seconds == 45.0
    assert cfg2.reminder.cooldown_seconds == 60.0


def test_resolve_model_path_when_frozen(monkeypatch, tmp_path: Path) -> None:
    bundle_dir = tmp_path / "bundle_meipass"
    (bundle_dir / "models").mkdir(parents=True)
    bundled_model = bundle_dir / "models" / "face_landmarker.task"
    bundled_model.write_bytes(b"fake-task")

    monkeypatch.setenv("LOCALAPPDATA", str(tmp_path / "appdata"))
    monkeypatch.setattr(sys, "frozen", True, raising=False)
    monkeypatch.setattr(sys, "_MEIPASS", str(bundle_dir), raising=False)

    assert paths.is_frozen() is True
    assert paths.resource_root() == bundle_dir

    fd = FaceDetectionConfig()
    assert fd.resolve_model_path() == bundled_model
