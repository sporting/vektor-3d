# Vektor 3D — Precision Optical 3D Rangefinder

<p align="center">
  <strong>English</strong> | <a href="./README.zh-TW.md">繁體中文</a>
</p>

**Vektor 3D** is a modern, **100% ad-free**, offline-first Android 3D optical rangefinder rewritten from the ground up in **Kotlin, Jetpack Compose, and CameraX**. Designed with a **2026 Neo-Tactile Optical Instrument** aesthetic (*Leica Carbon × International Signal Orange × Optical Lime*), it replaces traditional 2D high-school trigonometry with **SO(3) 3D rotation-matrix ray intersection**, **Camera2 pinhole pixel-ray projection (Freeze & Drag)**, **anti-shake AUTO/countdown quiet sampling**, **posture guidance**, and **RSS scale-aware accuracy estimation**.

---

## Key Features

- **60fps Live Continuous Distance & Live Height Tracking (`Dist & Height`)**
  - Point at the ground for instant 60fps horizontal and slant distance.
  - Lock the target's base once, then sweep the camera upward or sideways: the reticle immediately tracks **real-time height (`LIVE H`)**, lateral offset (`ΔX`), and 3D span at 60fps.
- **Single-Shot Freeze & Drag 3D (`Camera2 Pinhole Intrinsics`)**
  - Reads hardware focal length (`LENS_INFO_AVAILABLE_FOCAL_LENGTHS`) and physical sensor size (`SENSOR_INFO_PHYSICAL_SIZE`) to project any pixel $(u, v)$ on a single frozen shot into a 3D world ray.
  - Includes a **2.5× anti-occlusion magnifier loupe** above your fingertip so you can align endpoints comfortably with **zero arm movement and zero gyroscope drift**.
- **2-Point 3D Span (`Ground 2-Pt` & `Facade 3D`)**
  - Measures arbitrary ground distances via Law of Cosines using gyro-fused relative yaw (`TYPE_GAME_ROTATION_VECTOR`) to resist indoor magnetic interference.
  - Projects any two elevated points onto an anchored vertical facade to compute horizontal width ($\Delta X$), vertical delta ($\Delta Z$), and 3D diagonal span.
- **Swiss Precision Dual-Axis Inclinometer (`Level`)**
  - 360° circular protractor dial with live Pitch, Roll, Slope %, Azimuth, `0° / 45° / 90°` lime snap confirmation, relative zero (`Δ`), and freeze hold.
- **Anti-Shake Shutter (`AUTO` Steady-Lock + `2s / 3s / 5s / 0s`)**
  - Eliminates screen-tap vibration impulse. In `AUTO` mode, waits until hand jitter settles below `0.14°`, then collects a strictly vibration-free `400ms` quiet burst and applies a **trimmed mean** filter to discard spike outliers.
- **Ergonomic Posture Guidance & Precision Calibration**
  - Blueprint posture diagrams for **Chest Stand (`0.80×`)**, **Eye Stand (`0.92×`)**, **Seated (`0.62×`)**, and **Tripod / Custom Height** (no standing requirement).
  - Built-in **1.5s hands-off Zero-Level Calibration** and **Known-Distance Lens Height Solver**.
- **Scale-Aware RSS Error Estimation**
  - Displays both absolute error (`±cm / ±m`) and relative percentage (`±%`), adapting tolerance feedback across **Close Objects (`<3m`)**, **Medium Spaces (`3–12m`)**, and **Far Buildings (`>12m`)**.
- **5-Language Instant Switching & Offline Room Vault**
  - Switch seamlessly without restarting between **繁體中文**, **English**, **简体中文**, **日本語**, **한국어**, or **Follow System**.
  - All measurements, 3D breakdowns, error ratings, and field notes are stored offline in **Room SQLite** with text-summary sharing.

---

## Mathematical & Sensor Fusion Architecture

1. **Roll-Immune 3D Camera Optical Axis (ENU World Frame)**
   From the hardware-fused 3×3 rotation matrix $\mathbf{R}$ (`TYPE_ROTATION_VECTOR` → `TYPE_GAME_ROTATION_VECTOR` → `TYPE_GRAVITY + TYPE_MAGNETIC_FIELD`), the rear camera optical ray along Device $-Z$ is:
   $$\mathbf{d} = \mathbf{R}\cdot(0, 0, -1)^T = (-R_{02},\, -R_{12},\, -R_{22})$$
   Ground intersection at $z = 0$ from camera origin $\mathbf{O} = (0, 0, H_{\text{lens}})$ solves directly via $t = -H_{\text{lens}} / d_z$, immune to phone roll and Euler gimbal lock.

2. **Pinhole Camera Pixel-to-3D Ray Projection (Freeze & Drag)**
   For normalized screen coordinates $(u, v) \in [0, 1]^2$ at zoom $z$:
   $$\mathbf{d}_{\text{cam}}(u, v) = \text{normalize}\!\left((2u - 1)\frac{\tan(\text{FOV}_h/2)}{z},\; (1 - 2v)\frac{\tan(\text{FOV}_v/2)}{z},\; -1\right)$$
   $$\mathbf{d}_{\text{world}}(u, v) = \mathbf{R} \cdot \mathbf{R}_x(-\Delta\theta_0) \cdot \mathbf{d}_{\text{cam}}(u, v)$$

3. **RSS Dual-Source Error Propagation**
   Combines lens-height uncertainty $\sigma_H$ and angular uncertainty $\sigma_\theta$ (calibration bias + live jitter):
   $$\Delta D = \sqrt{\left(D \cdot \frac{\sigma_H}{H_{\text{lens}}}\right)^2 + \left(\frac{H_{\text{lens}}}{\sin^2|\theta|} \cdot \sigma_{\theta,\text{rad}}\right)^2}$$

---

## Getting the Best Field Accuracy

1. Open **Calibration & Setup → Zero Level**, place the phone flat or aim at a true level horizon, and run **Zero Calibration** once per device.
2. Select your matching **Posture** (or measure exact lens height in **Tripod / Custom** mode), or run **Ref Distance Calibration** from a known `2.00 m` floor mark.
3. Keep **`AUTO`** or **`2s`** anti-shake timer enabled, brace your elbows against your ribs, and keep your wrist height fixed while sweeping upward for live height.
4. For objects that fit inside one frame, tap **Freeze 3D** to align endpoints with the magnifier loupe for maximum precision.

---

## Build & GitHub Actions APK

### Local Build & Unit Tests
```bash
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

### Automated GitHub Actions APK Build
Every push, pull request, or manual run triggers `.github/workflows/android-build.yml`:
1. Runs all JVM unit tests (`RangefinderMathTest`).
2. Automatically provisions a CI `debug.keystore` if absent and builds an installable **Debug APK**.
3. Uploads the APK as a downloadable **GitHub Actions Artifact** (`vektor-3d-debug-apk`).
4. *(Optional Release Signing)* Configure repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` to automatically build a signed **Release APK** and attach it to GitHub Releases whenever you push a `v*` tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`).

---

## Tech Stack

- **UI**: Jetpack Compose, Material 3, Custom Canvas Optics, Edge-to-Edge Insets
- **Camera & Sensors**: CameraX (`camera-camera2`, `camera-lifecycle`, `camera-view`), Camera2 Intrinsics, Android Sensor Fusion
- **Persistence**: Room (KSP) + Jetpack DataStore Preferences
- **Testing & CI**: JUnit 4, Robolectric, GitHub Actions
