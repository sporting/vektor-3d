# Vektor 3D — 三維光學測距儀

<p align="center">
  <a href="./README.md">English</a> | <strong>繁體中文</strong>
</p>

**Vektor 3D** 是一款**完全無廣告**、純離線運作的新世代 Android 三維光學測距儀，以 **Kotlin、Jetpack Compose 與 CameraX** 重新打造。視覺採用 **2026 新觸覺精密光學儀器美學（萊卡暖碳黑 × 國際訊號橘 × 工程雷射萊姆）**，並將底層演算法從傳統高中 2D 三角函數全面升級為 **SO(3) 3D 旋轉矩陣射線幾何**、**Camera2 針孔內參單拍定格投影（Freeze & Drag）**、**防手震 `AUTO` 靜止自動鎖定／倒數靜默採樣**、**量測姿勢引導**與**情境感知雙維度誤差估算**。

---

## 核心功能亮點

- **60fps 即時連續測距與鎖底即時追高（測距追高）**
  - 開啟鏡頭對準地面，準星旁即以 60fps 即時跳出水平距離與空間斜距。
  - 在目標底部按下鎖定後，原地上下左右移動鏡頭即可**即時追蹤目前準星指向的高度（`LIVE H`）**、橫向偏移（`ΔX`）與 3D 空間距，邊掃邊讀數，隨時按快門鎖定或存檔。
- **單拍定格拖點 3D 精量（Camera2 針孔光學投影）**
  - 讀取實體相機焦距（`LENS_INFO_AVAILABLE_FOCAL_LENGTHS`）與感光元件物理尺寸（`SENSOR_INFO_PHYSICAL_SIZE`），將單張定格畫面上的任意像素 $(u, v)$ 精確投影為 3D 空間射線。
  - 拖曳 A／B 錨點時自動於指尖上方浮現 **2.5× 防遮擋放大鏡準星**，**徹底消除兩點間手臂移動與陀螺儀漂移誤差**。
- **兩點 3D 寬度與空間跨距（地面兩點／立面 3D）**
  - **地面兩點**：結合陀螺儀融合相對偏航角（`TYPE_GAME_ROTATION_VECTOR`）與餘弦定理，抗室內鋼筋磁場干擾。
  - **立面 3D**：先鎖定牆面底距建立垂直基準面，再鎖定牆上任意兩點，即時分解水平寬度（$\Delta X$）、垂直高差（$\Delta Z$）與 3D 直線跨距。
- **專業雙軸水平儀與仰俯角量角器（水平儀）**
  - Swiss / Braun 風格 360° 精密圓形量角盤，顯示俯仰角、滾轉角、坡度百分比與方位角；接近 `0° / 45° / 90°` 自動亮起雷射萊姆高光提示，支援相對歸零（`Δ`）與凍結存檔。
- **防手震快門（`AUTO` 靜止自動鎖定 ＋ `2s / 3s / 5s / 0s`）**
  - 徹底消除大拇指點擊螢幕瞬間對陀螺儀造成的衝擊震動。`AUTO` 模式於離手回穩（抖動 `< 0.14°`）後自動在 **400ms 無震動馬達靜默窗口** 採樣多幀，並以**截尾均值（Trimmed Mean）**剔除突波。
- **量測姿勢圖文引導與快速校正精靈**
  - 內建四種工業藍圖姿勢示意：**胸前站姿（`身高 × 0.80`）**、**眼平站姿（`身高 × 0.92`）**、**坐姿量測（`身高 × 0.62`）**與**腳架／自訂鏡頭高（不受站立限制）**。
  - 內建附帶 1.5 秒離手倒數的**水平零點歸零**與**已知距離反推有效鏡頭高度**校正工具。
- **情境感知雙維度誤差估算（RSS 合成誤差模型）**
  - 同時呈現絕對誤差（`±cm / ±m`）與相對誤差（`±%`），並依 **近距小物（`<3m`）**、**中距空間（`3–12m`）**、**遠距建物（`>12m`）** 三尺度給予貼心精度評價與改善建議。
- **五國語言免重啟即時切換 & Room 本機離線紀錄**
  - 支援 **繁體中文、English、简体中文、日本語、한국어** 與跟隨系統，於設定中點選即刻切換且不中斷相機預覽。
  - 所有量測數據、3D 拆解、誤差等級與現場備註離線保存於 Room 資料庫，免登入、支援一鍵文字分享。

---

## 核心演算法與精準度優化原理

