# Grago-NG

**A root-powered Linux environment manager for Android.**

Grago-NG is a standalone Android project inspired by the workflow of Stryker OSS. It is not a copy of Stryker OSS.

## Environment setup

Grago-NG offers two setup routes:

### 1. Guided Kali Linux setup (default)

When root access is detected and usable, Kali Linux is the default guided installation choice.

- Ask the user to choose **Full**, **Minimal**, or **Nano** Kali rootfs.
- Ask for or confirm an installation destination before downloading.
- Check free storage, network availability, archive integrity, and destination permissions.
- Download and extract only after the user confirms.
- Never silently overwrite an existing rootfs.
- If root is unavailable, explain what is missing and keep setup unavailable rather than pretending installation succeeded.

The app downloads the selected official Kali NetHunter archive in a foreground service, verifies the published SHA-256, checks download and extraction space, extracts as root into a marked staging directory, validates the rootfs, and refuses to overwrite an existing destination. The service uses a bounded partial wake lock while installing.

### 2. Use an existing Linux rootfs

Users can supply an absolute path to an existing Linux root filesystem. Grago-NG must not assume a hard-coded install directory.

- Accept a path supplied by the user, from any accessible storage location.
- Validate existence, root access, rootfs structure, permissions, and execution capability before mounting.
- Support different Linux distributions where their rootfs layout and Android kernel capabilities permit it.
- Remember the selected path only with the user's consent.
- Never move, erase, or modify the selected rootfs during discovery.

Example paths:
- `/data/local/stryker/release`
- `/sdcard/Linux/rootfs`
- `/mnt/media_rw/<volume-id>/rootfs`

**Android limitation:** shared or removable storage can be mounted with restrictions such as `noexec`, and Android scoped-storage rules may limit access. A path being visible does not guarantee that chroot can execute from it. The privileged validation layer must report the actual reason when a location is unusable.

## Optional storage mounts

Provide a user-controlled **Mount all accessible storage** option.

- Off by default; the user explicitly enables it.
- Bind the host `/sdcard` to the rootfs `/sdcard`, and bind the complete host `/storage` tree to the rootfs `/storage`, matching the tested Stryker mount layout.
- External volume names are inherited dynamically from Android `/storage`; no UUID or volume label is hardcoded.
- Use root-only bind mounts and a per-rootfs tracking file under `/data/local/tmp/`.
- Offer explicit mount and unmount actions; mounting is never triggered merely by enabling the preference.
- Unmount only targets recorded as created by Grago-NG.
- Do not imply that Android private app data or every removable volume is accessible.
- Report inaccessible locations and individual mount failures without claiming all storage was mounted.

## UML and Grago-NG architecture definitions

Use standard UML notation and diagram types, alongside the project-specific domain definitions below. Keep diagrams synchronized with the implementation as it evolves.

### Use-case diagram (PlantUML)

```plantuml
@startuml
left to right direction
actor User
actor Android as OS
actor Root as "Root/SU"

rectangle "Grago-NG" {
  usecase "Check root access" as UC1
  usecase "Install Kali rootfs" as UC2
  usecase "Choose Full, Minimal, or Nano" as UC3
  usecase "Select existing rootfs path" as UC4
  usecase "Validate rootfs" as UC5
  usecase "Optionally mount storage" as UC6
  usecase "Start / stop Linux session" as UC7
  usecase "Inspect logs and diagnostics" as UC8
}
User --> UC1
User --> UC2
User --> UC3
User --> UC4
User --> UC6
User --> UC7
User --> UC8
UC2 .> UC1 : <<include>>
UC2 .> UC3 : <<include>>
UC4 .> UC5 : <<include>>
UC6 --> OS
UC5 --> Root
UC7 --> Root
@enduml
```

### Class diagram (PlantUML)

```plantuml
@startuml
class SetupCoordinator {
  +checkRoot()
  +chooseKaliVariant(variant)
  +installKali(destination)
  +selectExistingRootfs(path)
}
class RootAccessManager {
  +isRootAvailable()
  +runPrivileged(command)
}
class RootfsManager {
  +validate(path)
  +detectDistribution(path)
  +start(path)
  +stop()
}
class StorageMountManager {
  +previewMounts()
  +mountAccessibleStorage()
  +unmountSessionMounts()
}
class LinuxSession {
  +state
  +rootfsPath
}
SetupCoordinator --> RootAccessManager
SetupCoordinator --> RootfsManager
RootfsManager --> LinuxSession
RootfsManager --> StorageMountManager
@enduml
```

### Activity diagram (PlantUML)

```plantuml
@startuml
start
:Check root access;
if (Root available?) then (yes)
  :Offer Kali as default setup;
  if (Install Kali?) then (yes)
    :Ask Full or Minimal;
    :Ask destination and check free space;
    :Download and verify rootfs;
    :Extract after confirmation;
  else (use existing)
    :Ask user for rootfs path;
  endif
else (no)
  :Explain root is unavailable;
  :Allow information / retry;
  stop
endif
:Validate rootfs and execution permissions;
if (Mount all accessible storage enabled?) then (yes)
  :Preview permitted host paths;
  :Bind permitted storage paths;
endif
:Start Linux session;
stop
@enduml
```

