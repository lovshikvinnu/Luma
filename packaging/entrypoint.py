"""PyInstaller entry point wrapper for Luma."""

from __future__ import annotations

from luma.main import main

if __name__ == "__main__":
    raise SystemExit(main())
