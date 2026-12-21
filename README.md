# Grago-NG

**A root-powered Linux environment manager for Android.**

Grago-NG is a standalone Android project inspired by the workflow of Stryker OSS.

## Root filesystem location

Users must provide the location of their Linux root filesystem. Grago-NG must not assume a hard-coded install directory.

- Accept an absolute path supplied by the user.
- Support rootfs directories located in different storage locations, subject to Android/root permissions and filesystem mount capabilities.
- Validate that the path exists and looks like a usable Linux rootfs before mounting.
- Show clear errors for inaccessible paths, missing directories, unsupported filesystems, and insufficient permissions.
- Remember the selected path only with the user's consent.
- Never move, erase, or modify the selected rootfs during discovery.

Example paths:
- `/data/local/stryker/release`
- `/sdcard/Linux/rootfs`
- `/mnt/media_rw/<volume-id>/rootfs`

**Important Android limitation:** paths on shared storage may be restricted or mounted with options that prevent execution or chroot use. A path being selectable does not guarantee it can be used as a rootfs. The privileged validation layer must test access and report the actual reason for failure.

## Direction

- Native Android application (Kotlin + Jetpack Compose).
- Root-aware environment checks and explicit permission handling.
- Rootfs lifecycle: inspect, start, stop, and repair.
- Controlled mount management for `/dev`, `/proc`, `/sys`, and `/dev/pts`.
- Terminal launch integration.
- Clear logs, diagnostics, and safe cleanup.

## Principles

1. Never assume a fixed rootfs location.
2. Ask the user for the rootfs path before setup.
3. Never mount or modify system paths without checking state and permissions.
4. Keep privileged operations in a small, auditable command layer.
5. Make start/stop reversible and clean up mounts on failure.
6. Grago-NG is independent; Stryker OSS is a reference, not copied source.

## Build

Open in Android Studio with Android SDK 35 installed. Kotlin and Jetpack Compose are used.

## Roadmap

- [x] Native Android app shell and dashboard.
- [x] User-entered absolute rootfs path field.
- [ ] Persist selected path with user consent.
- [ ] Root availability detection.
- [ ] Rootfs existence, structure, and permission validation.
- [ ] Safe mount/unmount controller.
- [ ] Start/stop workflow and terminal handoff.
- [ ] Import supplied skull artwork as launcher icon.

## Status

Early development. The current path field is UI only; it does not yet save, inspect, or mount a rootfs.
