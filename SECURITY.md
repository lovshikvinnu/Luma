# Security Policy

## Scope

Luma is a local-only Windows desktop application with no network listeners, cloud backends, user authentication, or telemetry. Local IPC uses a per-session Qt `QLocalServer` pipe solely to prevent duplicate instances from opening the same webcam.

## Reporting a Vulnerability

If you discover a security or privacy issue in Luma:

1. **Do not** open a public GitHub issue with exploit details or sensitive logs.
2. Report it privately through [GitHub Security Advisories](https://github.com/lovshikvinnu/Luma/security/advisories/new) on this repository (or contact the maintainer directly via GitHub).
3. Include steps to reproduce, affected version, and any relevant configuration details.

We will acknowledge reports and work on a fix promptly.