1. **抗滾轉 3D 旋轉矩陣光軸向量法（ENU 世界座標系）**
   透過 Android 硬體融合 3×3 旋轉矩陣 $\mathbf{R}$（優先順序：`TYPE_ROTATION_VECTOR` → `TYPE_GAME_ROTATION_VECTOR` → `TYPE_GRAVITY + TYPE_MAGNETIC_FIELD`），直接求解後鏡頭光軸（裝置 $-Z$ 軸）於世界座標的方向向量：
   $$\mathbf{d} = \mathbf{R}\cdot(0, 0, -1)^T = (-R_{02},\, -R_{12},\, -R_{22})$$
   再以射線 $\mathbf{O} + t\mathbf{d}$ 與地面 $z=0$（或垂直立面）求交點，完全免疫手機微傾（Roll）與傳統歐拉角萬向節鎖問題。

2. **針孔相機內參單拍投影（Freeze & Drag）**
   已知變焦倍率 $z$ 與視場角 $(\text{FOV}_h, \text{FOV}_v)$，畫面上任意歸一化像素 $(u, v) \in [0, 1]^2$ 對應的 3D 空間射線為：
   $$\mathbf{d}_{\text{cam}}(u, v) = \text{normalize}\!\left((2u - 1)\frac{\tan(\text{FOV}_h/2)}{z},\; (1 - 2v)\frac{\tan(\text{FOV}_v/2)}{z},\; -1\right)$$
   $$\mathbf{d}_{\text{world}}(u, v) = \mathbf{R} \cdot \mathbf{R}_x(-\Delta\theta_0) \cdot \mathbf{d}_{\text{cam}}(u, v)$$

3. **RSS 雙來源合成誤差傳遞模型**
   同時合成鏡頭高度不確定度 $\sigma_H$ 與角度不確定度 $\sigma_\theta$（基準殘差＋即時手部抖動方差）：
   $$\Delta D = \sqrt{\left(D \cdot \frac{\sigma_H}{H_{\text{lens}}}\right)^2 + \left(\frac{H_{\text{lens}}}{\sin^2|\theta|} \cdot \sigma_{\theta,\text{rad}}\right)^2}$$

---

## 實地量測最佳精度指南

1. 初次使用可先至 **校正與設定 → 水平歸零**，將手機平放或對準水平線執行一次零點補償。
2. 確認符合您當下站姿或坐姿的**姿勢模式**，若量測近距小物或追求最高精度，建議改用**腳架／自訂鏡頭高**或站在 `2.00 m` 記號處執行**已知距反校**。
3. 保持開啟 **`AUTO`** 或 **`2s`** 防手震快門，量測時手肘微貼身體防抖；鎖定底點後**保持手腕高度不動**，僅旋轉手腕向上掃描高度。
4. 目標若能完整放進單一取景畫面，建議點擊 **定格精量** 以放大鏡直接對齊邊緣像素。

---

## 建置與 GitHub Actions 自動產出 APK

### 本機建置與單元測試
```bash
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

### GitHub Actions 自動化建置 APK
專案已內建 `.github/workflows/android-build.yml`，每次 `push`、`pull_request` 或於 GitHub Actions 頁面手動觸發（`workflow_dispatch`）時會自動執行：
1. 執行完整 JVM 數學與誤差引擎單元測試（`RangefinderMathTest`）。
2. 若 CI 環境尚無 `debug.keystore`，自動透過 `keytool` 生成標準除錯簽章並編譯可安裝之 **Debug APK**。
3. 將 APK 自動上傳至該次執行的 **Artifacts**（`vektor-3d-debug-apk`），點擊即可下載安裝至 Android 手機。
4. **（選配正式簽章與自動發佈 Release）**：若於 GitHub 專案 Settings → Secrets 設定 `KEYSTORE_BASE64`、`STORE_PASSWORD` 與 `KEY_PASSWORD`，工作流程亦會自動建置正式簽章 **Release APK**；當推送版本標籤（例如 `git tag v1.0.0 && git push origin v1.0.0`）時將自動建立 GitHub Release 並附加 APK 下載檔案。

---

## 技術架構

- **介面與視覺**：Jetpack Compose、Material 3、客製化 Canvas 光學準星與游標尺、Edge-to-Edge 安全區
- **相機與感測**：CameraX (`camera-camera2` / `camera-lifecycle` / `camera-view`)、Camera2 實體內參、Android 9-DOF / 6-DOF 感測器融合
- **離線儲存**：Room Database (KSP) + Jetpack DataStore Preferences
- **測試與自動化**：JUnit 4、Robolectric、GitHub Actions
