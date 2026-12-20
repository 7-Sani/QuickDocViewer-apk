# Privacy Policy for QuickDocViewer

**Effective date:** December 20, 2026  
**Developer:** 7-Sani  
**Package ID:** `com.sani.docviewer.reader`

## Summary

QuickDocViewer is a completely offline document viewer. **We do not collect, store, transmit, sell, or share any personal data.**

## Data Collection

- **No personal information collected:** QuickDocViewer does not ask for an account, name, email, phone number, or location.
- **No internet access:** The app does not declare the `INTERNET` permission in its Android manifest and cannot send any data over a network.
- **No ads or analytics:** QuickDocViewer contains no advertising SDKs, crash-reporting SDKs, or third-party tracking libraries.

## File Access & Local Storage

- Files are opened only when you explicitly choose them using Android's Storage Access Framework or open them from another app via an Android Intent.
- QuickDocViewer does **not** request broad storage permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or `MANAGE_EXTERNAL_STORAGE`).
- Document contents are parsed and rendered strictly in memory on your device and are never uploaded anywhere.
- Your recent-file history (file URI, display name, type, size, timestamp, and star status) and theme preference are saved locally in private app storage (`SharedPreferences`) on your device. Cloud backup and device-to-device transfer are disabled (`android:allowBackup="false"`). You can clear recent files at any time inside **Settings → Clear Recent Files**, or by clearing the app's data / uninstalling the app.

## Third-Party Sharing

QuickDocViewer does not share data with third parties. If you explicitly tap **Share** or **Open with another app**, Android hands your chosen file directly to the app you select.

## Children's Privacy

Because QuickDocViewer collects no personal information from anyone, it does not knowingly collect data from children under 13.

## Changes to This Policy

If this privacy policy changes in a future update, the updated policy will be published at this same location with a revised effective date.

## Contact

For questions about this privacy policy, open an issue in the project repository: https://github.com/7-Sani/QuickDocViewer-apk