### Sequence diagram (PlantUML)

```plantuml
@startuml
actor User
participant "Grago-NG UI" as UI
participant "Root Access Manager" as Root
participant "Rootfs Manager" as FS
participant "Storage Mount Manager" as Mount
User -> UI: Open environment setup
UI -> Root: Check root availability
Root --> UI: Root status
alt Root available and Kali selected
  UI -> User: Ask Full or Minimal
  User -> UI: Choose variant and destination
  UI -> FS: Download / verify / extract request
else Existing rootfs
  UI -> User: Ask for absolute path
  User -> UI: Supply path
  UI -> FS: Validate path
end
FS --> UI: Validation result
opt User enables all accessible storage
  UI -> Mount: Preview and mount permitted paths
  Mount --> UI: Mount report
end
UI -> User: Show readiness and start control
@enduml
```

### Project-specific domain definitions

These names are Grago-NG concepts layered on standard UML; they do not replace UML notation.

- **Environment Profile:** the user's selected Linux environment, rootfs source, variant, and preferences.
- **Rootfs Source:** either a downloaded Kali image (Full or Minimal) or a user-supplied existing rootfs path.
- **Root Access State:** Unknown, Available, or Unavailable; determined by an actual privileged check, never assumed.
- **Rootfs Validation State:** NotChecked, Valid, or Invalid, with diagnostic reasons.
- **Storage Mount Policy:** Disabled by default, or explicitly enabled for all accessible and permitted storage locations.
- **Mount Session:** the tracked set of mounts created by one Grago-NG run, so cleanup is limited to resources owned by that session.
- **Linux Session State:** Stopped, Preparing, Running, Stopping, or Error.

## Architecture principles

1. Never assume a fixed rootfs location.
2. Ask the user before downloading, extracting, mounting, or exposing storage.
3. Keep privileged operations in a small, auditable command layer.
4. Validate paths and mount capabilities before starting.
5. Quote and validate user-provided paths; never concatenate untrusted input into shell commands.
6. Track mount ownership and make start/stop reversible.
7. Fail safely and provide actionable diagnostics.
8. Grago-NG remains independent; Stryker OSS is a workflow reference only.

## Build

Open in Android Studio with Android SDK 35 installed. Kotlin and Jetpack Compose are used.

## Roadmap

- [x] Native Android app shell and dashboard.
- [x] User-entered absolute rootfs path field.
- [x] Kali Full / Minimal / Nano setup choice UI.
- [x] Optional all-accessible-storage mount toggle UI.
- [x] UML use-case, class, activity, and sequence diagrams plus Grago-NG domain definitions.
- [x] Live root availability check through `su -c id -u`.
- [x] Kali download source, integrity verification, extraction, and installation flow (rooted-device validation pending).
- [ ] Installation destination field and free-space checks.
- [x] Initial rootfs directory, traversal, and Linux marker validation.
- [ ] Full rootfs compatibility, architecture, mount-option, and execution validation.
- [x] Optional storage-mount preference toggle in the UI.
- [x] Stryker-compatible root-only storage bind mounts for `/sdcard` and `/storage`, preserving device-specific external-volume names.
- [x] Explicit storage mount and cleanup controls; cleanup is limited to Grago-NG-recorded mount targets.
- [ ] Mount preview UI, per-volume selection, and broader device-specific storage discovery.
- [x] Root mount/unmount lifecycle for `/dev`, `/dev/pts`, `/dev/shm`, `/proc`, and `/sys` around a chroot session.
- [x] Start/stop Linux session and basic command console; PTY behavior depends on Android `script` availability.
- [ ] Import supplied skull artwork as launcher icon.

## Status

Early development. The app now performs a live root availability check and an initial privileged rootfs directory/marker check. Kali rootfs download/verification/extraction, storage bind mounts, and a chroot session controller are now present in source. The app now includes an initial root-only storage bind-mount controller based on the Stryker OSS reference, with explicit mount/unmount controls and dynamic removable-volume discovery. The Android debug APK has passed the GitHub Actions build. Rooted-device behavior has not yet been tested on physical hardware. PTY behavior varies by Android build; when `script` is unavailable, the console falls back to pipe-based shell input. Physical-device testing, launcher artwork import, and crash-recovery verification remain pending.


## Kali rootfs catalog

The guided installer uses the official Kali NetHunter `current/rootfs` archive directory. It offers Full, Minimal, and Nano variants and selects ARM64 or ARMHF based on Android's supported ABI list. Published SHA-256 values are included for both supported architectures.

- Official archive directory: https://kali.download/nethunter-images/current/rootfs/
- Official checksum manifest: https://kali.download/nethunter-images/current/rootfs/SHA256SUMS
- The UI displays the selected archive's approximate download size and asks for an explicit destination.
- Download, checksum verification, free-space checks, root extraction, staging validation, and existing-destination protection are implemented in the current source. The foreground service keeps the download active while the app is backgrounded; Android can still stop services under extreme system pressure.
