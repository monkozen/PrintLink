<div align="center">
  <img src="assets/printlink-android-icon.png" alt="PrintLink logo" width="120" />
  <h1>PrintLink</h1>
  <p><strong>Offline Document Transfer</strong></p>
  <p>Send documents from Android to Windows over a local network — no internet connection required for the transfer.</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Android-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Windows-x64-0078D4" alt="Windows x64" />
    <img src="https://img.shields.io/badge/.NET-10-512BD4?logo=dotnet&logoColor=white" alt=".NET 10" />
  </p>
  <p><a href="https://github.com/monkozen/PrintLink/releases">Downloads</a> · <a href="#getting-started">Getting Started</a> · <a href="#system-architecture">Architecture</a> · <a href="#building-from-source">Build from Source</a></p>
</div>

---

## Overview

PrintLink is a local-network document transfer system that enables Android users to send PDF and DOCX files directly to a Windows computer using Wi-Fi or a hotspot. It consists of a native Android **Sender** and a Windows desktop **Receiver**.

The project was originally inspired by the ACICSTANCE Corner printing service, where students may experience unreliable campus internet connectivity or poor mobile data signal when submitting documents. PrintLink removes the need to email or upload those files to an online service before they can reach the printing computer.

Although designed around that academic use case, PrintLink is a general-purpose document transfer application suitable for classrooms, offices, printing stations, and other trusted local-network environments.

## Features

| Android Sender | Windows Receiver |
| --- | --- |
| Automatic receiver discovery over UDP | Start and stop listening for documents |
| Receiver hostname and IPv4 identification | Integrated UDP discovery responder |
| Multiple receiver selection | Real-time transfer progress and animations |
| Manual IPv4 connection fallback | Received-document dashboard and status counters |
| PDF and DOCX selection and size validation | SHA-256 integrity verification |
| Transfer progress and delivery confirmation | Duplicate filename protection |
| Light and dark theme support | Configurable destination folder and file opening |

**Supported documents:** PDF (`.pdf`) and Word (`.docx`), up to **10 MB (10,000,000 bytes)** per file.

## Downloads

