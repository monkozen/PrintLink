<div align="center">
  <img src="assets/printlink-playstore.png" alt="PrintLink icon" width="72" />
  <h1>PrintLink</h1>
  <p>Zero-internet local Wi-Fi and hotspot document transfer from Android to Windows without USB drives, email attachments, or cloud logins.</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 8.0+" height="20" />
    <img src="https://img.shields.io/badge/Kotlin-Android-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin" height="20" />
    <img src="https://img.shields.io/badge/Windows-x64-0078D4?style=flat" alt="Windows x64" height="20" />
    <img src="https://img.shields.io/badge/.NET-10-512BD4?style=flat&logo=dotnet&logoColor=white" alt=".NET 10" height="20" />
    <img src="https://img.shields.io/badge/TCP%20%2B%20SHA--256-0078D4?style=flat" alt="TCP + SHA-256" height="20" />
  </p>
  <p>
    <a href="https://github.com/monkozen/PrintLink/releases">Downloads</a> ·
    <a href="#setup--running-locally">Setup &amp; Running</a> ·
    <a href="#system-architecture--repository-structure">Architecture</a> ·
    <a href="#wire-protocol--discovery-specification">Protocol</a>
  </p>
</div>

PrintLink is a general-purpose offline document intake system built for print shops, classrooms, offices, and shared workstations. An Android sender discovers or connects directly to a Windows desktop receiver over a local IPv4 network and streams verified PDF or DOCX files straight to disk.

---

## Core Capabilities

- **Zero-Internet Local Transfer:** Runs entirely over standard Wi-Fi routers, LANs, or Windows-hosted mobile hotspots with mobile data disabled and no external servers.
- **Automatic Receiver Discovery + Manual Fallback:**
  - On Android, `ReceiverDiscoveryClient` locates the active non-VPN Wi-Fi IPv4 interface, computes the subnet broadcast address, and sends UDP discovery probes (`PLK_DISCOVER_V1`) on port `5051` (up to 2 attempts, 3000 ms listen window per attempt).
  - On Windows, `DiscoveryService` (in `DiscoveryServices.cs`) listens on `0.0.0.0:5051` whenever `ReceiverService` is active and replies with `PLK_RECEIVER_V1`, the machine hostname (or `PrintLink Receiver` fallback), and transfer port `5050`.
  - If a single receiver responds, `MainActivity` selects it automatically and runs a TCP connection check; if multiple respond, the user chooses by hostname and IPv4 endpoint. When UDP broadcast is blocked or unavailable, **Advanced Connection Settings** provides manual IPv4 entry and a **Test Connection** check.
- **Integrity & Concurrency Safeguards:**
  - **Binary `PLK1` framing** over TCP port `5050` with per-read (`45,000 ms`) and reply (`15,000 ms`) timeouts.
  - **Type & size validation:** Accepts `.pdf` and `.docx` files up to `10 MB` (`10,000,000` bytes). `PrintLinkTransferClient` counts actual stream bytes before opening the socket rather than trusting content-provider metadata alone.
  - **Atomic `.part` staging & SHA-256 verification:** `ReceiverService` streams incoming bytes into a temporary `.upload-<guid>.part` file while computing an incremental SHA-256 digest, compares it in constant time (`CryptographicOperations.FixedTimeEquals`) against the sender's 32-byte trailing digest, and only renames to the final file on match. Any mismatch or disconnect deletes the `.part` file.
  - **Filename sanitization & deduplication:** `PrintLinkProtocol.SafeFileName` rejects path separators, invalid filename characters, trailing dots/spaces, and unsupported extensions; `UniqueName` appends ` (1)`, ` (2)`, etc. to prevent overwriting existing files.
  - **Single-transfer busy lock:** `ReceiverService` guards active transfers with `Interlocked.CompareExchange`. Concurrent uploads are drained without resetting the client socket and answered with status `0` (`"Receiver busy. Please try again later."`).

---

## System Architecture & Repository Structure

### Architecture

```text
+-----------------------------------+          Local Wi-Fi / Hotspot          +-----------------------------------+
|         Android Sender            |                                         |       Windows WPF Receiver        |
|  (MainActivity / TransferViewModel|                                         |  (ReceiverService / MainWindow)   |
+-----------------------------------+                                         +-----------------------------------+
                 |                                                                              |
                 |  1. UDP Broadcast: PLK_DISCOVER_V1|<uuid-nonce>  (Port 5051)                 |
                 |----------------------------------------------------------------------------->|
                 |                                                                              |
                 |  2. UDP Unicast:   PLK_RECEIVER_V1|<nonce>|<hostname>|5050                   |
                 |<-----------------------------------------------------------------------------|
                 |                                                                              |
                 |  3. TCP Ping:      "PLK1" + op=1                 (Port 5050)                 |
                 |----------------------------------------------------------------------------->|
                 |  4. TCP Status:    status=1 + "Connected to PrintLink"                       |
                 |<-----------------------------------------------------------------------------|
                 |                                                                              |
                 |  5. TCP Transfer:  "PLK1" + op=3 + name + size + bytes + SHA-256             |
                 |----------------------------------------------------------------------------->|
                 |                                                                [Stage .part + Verify SHA-256]
                 |  6. TCP Status:    status=1 + "Verified and saved: <name>"                   |
                 |<-----------------------------------------------------------------------------|
```

