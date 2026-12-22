# Contributing to Luma

Thank you for your interest in improving Luma!

## Guidelines

- Keep Luma **lightweight, local-only, and privacy-first** (no cloud services, telemetry, analytics, databases, or user accounts).
- Keep UI modules strictly decoupled from OpenCV and MediaPipe.
- Preserve existing blink detection accuracy and power-optimization defaults.
- Avoid adding unnecessary dependencies.
- Add or update automated tests for all behavioral changes.

## Development Workflow

1. Fork the repository and create a feature or fix branch from `main`.
2. Set up a Python 3.12 virtual environment and install `requirements.txt`.
3. Make focused changes following existing type-hint and logging conventions.
4. Run the full test suite before opening a pull request:
   ```powershell
   .venv\Scripts\python.exe -m pytest -v
   ```
5. If modifying packaging or runtime paths, rebuild and verify `dist\Luma\Luma.exe` as well.

## Reporting Bugs & Suggesting Features

Please use the GitHub issue templates for bug reports and feature requests, including Windows version, camera behavior, and relevant excerpts from `%LOCALAPPDATA%\Luma\logs\luma.log` (after checking that nothing private is included).

## Licensing

Luma is source-available under the **PolyForm Noncommercial License 1.0.0** ([`LICENSE`](LICENSE)). Commercial use requires separate permission ([`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md)). By contributing, you agree that your contributions may be distributed under the same license terms.