Visit the [GitHub Releases page](https://github.com/monkozen/PrintLink/releases) for distributable builds when published.

| Platform | Planned v1.0.0 distribution file |
| --- | --- |
| Android | `PrintLink-Sender-v1.0.0.apk` |
| Windows | `PrintLink-Receiver-v1.0.0.exe` |

The Android distribution is a signed APK. The intended Windows distribution is a self-contained x64 executable, which bundles the required .NET runtime. No separate discovery script is needed.

## Requirements

| Component | Requirement |
| --- | --- |
| Android device | Android 8.0 (API 26) or newer |
| Windows computer | 64-bit Windows compatible with .NET 10 WPF |
| Network | A shared, reachable IPv4 local network through Wi-Fi, Ethernet, or a hotspot |
| Transfer port | TCP 5050 |
| Discovery port | UDP 5051 |
| Internet access | Not required for local discovery or document transfer |

Internet access may be needed to download the applications, source code, or development dependencies initially.

## Getting Started

### 1. Set up the Windows Receiver

1. Download the Windows executable from Releases when available, or build it from source.
2. Launch PrintLink Receiver.
3. Select the destination folder where received documents should be stored. The default is the `PrintLinkReceived` folder under Documents.
4. Press **Start Listening**.
5. If Windows Firewall prompts you, allow the application on the trusted network you intend to use.

### 2. Connect the devices

Connect the Android phone and Windows computer to the same reachable local network. Supported arrangements include:

- Both devices connected to the same Wi-Fi router.
- Android connected via Wi-Fi and Windows connected via Ethernet to the same LAN.
- Android connected directly to a Windows-hosted mobile hotspot.

A Windows-hosted hotspot is a useful demonstration setup because automatic discovery has been successfully tested with it. Hotspot availability depends on the host's hardware and Windows configuration.

### 3. Send a document from Android

1. Install the signed PrintLink APK. Android may require permission to install apps from the selected source.
2. Open PrintLink Sender and grant local network access if prompted.
3. Press **Find Receivers**.
4. If one receiver is discovered, the app automatically selects it and checks its connection. If several are discovered, choose the intended receiver by hostname and IPv4 address.
5. After the receiver is reachable, press **Choose Document** and select a supported file.
6. Press **Send Document** and wait for the verification and delivery result.
7. On Windows, locate the received document in the dashboard or destination folder.

### Manual connection fallback

If no receivers are found, expand **Advanced Connection Settings**, enter the Windows computer's reachable local IPv4 address, and press **Test Connection**. The transfer port is fixed at `5050`.

On Windows, use `ipconfig` to find the IPv4 address of the network interface connected to the Android device. Do not use a VPN address or an address belonging to an unrelated network.

## System Architecture

PrintLink uses a **client-server architecture** over an IPv4 local area network. The Android Sender initiates discovery and transfer requests; the Windows Receiver responds and stores incoming documents.

```mermaid
flowchart LR
    A[Android Sender] <-->|Wi-Fi| L[Local router or hotspot]
    L <-->|Wi-Fi or Ethernet| W[Windows Receiver]
    W --> V[SHA-256 verification]
    V --> F[Local destination folder]
```

### Communication flow

```mermaid
sequenceDiagram
    participant A as Android Sender
    participant W as Windows Receiver
    A->>W: UDP broadcast discovery request (5051)
    W-->>A: UDP reply with hostname and TCP port
    A->>W: TCP connection test (5050)
    W-->>A: Connection status
    A->>W: TCP document metadata and file data
    Note over W: Verify SHA-256 and save without overwriting
    W-->>A: Transfer result
```

The receiver starts both TCP and UDP services when **Start Listening** is pressed and stops them when **Stop Listening** is pressed. Manual connection bypasses the discovery stage and uses the same TCP transfer protocol.

### Network protocols

| Protocol | Port | Purpose |
| --- | --- | --- |
| UDP/IPv4 | 5051 | Lightweight, connectionless receiver discovery |
| TCP/IPv4 | 5050 | Reliable, ordered connection testing and document delivery |
| SHA-256 | — | Application-level integrity verification of document contents |

#### UDP discovery protocol (V1)

Discovery uses UTF-8 messages and a randomly generated nonce to correlate responses with the current request.

```text
Request:  PLK_DISCOVER_V1|<nonce>
Response: PLK_RECEIVER_V1|<nonce>|<receiver-name>|5050
```

The Android client obtains the receiver's IPv4 address from the source address of the UDP response, validates the protocol and nonce, and removes duplicate endpoints. Windows advertises its machine hostname, with `PrintLink Receiver` as a fallback name.

#### TCP transfer protocol (PLK1)

The custom binary protocol begins with the four ASCII bytes `PLK1` followed by a one-byte operation code.

| Operation | Code |
| --- | ---: |
| Connection test | 1 |
| Send document | 3 |

The receiver returns a one-byte success/failure flag, a two-byte big-endian message length, and a UTF-8 status message. The document transfer includes metadata, file data, and an expected SHA-256 digest. The receiver validates the document and reports its result to the sender.

SHA-256 detects file-content mismatches; it is not encryption or proof of a receiver's identity.

## Technology Stack

| Layer | Technology |
| --- | --- |
| Android application | Kotlin, Jetpack Compose, Material 3 |
| Windows application | C#, WPF, XAML, .NET 10 |
| Networking | IPv4 sockets, UDP broadcast, TCP |
| Asynchronous processing | Kotlin coroutines, .NET asynchronous socket APIs |
| File integrity | SHA-256 |
| Build tools | Gradle Wrapper, Android Studio, .NET CLI |
| Version control | Git and GitHub |

## Repository Structure

```text
PrintLink/
├── android-app/                         # Android Sender
│   ├── app/src/main/java/com/example/printlink/
│   │   ├── MainActivity.kt
│   │   ├── PrintLinkTransferClient.kt
│   │   ├── TransferViewModel.kt
│   │   ├── discovery/                   # UDP discovery client and protocol
│   │   └── ui/theme/                    # Compose appearance
│   ├── app/src/test/                     # Local unit tests
│   ├── app/src/androidTest/              # Device instrumentation tests
│   └── app/build.gradle.kts
├── windows-receiver-wpf/                # Windows desktop Receiver
│   └── PrintLink.Receiver/
│       ├── MainWindow.xaml
│       ├── MainWindow.xaml.cs
│       ├── Services/                    # TCP, UDP and protocol logic
│       ├── Models/                      # Received-file data
│       └── Assets/                      # Application icon
├── windows-receiver/                    # Earlier console receiver implementation
└── README.md
```

For the final desktop application, use `windows-receiver-wpf`, not the earlier console receiver.

## Building from Source

Clone the repository:

```powershell
git clone https://github.com/monkozen/PrintLink.git
cd PrintLink
```

### Android Sender

**Prerequisites:** Android Studio, Android SDK API 37, and the Gradle/JDK toolchain configured by the project. The repository's Gradle daemon configuration requests JetBrains JDK 25.

Open `android-app` in Android Studio and synchronize Gradle. From the repository root, use PowerShell:

```powershell
cd android-app
.\gradlew.bat assembleDebug
```

Debug APK output:

```text
android-app/app/build/outputs/apk/debug/app-debug.apk
```

To install on a connected USB-debugging-enabled device:

```powershell
.\gradlew.bat installDebug
```

For a signed release, use **Build → Generate Signed App Bundle or APK → APK** in Android Studio, select the release variant, and provide your own valid signing key. Reuse the original signing key if distributing an update to an existing release. Keep signing keys and passwords outside the repository.

> **Release build note:** An earlier optimized signed build crashed during AndroidX initialization with an R8-related `IllegalAccessError`. Disabling release optimization (`optimization { enable = false }` in the release build type) was used as the stability workaround for the tested APK. Check that the corresponding fix is present in your checkout before creating a release, and test the actual signed APK on a physical device.

### Windows Receiver (WPF)

**Prerequisite:** .NET 10 SDK on Windows.

From the repository root:

```powershell
cd windows-receiver-wpf/PrintLink.Receiver
dotnet build -c Debug
dotnet run
```

To publish a self-contained Windows x64 executable:

```powershell
dotnet publish -c Release -r win-x64 --self-contained true `
    -p:PublishSingleFile=true `
    -p:IncludeNativeLibrariesForSelfExtract=true `
    -p:DebugType=None `
    -p:DebugSymbols=false `
    -p:Version=1.0.0 `
    -o publish
```

The expected executable is `publish/PrintLink.Receiver.exe`. Test it directly outside the development environment before distributing it. Preserve any additional files required by the publish output.

## Testing and Evaluation

The project was evaluated using a physical Android device (Infinix X695, Android 11), Windows laptops, local Wi-Fi, and a Windows-hosted hotspot.

### Development checks

- Android discovery and connection UI: 22/22 reported acceptance checks passed.
- Final Android branding and identification: 7/7 reported checks passed.
- Permanent WPF discovery integration: 17/17 reported checks passed.

### Final release acceptance

The signed APK and standalone EXE were evaluated together. The latest recorded checklist contains **27 passed, 0 failed, and 2 not tested out of 29 checks**. These figures describe the defined checklist, not universal network compatibility or a measured file-transfer success rate.

| Category | Passed | Total |
| --- | ---: | ---: |
| Release build verification | 7 | 7 |
| Regular Wi-Fi (manual connection) | 4 | 4 |
| Windows Mobile Hotspot | 7 | 8 |
| Offline operation | 5 | 6 |
| Listener lifecycle | 4 | 4 |
| **Total** | **27** | **29** |

The outstanding items were a separately recorded hotspot SHA-256 check (REL-19) and independent confirmation that the local network had no internet uplink (REL-21). Offline discovery and transfers were reported successful, but the absence of an uplink was not independently confirmed in that checklist. Some additional reliability and newer-Android permission tests were deferred.

### Run automated Android tests

From `android-app`:

```powershell
.\gradlew.bat testDebugUnitTest "--tests" "com.example.printlink.discovery.DiscoveryProtocolTest"
```

The instrumentation discovery test requires a connected Android device and a compatible discovery responder on a reachable network. Check the receiver name expected by the test before running it; the development test was originally written for a simulated receiver named `ACICSTANCE Corner`.

```powershell
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.printlink.discovery.ReceiverDiscoveryInstrumentedTest"
```

## Troubleshooting

| Issue | Suggested action |
| --- | --- |
| No receivers found | Verify that Windows is listening, both devices share a reachable LAN, and UDP 5051 is permitted. Try the Windows hotspot or manual IPv4 connection. |
| Receiver found but unreachable | Verify TCP 5050 is listening and permitted by the firewall. Discovery alone does not establish TCP reachability. |
| Receiver displays a VPN or wrong IPv4 | Disconnect the VPN if appropriate, or use `ipconfig` to find the correct local adapter address. |
| APK cannot replace an installed version | Debug and release APKs may have different signatures. Uninstall the previous app if needed; its local settings will be removed. |
| Signed APK crashes at startup | Confirm the release optimization workaround is present, regenerate the signed APK and inspect Logcat if the problem persists. |
| Unsupported or oversized document | Select a PDF or DOCX no larger than 10 MB. |
| Windows executable is flagged as unfamiliar | The distributed EXE is not Authenticode-signed. Obtain it only from the trusted project source and follow your organization's security policy. |

## Known Limitations and Security

- Automatic discovery requires a network that permits UDP broadcast communication. In testing, the regular Wi-Fi network did not support successful discovery, but manual TCP connection worked; the exact cause was not established. Windows Mobile Hotspot discovery succeeded.
- Devices must remain on a mutually reachable local network during transfers. No remote or internet-based transfer service is provided.
- The Windows IPv4 display may select an unsuitable network interface when multiple adapters or a VPN are active.
- Only Android-to-Windows PDF and DOCX transfers are supported, with a 10 MB file limit. iOS support, cloud synchronization, and automatic printing are outside the current scope.
- The discovery nonce and SHA-256 checksum do not authenticate users or receivers. The protocol does not provide end-to-end encryption. Use trusted, access-controlled local networks and avoid transferring sensitive documents over untrusted networks.
- A stopped or disconnected receiver may become unavailable after discovery; connection and transfer checks remain necessary.

## Academic Context

Developed as a three-member final project for **CS 312: Mobile Computing**, Computer Science Department, College of Informatics and Computing Sciences, Batangas State University — The National Engineering University, Alangilan Campus (First Semester, AY 2026–2027).

The project demonstrates practical applications of basic data communication, wireless local area networking, client-server architecture, transport-layer protocols, and file integrity verification.

### Contributors

- Project leadership and Android development
- Windows receiver development
- Network integration and quality assurance

See the [repository contributors](https://github.com/monkozen/PrintLink/graphs/contributors) for contribution history.

---

<div align="center">
  <strong>PrintLink</strong> — Offline Document Transfer<br />
  <sub>Built for practical document sharing on local networks.</sub>
</div>
