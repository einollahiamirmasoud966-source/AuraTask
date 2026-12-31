> [!TIP]
> **آپدیت مستقیم روی نسخه ۱.۷:**  
> نسخه `v1.8` با همان کلید امضای ثابت `v1.7` امضا شده است؛ پس روی گوشی‌هایی که `auratask-v1.7.apk` را نصب دارند، **مستقیم و بدون نیاز به حذف یا از دست رفتن داده‌ها** آپدیت می‌شود!

## نسخه ۱.۸ — آمار هفتگی، مطالعه داخل تمرکز زن و رفع باگ‌ها

- **صفحه جدید «آمار و مرور هفتگی»** (در بخش **بیشتر** و با ضربه روی نوار پیشرفت کارت امروز):
  - **رشته انجام کار (Daily Streak)** با آیکون شعله
  - کارت‌های خلاصه **امروز / ۷ روز اخیر / کل انجام‌شده / کارهای باز و عقب‌افتاده**
  - **نمودار میله‌ای ۷ روز اخیر** (طراحی سبک و کاملاً بومی Compose بدون کتابخانه اضافی)
  - **پیشرفت بر اساس پروژه**، **توزیع انرژی کارهای باز** و **خلاصه کتابخانه فایل‌ها** (تعداد PDF/Word/PPT و حجم کل)
- **فایل‌های پیوست‌شده داخل «تمرکز زن» (Pomodoro):** هنگام مطالعه یک کار که PDF/Word/PowerPoint پیوست دارد، می‌توانی همان‌جا از داخل صفحه تمرکز فایل را باز کنی در حالی که تایمر و صدای باران/باد در پس‌زمینه ادامه دارند.
- **هایلایت هوشمند جستجوی فارسی/عربی در نمایشگر Word:** جستجوی «کتاب» حالا «كتاب» و «برنامه نویسی» حالا «برنامه‌نویسی» را هم در متن هایلایت می‌کند.
- **اعلان کپی متن:** نمایش پیام تایید (`Toast`) هنگام کپی کل متن در نمایشگرهای Word و متن/کد.
- **رفع باگ‌های واقعی:**
  - حفظ اعداد فارسی عنوان کار در افزودن سریع (مثلاً «مرور ۲ فصل فردا ساعت ۱۸» دیگر «۲» را به «2» تبدیل نمی‌کند).
  - به‌روزرسانی خودکار تاریخ جلالی، شمارنده‌ها و کارهای امروز/عقب‌افتاده پس از باز کردن مجدد برنامه در روز بعد (`ON_RESUME`).
  - پاک‌سازی شرط تکراری در `upcomingGroup` و حذف import اضافی.
- شامل تست‌های واحد جدید برای آمار، رشته روزانه، حفظ اعداد فارسی و هایلایت جستجوی فارسی/عربی.

---

## Version 1.8 — Weekly Stats, Study Files in Focus & Bug Fixes

- **Direct in-place update over `v1.7`** (same fixed signing key — zero data loss!).
- **New Weekly Stats screen** under **More** (and by tapping Today's progress bar): daily streak, KPI summary cards, native Compose 7-day bar chart, per-project progress bars, energy breakdown, and library summary.
- **Attached files inside Zen Focus (Pomodoro)** so you can open linked PDF/Word/PowerPoint files without leaving your focus session.
- **Persian/Arabic-aware search highlighting** inside the Word (`.docx`) reader (handles `ي/ی`, `ك/ک`, digits, and ZWNJ).
- **Copy confirmation Toast** in Word & Text/Code readers.
- **Bug fixes:** preserve Persian digits in task titles during natural-date quick-add, refresh day/date counters on `ON_RESUME`, clean up redundant `upcomingGroup` branch and unused import.
- Added unit tests for `computeStats`, streak calculation, `normalizedMatchRanges`, and Persian digit preservation.