### Repository Structure

```text
PrintLink/
├── android-app/                                        # Native Android Sender (Kotlin / Jetpack Compose)
│   ├── app/
│   │   ├── build.gradle.kts                            # compileSdk/targetSdk 37, minSdk 26
│   │   └── src/
│   │       ├── main/java/com/example/printlink/
│   │       │   ├── MainActivity.kt                     # Compose UI, connection/selection cards, ping
│   │       │   ├── PrintLinkTransferClient.kt          # Synchronous PLK1 TCP transfer & SHA-256 sender
│   │       │   ├── TransferViewModel.kt                # ViewModel & TransferUiState across rotation
│   │       │   ├── discovery/
│   │       │   │   ├── DiscoveryProtocol.kt            # UDP V1 packet builder/parser & constants
│   │       │   │   ├── DiscoveryReceiver.kt            # DiscoveredReceiver data model
│   │       │   │   └── ReceiverDiscoveryClient.kt      # Subnet broadcast discovery over Wi-Fi Network
│   │       │   └── ui/theme/                           # Material 3 color, typography, and theme
│   │       ├── test/java/com/example/printlink/
│   │       │   └── discovery/DiscoveryProtocolTest.kt  # Unit tests for discovery protocol parsing
│   │       └── androidTest/java/com/example/printlink/
│   │           └── discovery/ReceiverDiscoveryInstrumentedTest.kt
│   └── gradlew / gradlew.bat
├── windows-receiver-wpf/                               # Primary Windows Desktop Receiver (.NET 10 WPF)
│   ├── PrintLink.Receiver.slnx
│   └── PrintLink.Receiver/
│       ├── PrintLink.Receiver.csproj                   # net10.0-windows WPF project
│       ├── MainWindow.xaml / MainWindow.xaml.cs        # Desktop dashboard & listener controls
│       ├── Models/ReceivedFile.cs                      # Received document metadata model
│       ├── Services/
│       │   ├── PrintLinkProtocol.cs                    # PLK1 constants, status writer, filename helpers
│       │   ├── ReceiverService.cs                      # TCP 5050 listener, .part staging, SHA-256 check
│       │   ├── DiscoveryProtocol.cs                    # UDP 5051 request parser & response builder
│       │   └── DiscoveryServices.cs                    # DiscoveryService UDP responder loop
│       ├── Themes/Theme.xaml
│       └── Assets/PrintLink.ico
├── windows-receiver/                                   # Legacy CLI receiver (superseded by windows-receiver-wpf)
│   ├── PrintLink.Receiver.csproj
│   └── Program.cs
├── assets/
│   ├── printlink-android-icon.png
│   └── printlink-playstore.png
└── README.md
```

---

## Wire Protocol & Discovery Specification

### UDP Discovery Protocol (`DiscoveryProtocol`)

| Parameter | Value | Notes |
| --- | --- | --- |
| Port | `5051` (UDP) | `DiscoveryProtocol.DiscoveryPort` / `DISCOVERY_PORT` |
| Max Packet Size | `1024` bytes | Larger packets are ignored on both sides |
| Client Retry / Window | `2` attempts, `3000 ms` each | `250 ms` socket receive timeout per poll |
| Request Frame | `PLK_DISCOVER_V1\|<nonce>` | UTF-8; `<nonce>` is a UUID (`"D"` format on Windows) |
| Response Frame | `PLK_RECEIVER_V1\|<nonce>\|<name>\|5050` | UTF-8; `<name>` is machine hostname (`<= 100` chars, fallback `PrintLink Receiver`) |

### TCP Transfer Protocol (`PLK1` on Port `5050`)

#### Request Frames (Android → Windows)

| Field | Size | Type / Value | Notes |
| --- | --- | --- | --- |
| Magic | `4` bytes | `"PLK1"` (US-ASCII) | Rejects any other header as `"Unsupported protocol"` |
| Operation | `1` byte | `1` (`Ping`) or `3` (`SendDocument`) | Op `2` returns `"Old transfer protocol. Update the Android application."` |
| *Op `3` only:* Filename Length | `4` bytes | Big-endian `int32` | Must be `1..200` bytes (`MaxFileNameLength`) |
| *Op `3` only:* Filename | `N` bytes | UTF-8 string | Sanitized by `SafeFileName`; `.pdf` or `.docx` only |
| *Op `3` only:* File Size | `8` bytes | Big-endian `int64` | Must be `1..10,000,000` bytes (`MaxFileSize`) |
| *Op `3` only:* File Payload | `File Size` bytes | Raw binary stream | Streamed in `65,536`-byte chunks |
| *Op `3` only:* Checksum | `32` bytes | Raw SHA-256 digest | Verified against received bytes before saving |

#### Response Frame (Windows → Android)

