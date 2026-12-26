# Pary Mail Android

اپلیکیشن اندروید بومی (Kotlin + Jetpack Compose + Material 3) برای سرویس ایمیل موقت سریع و امن **[Pary Mail](https://mail.pary.cc.cd)**.

Native Android client built with **Kotlin**, **Jetpack Compose**, and **Material 3** for **[Pary Mail](https://mail.pary.cc.cd)**.

---

## امکانات / Features

- **دو حالت اتصال / Dual Auth Modes:**
  - **Account Mode:** ورود و ثبت‌نام با ایمیل و رمز عبور + نشست امن `__Host-pary_session` + تأیید هیبریدی (کد ۶ رقمی یا تأیید معکوس رایگان از طریق ارسال `PM-XXXXXX` به `verify@pary.cc.cd`).
  - **API Key Mode (`pm_live_...`):** اتصال مستقیم با کلید محدودشده، نمایش `scopes`، صندوق‌های مجاز و نوار پیشرفت سهمیه ایمیل (`GET /api/v1/me`).
- **مدیریت صندوق‌ها / Mailboxes:** ساخت آدرس تصادفی یا دلخواه با بررسی زنده آزاد بودن، نمایش نشان **دائمی** برای ایمیل‌های رزروشده (`expiresAt = null`)، کپی سریع، و حذف.
- **OTP و Long-Poll زنده:** کپی یک‌ضربه‌ای کد OTP روی کارت پیام + دکمه **OTP** برای انتظار زنده ۲۵ ثانیه‌ای (`/wait?timeout=25&otp_only=1`).
- **نمایشگر امن ایمیل / Sandboxed Reader:**
  - `WebView` ایزوله (`javaScriptEnabled = false`, `allowFileAccess = false`, مسدودسازی پیش‌فرض تصاویر خارجی/ردیاب‌ها).
  - پیش‌نمایش دامنه واقعی قبل از باز کردن لینک‌های خارجی (ضد فیشینگ).
  - هشدار فایل‌های پیوست پرخطر (`dangerous: true`) و دانلود امن از طریق `FileProvider`.
  - تب‌های **HTML امن** / **متن ساده** / **هدرها** (SPF/DKIM/DMARC).
- **مدیریت کلیدهای API (در حالت حساب):** ساخت کلید با انتخاب `scopes`، لیست صندوق‌های مجاز، سهمیه و دوره (`lifetime`/`daily`/`monthly`)، نمایش یک‌باره کلید، ریست سهمیه، لغو/فعال‌سازی و حذف.
- **دوزبانه و تم‌دار:** پشتیبانی کامل از **فارسی (RTL)** و **انگلیسی (LTR)** + تم روشن، تاریک و سیستم (رنگ‌بندی Emerald-Teal `#0F766E` / `#14B8A6` و Amber `#F59E0B`).
- **امنیت دستگاه:** ذخیره‌سازی رمزنگاری‌شده توکن/کوکی با Android Keystore (`EncryptedSharedPreferences`)، اجبار HTTPS (`usesCleartextTraffic="false"`) و `allowBackup="false"`.

## دانلود APK / Download APK

هر بار که کدی روی شاخه `main` پوش می‌شود، GitHub Actions فایل `app-debug.apk` را بیلد می‌کند.
از تب **Actions** همین مخزن، آخرین اجرای موفق (`Build Android APK`) را باز کرده و از بخش **Artifacts** فایل **`pary-mail-debug-apk`** را دانلود کنید.

## ساختار API / Endpoints

- Web Portal: `https://mail.pary.cc.cd`
- OpenAPI 3.1 Spec: `https://mail.pary.cc.cd/openapi.json`
- AI Agent Guide: `https://mail.pary.cc.cd/llms.txt`

## بیلد محلی / Local Build

```bash
gradle assembleDebug
# یا با Android Studio باز کنید (JDK 17, Android SDK 35)
```

Output: `app/build/outputs/apk/debug/app-debug.apk`
