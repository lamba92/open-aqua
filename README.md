<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/generated/banner-readme-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="assets/generated/banner-readme-light.svg" />
    <img alt="open-aqua" src="assets/generated/banner-readme-dark.svg" width="600" />
  </picture>
</div>

# OpenAqua

> **An open-source, cross-platform thermal management and telemetry suite for Aquacomputer devices and host cooling hardware, built for Linux and Windows.**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose Multiplatform](https://img.shields.io/badge/Compose-Multiplatform%201.13.0-4285F4.svg?logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/lp/compose-multiplatform/)
[![Platform](https://img.shields.io/badge/Platform-Linux%20(x64%20%7C%20ARM64)%20%7C%20Windows%20(x64)-blue.svg)](https://github.com/lamba92/open-aqua)
[![Microsoft Store](https://img.shields.io/badge/Microsoft%20Store-Available-0078D4.svg?logo=microsoft&logoColor=white)](https://apps.microsoft.com/detail/9mzt3w68t48f)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)

---

## What is OpenAqua?

Aquacomputer hardware (**OCTO**, **QUADRO**, **D5 NEXT**, etc.) represents the gold standard in custom PC liquid cooling and thermal control. However, the official proprietary software (**Aquasuite**) is Windows-only and tied to licensing models. On Linux, users have historically had to rely on Windows virtual machines or incomplete reverse-engineered scripts.

**OpenAqua** provides a modern, transparent, and completely free thermal management solution built as a native **Kotlin/Native + Compose Multiplatform** (`compose-desktop-native` / SDL3) desktop application:
- **Autonomous Hardware Operation**: Custom curves, target temperatures, and fixed fan profiles are flashed directly to the device's onboard EEPROM/firmware. Once flashed, the device executes the curve in hardware—cooling remains active even if the app is closed or the host OS crashes.
- **Host Sensor & Fan Control**: Monitor host CPU, GPU (including NVIDIA via NVML on Linux), motherboard, RAM, and storage sensors, and control motherboard PWM fans with BIOS-restore safety hooks (`sysfs` `hwmon` on Linux, `libhwmon` + PawnIO on Windows).
- **Virtual Temperature Sensor Feeding**: Stream live host temperatures (CPU package, GPU hotspot, etc.) or cross-device readings into Aquacomputer virtual sensor slots to drive hardware curves.
- **Native Zero-JVM Footprint**: Hardware access (`:engine:engine-device`, `:engine:engine-host`) compiles directly alongside the desktop UI into a single standalone native binary for Linux (`x86_64`, `arm64`) and Windows (`x86_64`).

---

## 📸 Interface Overview

### Fans & Custom Curve Studio
Configure autonomous curve-based, target-temperature, copy, or fixed PWM profiles per channel with live RPM feedback and hardware safety limits:
![OpenAqua Fan Curves and Speeds](docs/screenshots/fans_screen.jpg)

### Real-Time Sensors & Temperature Offsets
Monitor all hardware temperature channels and flow sensor rates with custom calibration offsets:
![OpenAqua Sensors and Offsets](docs/screenshots/sensors_screen.jpg)

### Virtual Temperature Sensor Feeding
Feed host metrics (CPU package, GPU hotspot, etc.) directly into the controller's virtual sensor slots to drive custom cooling curves:
![OpenAqua Virtual Sensor Feeding](docs/screenshots/virtual_sensor_feeding.jpg)

### Device Diagnostics & Hardware Info
Inspect USB descriptors, firmware revisions, hardware serial numbers, and channel layouts:
![OpenAqua Device Info](docs/screenshots/device_info_screen.jpg)

---

## ⚠️ Supported Hardware & Testing Status

> [!NOTE]
> All Aquacomputer devices share USB Vendor ID `0x0C70`. OpenAqua interfaces directly with hardware in-process over native OS APIs (Linux `hidraw` / `USBDEVFS` and Windows Win32 HID / `WinUSB`).
>
> - **Physically Verified on Hardware**: Extensively tested on an **Aquacomputer OCTO** under **Linux** and **Windows**.
> - **Driver & Protocol Support**: Descriptors, telemetry parsing, and EEPROM flash protocols are implemented across the Aquacomputer ecosystem based on hardware specifications and reverse engineering. Community feedback and bug reports are warmly welcomed!
> - **In Progress**: Direct RGBpx / ARGB LED pattern editing in the UI (protocol encoding/decoding is already implemented in `:engine:engine-device`).

### 🎮 Fan & Pump Controllers
| Device | USB Product ID | Cooling Channels | Temperature Sensors | Flow Sensor | Virtual Sensors | Status |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **Aquacomputer OCTO** | `0xF011` | 8 PWM Channels | 4 Physical (Calibrated NTC) | 1 Calibrated Port | 16 Channels (51B) | 🟢 **Physically Verified & Tested** |
| **Aquacomputer QUADRO** | `0xF00D` | 4 PWM Channels | 4 Physical (Calibrated NTC) | 1 Calibrated Port | 16 Channels (67B) | 🟢 **Full Protocol & Limits Support** |
| **Aquacomputer Aquaero 5 / 6** | `0xF001` | 4 Channels (PWM / Voltage) | Up to 8 Physical Inputs | 2 Flow Inputs | — | 🟢 **Descriptor & Telemetry Support** |
| **Aquacomputer Poweradjust 3** | `0xF0BD` | 1 High-Power Channel | 1 Physical Input | — | — | 🟢 **Descriptor & Telemetry Support** |

### 💧 Smart Pumps
| Device | USB Product ID | Cooling Channels | Temperature Sensors | Flow Sensor | Virtual Sensors | Status |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **Aquacomputer D5 NEXT** | `0xF00E` | 2 (Pump + Fan Output) | 1 Integrated Coolant Temp | Virtual / Calculated | 8 Channels (51B) | 🟢 **Full Protocol & Telemetry Support** |
| **Aquacomputer Aquastream Ultimate** | `0xF00B` | 2 (Pump + Fan Output) | Internal + External Inputs | Calibrated Port | — | 🟢 **Descriptor & Telemetry Support** |
| **Aquacomputer Aquastream XT** | `0xF0B6` | 2 (Pump + Fan Output) | 1 External Input | — | — | 🟢 **Descriptor & Telemetry Support** |

### 📊 Sensors & System Protection
| Device | USB Product ID | Primary Functions | Temperature Sensors | Display / Indicators | Status |
| :--- | :---: | :--- | :---: | :---: | :--- |
| **Aquacomputer HIGH FLOW NEXT** | `0xF012` | High-precision Flow Rate, Coolant Quality & Electrical Conductivity | Integrated Coolant Temp | OLED + RGBpx | 🟢 **Telemetry & Sensor Parsing** |
| **Aquacomputer High Flow USB** | `0xF003` | Dedicated Flow Rate & Telemetry | 1 Physical Input | — | 🟢 **Telemetry & Sensor Parsing** |
| **Aquacomputer LEAKSHIELD** | `0xF014` | Vacuum-based Leak Prevention, Pressure Sensing & Deaeration | Pressure / Vacuum Sensor | OLED + RGBpx | 🟢 **Telemetry & Status Monitoring** |

### 🌈 Lighting & RGBpx Controllers
| Device | USB Product ID | Lighting Outputs | Temperature Sensors | Virtual Sensors | Status |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Aquacomputer FARBWERK 360** | `0xF010` | 4 Addressable RGBpx Ports (up to 360 ARGB LEDs) | 4 Physical Inputs | 16 Channels (51B) | 🟢 **Descriptor & Sensor Support** |
| **Aquacomputer FARBWERK (Classic)** | `0xF00A` | 4 Analog 12V RGB Channels | 4 Physical Inputs | — | 🟢 **Descriptor & Sensor Support** |

---

## 📥 Downloads & Distribution

Pre-built CalVer release packages (with `.sha256` checksums) are published to [**GitHub Releases**](https://github.com/lamba92/open-aqua/releases/latest):

### Linux (`x86_64` & `ARM64`)
- **AppImage (`x86_64`)**: `open-aqua-<version>-linux-x64.AppImage`
- **Tarballs (`x86_64` / `ARM64`)**: `open-aqua-<version>-linux-x64.tar.gz`, `open-aqua-<version>-linux-arm64.tar.gz`

### Windows (`x86_64`)
- **Microsoft Store**: [**Get it from Microsoft Store**](https://apps.microsoft.com/detail/9mzt3w68t48f) (`9MZT3W68T48F`)
- **MSI Installer**: `open-aqua-<version>-windows-x64.msi`
- **Portable ZIP**: `open-aqua-<version>-windows-x64.zip`
- **Standalone MSIX**: `open-aqua-<version>-windows-x64.msix`

### App Stores & Package Repositories
| Channel / Store | Platform | Installation / Status |
| :--- | :---: | :--- |
| **Microsoft Store** | Windows (`x64`) | 🟢 [**Published on Microsoft Store**](https://apps.microsoft.com/detail/9mzt3w68t48f) (`9MZT3W68T48F`) |
| **Snap Store** | Linux (`x64`) | `sudo snap install open-aqua` |
| **Flathub** | Linux | `io.github.lamba92.openaqua` ([PR #11084](https://github.com/flathub/flathub/pull/11084), synced via release workflow) |
| **Arch Linux (AUR)** | Linux | `open-aqua-bin` |

---

## 🔒 Platform Details & Permissions

### Linux
- **Aquacomputer USB HID & Bulk**:
  - Reads/writes `/dev/hidraw*` via `HIDIOCGFEATURE` and `HIDIOCSFEATURE` ioctls for telemetry (`0x01`), config (`0x03`), and commit (`0x02`).
  - Accesses `/dev/bus/usb/*` via `USBDEVFS` bulk transfers (`Endpoint 0x02`) for virtual sensor feeding (`0x04`).
- **Host Hardware**: Reads/writes `/sys/class/hwmon` (with optional `libnvidia-ml.so` NVML GPU telemetry via `dlopen`), registering signal/`atexit` hooks to restore BIOS fan curves on exit.
- **Rootless USB Access (`udev`)**: OpenAqua detects missing permissions and offers one-click installation via `pkexec` into `/etc/udev/rules.d/60-open-aqua.rules`:
  ```udev
  KERNEL=="hidraw*", ATTRS{idVendor}=="0c70", MODE="0666", TAG+="uaccess"
  SUBSYSTEM=="usb", ATTRS{idVendor}=="0c70", MODE="0666", TAG+="uaccess"
  ```
  Apply manually if desired:
  ```bash
  sudo udevadm control --reload-rules && sudo udevadm trigger
  ```

### Windows
- **Aquacomputer USB HID & WinUSB**:
  - Uses native Win32 HID APIs (`hid.dll`, `setupapi.dll` via Kotlin/Native cinterop): `HidD_GetFeature` / `HidD_SetFeature` for Report `0x03`, and `HidD_SetOutputReport` (with `WriteFile` fallback) for Commit Report `0x02` matching Windows HID report descriptors.
  - Uses `WinUSB` (`winusb.dll`) on Interface 0 for virtual sensor bulk feeding (`Report 0x04`).
- **Host Hardware**: Uses [`libhwmon`](https://github.com/lamba92/libhwmon) paired with the **PawnIO** kernel driver (installed automatically via `winget install --id namazso.PawnIO` from the in-app permission prompt if missing). The app prompts for UAC elevation at startup for hardware register access.

---

## 🏗️ Building from Source

### Prerequisites
- **JDK 21+** (Temurin / Microsoft OpenJDK / JetBrains Runtime for `:assets`)
- **Linux native build dependencies** (Ubuntu/Debian example from [CI](.github/workflows/check.yml)):
  ```bash
  sudo apt-get install -y libfuse2 file libasound2-dev libfontconfig1-dev libgl-dev libx11-dev zlib1g-dev
  ```
- **Windows**: Standard Kotlin/Native `mingwX64` toolchain (managed by Gradle) + Windows SDK / WiX (downloaded automatically during MSI/MSIX packaging).

### Run Without Physical Hardware (Mock Mode)
```bash
# Linux (x64 / arm64)
./gradlew :app-compose:app-compose-mock:runDebugExecutableLinuxX64

# Windows (x64)
.\gradlew.bat :app-compose:app-compose-mock:runDebugExecutableMingwX64
```

### Build & Package Desktop Releases
```bash
# Build release packages for the current host OS & architecture (into app-compose/build/releases/)
./gradlew :app-compose:release

# Or target explicitly:
./gradlew :app-compose:releaseLinuxX64
./gradlew :app-compose:releaseLinuxArm64
.\gradlew.bat :app-compose:releaseMingwX64 :app-compose:packageReleaseMsixMingwX64

# Install Linux AppImage + desktop menu integration to ~/.local
./gradlew :app-compose:installReleaseAppImage
```

### Tests, Linting & Asset Generators
```bash
# Run unit tests, ktlintCheck (1.8.0), and verifyLocalizationConsistency
./gradlew :buildSrc:ktlintCheck check

# Auto-format Kotlin & Gradle Kotlin DSL files
./gradlew ktlintFormat :buildSrc:ktlintFormat

# Regenerate 4K screenshots in docs/screenshots/ (Linux x64, uses xvfb-run if available)
./gradlew :app-compose:app-compose-screenshots:generateScreenshots

# Regenerate SVG/PNG/ICO/ICNS brand assets from :assets
./gradlew :assets:generateBrandAssets
```

---

## 📚 Further Documentation

- **[HOST_FAN_CONTROL.md](HOST_FAN_CONTROL.md)**: Architecture of in-process host sensor monitoring and software PWM fan control.
- **[docs/devices/README.md](docs/devices/README.md)** & **[docs/devices/SPECIFICATIONS.md](docs/devices/SPECIFICATIONS.md)**: Low-level Aquacomputer USB HID & WinUSB protocol specifications.
- **[assets/BRAND_GUIDELINES.md](assets/BRAND_GUIDELINES.md)**: Brand color palette, typography, and deterministic icon asset generation.
- **[docker/windows-test/README.md](docker/windows-test/README.md)**: Docker + KVM/QEMU Windows USB passthrough testing environment.
- **[AGENTS.md](AGENTS.md)**: Repository module map, coding conventions, and AI skills.

---

## License

OpenAqua is licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for details.
