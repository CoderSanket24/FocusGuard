# Privacy Policy for FocusGuard

**Effective Date:** December 9, 2026  
**Developer:** Sanket Botre  
**Package Name:** `com.sanketbotre.focusguard`  
**Source & Support:** [https://github.com/CoderSanket24/FocusGuard](https://github.com/CoderSanket24/FocusGuard)

---

## 1. Overview & Core Privacy Commitment

**FocusGuard** is a 100% offline Android productivity tool designed to detect and exit addictive short-form video feeds (such as YouTube Shorts, Instagram Reels, and LinkedIn vertical video feeds) while keeping normal app feeds, messages, subscriptions, and long-form content accessible.

FocusGuard does **not** request the Android `INTERNET` permission. Because the app has zero network access, **no personal data, screen content, browsing history, usage analytics, or diagnostics can ever leave your device.**

---

## 2. Information We Do Not Collect

FocusGuard collects, transmits, sells, and shares **zero** data with the developer or any third party:
- No account registration, names, email addresses, or phone numbers
- No analytics SDKs, advertising SDKs, or crash-reporting trackers
- No screenshots, screen recordings, keystrokes, typed text, passwords, or payment details
- No lists of your contacts, installed unrelated apps, or network identifiers

---

## 3. On-Device Preferences & Statistics

FocusGuard stores only lightweight app settings locally on your device using Android `SharedPreferences` (`focusguard_prefs.xml`):
- Which supported apps you chose to guard (YouTube, Instagram, LinkedIn)
- Optional Study-Hour Schedule times (`startTime`, `endTime`, enabled toggle)
- Pause / Resume state and prominent Accessibility disclosure consent status
- Local daily, all-time, and per-app "blocks prevented" counter integers

You can clear this local data at any time by resetting daily stats in the app, clearing app storage in Android Settings, or uninstalling FocusGuard.

---

## 4. AccessibilityService API Disclosure

FocusGuard uses Android's `AccessibilityService` API (`FocusGuardService`) **strictly on-device** to detect when a supported short-form video player opens so it can automatically press Back and return you to the previous screen.

To preserve strict least privilege:
- **Scoped Package Monitoring:** `accessibility_service_config.xml` restricts event delivery strictly to the target packages (`com.google.android.youtube`, `com.instagram.android`, and `com.linkedin.android`) and dynamically updates `packageNames` to exclude any app you toggle off.
- **No Screen Overlays:** FocusGuard does not draw windows (`SYSTEM_ALERT_WINDOW`) over other apps or banking/payment screens.
- **What Is Inspected:** In-memory window node View IDs and limited accessibility labels strictly within active supported apps to distinguish full-screen short-form players from normal feeds, Stories, and Direct Messages. Node hierarchies are evaluated transiently in memory and discarded immediately without saving to storage or sending off-device.
- **Action Taken:** When a full-screen short-form player is confirmed, FocusGuard triggers `GLOBAL_ACTION_BACK` to exit the distraction feed.

FocusGuard requires your explicit consent in an in-app disclosure modal before directing you to Android Accessibility Settings, and you can pause or disable the service at any time via Android Settings, the Quick Settings tile, or Android's Volume-Key Accessibility shortcut.

---

## 5. Battery Optimization Permission

FocusGuard declares `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` solely to allow you, upon explicit user action, to exempt the background service from aggressive OS battery killing during study sessions. This permission grants no data access.

---

## 6. Children's Privacy

FocusGuard does not knowingly collect personal information from anyone, including children under 13 (or the applicable age of digital consent in your jurisdiction), as zero user data is collected or transmitted.

---

## 7. Changes & Contact

If this Privacy Policy is updated in a future release, the revised effective date and text will be published here and in the app repository.

For support or privacy questions, please open an issue at:  
[https://github.com/CoderSanket24/FocusGuard/issues](https://github.com/CoderSanket24/FocusGuard/issues)
