# FocusGuard — Store Listing & Launch Kit (PhonePe Appstore & Samsung Galaxy Store)

**App Name:** FocusGuard  
**Package ID:** `com.sanketbotre.focusguard`  
**Version:** `1.0.0` (`versionCode = 1`)  
**Category:** Productivity / Tools  
**Pricing:** Free (No ads, no in-app purchases)  
**Website URL (Live):** `https://focusguard-sand.vercel.app/`  
**Privacy Policy URL (Live):** `https://focusguard-sand.vercel.app/privacy-policy.html`  

---

## 1. Store Copy (Copy-Paste Ready)

### Short Description (69 chars — limit 80)
> Exit YouTube Shorts, Instagram Reels & LinkedIn videos. 100% offline.

### Full Description
FocusGuard helps you stay focused by automatically exiting distracting short-form video feeds while keeping the useful parts of your apps intact.

Unlike full-app blockers that lock you out completely, FocusGuard works surgically:
- **YouTube:** Automatically exits the full-screen vertical Shorts player while leaving Home feeds, Search, Subscriptions, and long-form videos untouched.
- **Instagram:** Exits the full-screen Reels viewer while keeping your Home Feed, Stories, Search grid, and Direct Messages accessible.
- **LinkedIn:** Exits the immersive vertical video feed while keeping regular posts, articles, and messages open.

**Designed for Deep Study & Digital Wellbeing**
- **Study-Hour Schedule:** Block short-form feeds all day or restrict protection to Morning, Workday, Evening, or custom hours.
- **Quick Settings Tile:** Pause or resume protection straight from your notification shade.
- **On-Device Block Stats:** Track how many distracting feeds FocusGuard stopped today, all-time, and per app.
- **No Overlay Windows:** FocusGuard never draws opaque windows over your apps or feeds.

**100% Offline Privacy Guarantee**
FocusGuard does not declare Android's INTERNET permission. Zero analytics, zero ads, and zero personal data ever leave your phone.

**Accessibility Service Disclosure**
FocusGuard uses Android's AccessibilityService API solely on-device for the apps you enable (YouTube, Instagram, LinkedIn) to detect when a full-screen short-form player opens and automatically perform a Back navigation action to exit it. No personal content, text input, or passwords are read, recorded, or shared.

---

### Suggested Tags / Keywords
`focus`, `shorts blocker`, `reels blocker`, `productivity`, `digital wellbeing`, `screen time`, `study timer`, `offline privacy`

---

## 2. Accessibility Review Notes (For Store Reviewers)

Include this note in the **Review Notes / Instructions** box when submitting to **PhonePe Appstore** and **Samsung Galaxy Store**:

> FocusGuard declares `BIND_ACCESSIBILITY_SERVICE` strictly to power its core user-requested feature: detecting and exiting short-form vertical video players (YouTube Shorts, Instagram Reels, LinkedIn immersive video) on-device.
>
> **How to test:**
> 1. Launch FocusGuard and review the prominent in-app Accessibility Permission Disclosure dialog.
> 2. Tap "Agree & Open Settings" and enable FocusGuard in Android Accessibility Settings.
> 3. Open YouTube and verify normal Home browsing works untouched; tap "Shorts" to verify FocusGuard detects the vertical Shorts view ID and triggers a single System Back navigation out of Shorts.
> 4. Open Instagram -> Home feed works normally; tap Reels -> FocusGuard triggers a single Back navigation to Home without exiting the app.
>
> **Least Privilege & Security:**
> - `android:packageNames` scopes events strictly to `com.google.android.youtube`, `com.instagram.android`, and `com.linkedin.android` (and dynamically narrows to user-enabled apps).
> - `flagRetrieveInteractiveWindows` and `SYSTEM_ALERT_WINDOW` are NOT used.
> - `android.permission.INTERNET` is NOT declared anywhere in `AndroidManifest.xml`; zero data leaves the device.

*(Optional tip: Record a 25-second screen capture showing steps 1–4 above and upload/link it if the portal requests a demo video.)*

---

## 3. Packaged Store Graphics Checklist (`store_assets/`)

| Asset | File | Dimensions & Format | Store Target |
| :--- | :--- | :--- | :--- |
| App Icon | `store_assets/icon_512x512.png` | 512 × 512 px, 32-bit PNG | PhonePe Appstore & Galaxy Store |
| Feature Banner | `store_assets/feature_graphic_1024x500.png` | 1024 × 500 px, 24-bit RGB PNG (no alpha) | PhonePe Appstore / Google Play format |
| Hero Cover (16:9) | `store_assets/hero_banner_1200x675.png` | 1200 × 675 px, 24-bit RGB PNG (no alpha) | Galaxy Store / Promo Banner |
| Screenshots (5 Framed 9:16) | `store_assets/screenshots/screen_1_protection.png` .. `screen_5_light_theme.png` | 1080 × 1920 px, 24-bit RGB PNG (ratio 1.78:1 < 2:1 max) | PhonePe Appstore & Galaxy Store (4–8 required) |

---

## 4. Live Privacy Policy Site & Release Signing

### A. Hosted Privacy Policy (Live on Vercel — Code Repo Stays Private)
- Static site ([docs/index.html](../docs/index.html) & [docs/privacy-policy.html](../docs/privacy-policy.html)) is deployed publicly to Vercel project `focusguard` (`prj_H0QrUYmCd6GulLXWt070AYAFxCk2`) with SSO/password protection disabled:
  - **Overview:** `https://focusguard-sand.vercel.app/`
  - **Privacy Policy:** `https://focusguard-sand.vercel.app/privacy-policy.html`
- Your main GitHub repository (`CoderSanket24/FocusGuard`) can remain **Private**—no Kotlin source code is exposed on Vercel.

### B. Generate Your Release Signing Key & Signed Store Binaries
1. Copy `keystore.properties.example` to `keystore.properties` (already git-ignored in `.gitignore`).
2. Generate your permanent release keystore (store password & backup safely offline!):
   ```powershell
   keytool -genkey -v -keystore D:\FocusGuard\focusguard-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias focusguard
   ```
3. Fill your passwords in `D:\FocusGuard\keystore.properties`.
4. Run tests and build **signed** release `.apk` and `.aab`:
   ```powershell
   .\gradlew.bat test assembleRelease bundleRelease
   ```
   Signed outputs appear at:
   - `app\build\outputs\apk\release\app-release.apk`
   - `app\build\outputs\bundle\release\app-release.aab`
