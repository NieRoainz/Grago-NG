# Grago-NG

**A root-powered Linux environment manager for Android.**

Grago-NG is a clean, standalone project inspired by the practical workflow of Stryker OSS. It is designed to manage a Linux root filesystem on Android, with a native Android interface and a terminal-first experience.

> Early development. Root/chroot operations are not implemented yet.

## Direction

- Native Android application (Kotlin + Jetpack Compose).
- Root-aware environment checks and explicit permission handling.
- Linux rootfs lifecycle: inspect, start, stop, and repair.
- Controlled mount management for `/dev`, `/proc`, `/sys`, and `/dev/pts`.
- Terminal launch integration (initially external-terminal friendly).
- Clear logs, diagnostics, and failure messages.

## Project principles

1. Never mount or modify system paths without checking state and permissions.
2. Keep privileged operations in a small, auditable command layer.
3. Make start/stop operations reversible and clean up mounts on failure.
4. Do not bundle a Linux distribution or download root filesystems without the user's choice.
5. Keep Grago-NG independent; Stryker OSS is a reference, not copied source.

## Build

Open this project in Android Studio with Android SDK 35 installed. The app module uses Kotlin and Jetpack Compose.

## Roadmap

- [x] Empty repository initialized with project direction.
- [x] Native Android app shell and dashboard.
- [ ] Root availability detection.
- [ ] Rootfs path selection and validation.
- [ ] Safe mount/unmount controller.
- [ ] Start/stop workflow and terminal handoff.
- [ ] Import the supplied skull artwork as the launcher icon.

## License

License to be selected before public distribution.
