# -*- mode: python ; coding: utf-8 -*-
"""PyInstaller spec for Luma standalone Windows desktop application (--onedir, --windowed)."""

from pathlib import Path

from PyInstaller.utils.hooks import collect_all

PROJECT_ROOT = Path(SPECPATH).resolve().parent

mp_datas, mp_binaries, mp_hiddenimports = collect_all("mediapipe")

datas = [
    (str(PROJECT_ROOT / "models" / "face_landmarker.task"), "models"),
    (str(PROJECT_ROOT / "config" / "default_config.json"), "config"),
    *mp_datas,
]

binaries = [*mp_binaries]

hiddenimports = [
    "PySide6.QtNetwork",
    *mp_hiddenimports,
]

a = Analysis(
    [str(PROJECT_ROOT / "packaging" / "entrypoint.py")],
    pathex=[str(PROJECT_ROOT)],
    binaries=binaries,
    datas=datas,
    hiddenimports=hiddenimports,
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=["pytest"],
    noarchive=False,
    optimize=0,
)

pyz = PYZ(a.pure)

exe = EXE(
    pyz,
    a.scripts,
    [],
    exclude_binaries=True,
    name="Luma",
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=False,
    console=False,
    disable_windowed_traceback=False,
    argv_emulation=False,
    target_arch=None,
    codesign_identity=None,
    entitlements_file=None,
    icon=str(PROJECT_ROOT / "packaging" / "luma.ico"),
)

coll = COLLECT(
    exe,
    a.binaries,
    a.datas,
    strip=False,
    upx=False,
    upx_exclude=[],
    name="Luma",
)