| Field | Size | Type / Value | Notes |
| --- | --- | --- | --- |
| Status Code | `1` byte | `1` (success) or `0` (failure) | Checked after both `Ping` and `SendDocument` |
| Message Length | `2` bytes | Big-endian `uint16` | Range `1..512` (`MaxStatusMessageLength`) |
| Status Message | `M` bytes | UTF-8 string | e.g. `"Connected to PrintLink"`, `"Verified and saved: <name>"`, or `"Receiver busy. Please try again later."` |

---

## Setup & Running Locally

For prebuilt binaries (`PrintLink-Sender-v1.0.0.apk` and `PrintLink-Receiver-v1.0.0.exe`), visit the [GitHub Releases page](https://github.com/monkozen/PrintLink/releases). To build from source, clone the repository:

```powershell
git clone https://github.com/monkozen/PrintLink.git
cd PrintLink
```

### Prerequisites

- **Windows Receiver:** Windows (64-bit) with [.NET 10 SDK](https://dotnet.microsoft.com/download) (`net10.0-windows`).
- **Android Sender:** Android Studio (or Gradle CLI) with Android SDK **API 37** (`minSdk = 26`, Android 8.0+), Java 11+ / JetBrains JDK 25 (configured in `android-app/gradle/gradle-daemon-jvm.properties`), and an Android device on the same local Wi-Fi or Windows hotspot.

### 1. Run the Windows WPF Receiver

```powershell
cd windows-receiver-wpf/PrintLink.Receiver
dotnet build -c Debug
dotnet run
```

In the receiver window, choose a destination folder (defaults to `Documents\PrintLinkReceived`) and click **Start Listening**.

> **Windows Defender Firewall Note (Hotspot & LAN Testing):**  
> When Windows prompts for firewall access on first launch—or if you test over a Windows Mobile Hotspot, which Windows often classifies as a **Public** network—ensure `PrintLink.Receiver.exe` is allowed on **both Private and Public** network profiles for **TCP 5050** and **UDP 5051**. Otherwise, discovery probes (`UDP 5051`) or document transfers (`TCP 5050`) will time out.

### 2. Build & Install the Android Sender

Open `android-app/` in Android Studio and run the `app` configuration on your device, or build from the command line:

```bash
cd android-app
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
cd android-app
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

The debug APK is written to `android-app/app/build/outputs/apk/debug/app-debug.apk`.

---

## Testing

The Android project includes local unit tests and device instrumentation tests under `android-app/app/src/`:

- `android-app/app/src/test/java/com/example/printlink/discovery/DiscoveryProtocolTest.kt` — Validates `PLK_DISCOVER_V1` request formatting and `PLK_RECEIVER_V1` response parsing (nonce matching, protocol version, port `5050`, blank/oversized names, and malformed packets).
- `android-app/app/src/androidTest/java/com/example/printlink/discovery/ReceiverDiscoveryInstrumentedTest.kt` — Exercises live UDP discovery over Wi-Fi on a connected Android device and checks endpoint deduplication.

Run the local unit tests from `android-app/`:

```bash
cd android-app
./gradlew test
```

*(On Windows PowerShell, use `.\gradlew.bat test` or `.\gradlew.bat testDebugUnitTest`.)*

To run the instrumented discovery test against a connected device on the same Wi-Fi/hotspot as a running receiver (note that `ReceiverDiscoveryInstrumentedTest.kt` currently asserts a receiver named `ACICSTANCE Corner`):

```powershell
cd android-app
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.printlink.discovery.ReceiverDiscoveryInstrumentedTest"
```

---

## Academic Context

Developed as a three-member final project for **CS 312: Mobile Computing**, Computer Science Department, College of Informatics and Computing Sciences, Batangas State University — The National Engineering University, Alangilan Campus (First Semester, AY 2026–2027).

The project demonstrates practical applications of basic data communication, wireless local area networking, client-server architecture, transport-layer protocols, and file integrity verification.

### Contributors

<table>
  <tr>
    <td align="center" width="33%">
      <a href="https://github.com/monkozen">
        <img src="https://github.com/monkozen.png?size=128" width="64" height="64" alt="Edrian A. Angsioco" /><br />
        <sub><b>Edrian A. Angsioco</b></sub>
      </a>
    </td>
    <td align="center" width="33%">
      <a href="https://github.com/DreiLunar">
        <img src="https://github.com/DreiLunar.png?size=128" width="64" height="64" alt="Von Andrei G. Lunar" /><br />
        <sub><b>Von Andrei G. Lunar</b></sub>
      </a>
    </td>
    <td align="center" width="33%">
      <img src="https://github.com/ghost.png?size=128" width="64" height="64" alt="Sheri Lou S. Hong" /><br />
      <sub><b>Sheri Lou S. Hong</b></sub>
    </td>
  </tr>
</table>

See the [repository contributors](https://github.com/monkozen/PrintLink/graphs/contributors) for contribution history.

---

<div align="center">
  <strong>PrintLink</strong> — Offline Document Transfer<br />
  <sub>Built for practical document sharing on local networks.</sub>
</div>
