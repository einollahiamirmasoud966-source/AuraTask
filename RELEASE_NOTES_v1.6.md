> [!IMPORTANT]
> **راهنمای نصب روی نسخه ۱.۵ (بسیار مهم)**  
> به‌دلیل تغییر کلید امضای دیجیتال (Signing Key) در نسخه ۱.۶، اندروید اجازه آپدیت مستقیم روی نسخه ۱.۵ را نمی‌دهد و ممکن است پیام `App not installed as package conflicts with an existing package` نمایش داده شود.  
> **برای ارتقای بدون از دست رفتن اطلاعات:**
> 1. در نسخه **۱.۵** به **تنظیمات ← خروجی JSON (پشتیبان)** بروید و فایل پشتیبان را ذخیره کنید.  
>    *(توجه: فایل‌های PDF/Word/PowerPoint داخل تب «فایل‌ها» در JSON ذخیره نمی‌شوند؛ از نسخه اصلی آن‌ها روی گوشی مطمئن شوید.)*
> 2. نسخه **۱.۵** را از گوشی حذف (Uninstall) کنید.
> 3. فایل `auratask-v1.6-debug.apk` را نصب کنید.
> 4. در نسخه **۱.۶** به **تنظیمات ← بازیابی از JSON** بروید و فایل بکاپ را وارد کنید (کاملاً سازگار با بکاپ ۱.۵).
>
> **Important upgrade note (from v1.5 to v1.6):**  
> Because v1.6 is signed with a new signing key, Android cannot update directly over v1.5 (`App not installed as package conflicts with an existing package`).  
> To upgrade safely: **Export JSON backup in v1.5** (and keep separate copies of any files stored under **Files**), **uninstall v1.5**, **install `auratask-v1.6-debug.apk`**, then **Import JSON in v1.6**.

---

## نسخه ۱.۶ — نمایشگر داخلی PDF، Word و PowerPoint

- **نمایشگر داخلی PDF (کاملاً آفلاین با `PdfRenderer`):** اسکرول روان عمودی، زوم دو انگشتی و دابل‌تپ، رفتن سریع به صفحه دلخواه، حالت شب ملایم برای مطالعه در نور کم، ذخیره و ادامه از آخرین صفحه خوانده‌شده، اشتراک‌گذاری و باز کردن با برنامه دیگر.
- **نمایشگر داخلی Word (`.docx`):** نمایش تیترها، متن‌های بولد/ایتالیک/زیرخط/خط‌خورده، رنگ و سایز فونت، فهرست‌ها، جداول قابل اسکرول، تصاویر درون سند (با بزرگ‌نمایی تمام‌صفحه)، تشخیص خودکار راست‌به‌چپ فارسی و چپ‌به‌راست انگلیسی، جستجو در متن، تغییر اندازه فونت و کپی کل متن.
- **نمایشگر داخلی PowerPoint (`.pptx`):** ورق زدن افقی اسلایدها، نمای کلی (Grid/List)، یادداشت ارائه‌دهنده (Speaker Notes)، پشتیبانی از پس‌زمینه اسلاید، تصاویر، جداول، رنگ متن و ذخیره آخرین اسلاید.
- **نمایشگر داخلی متن و کد (`.txt`, `.md`, `.json`, `.csv`, `.xml`, ...):** سوئیچ فونت کد (Monospace)، تشخیص خودکار جهت متن و کنترل اندازه فونت.
- **پیوست فایل به کارها:** امکان اتصال PDF، Word و PowerPoint از بخش فایل‌ها به هر کار و باز کردن مستقیم آن‌ها از روی کارت کار.
- **بهبودهای پایداری و رفع باگ:**
  - رفع تداخل اسکرول عمودی با زوم در نمایشگر PDF.
  - رفع بازنویسی آخرین صفحه خوانده‌شده هنگام باز کردن مجدد PDF و PowerPoint.
  - رفع دابل‌تاگل احتمالی در تیک زدن سریع کارها و باگ نمایش آیکون حذف در سوایپ هنگام Undo.
  - به‌روزرسانی خودکار وضعیت مجوز اعلان و یادآوری دقیق بعد از برگشت از تنظیمات گوشی.
  - سازگاری کامل با فایل‌های پشتیبان JSON نسخه ۱.۵ و پارس امن XML در برابر فایل‌های ناقص.
  - گذراندن تست‌های واحد JVM برای تقویم جلالی، نرمال‌سازی جستجوی فارسی/عربی، افزودن سریع با تاریخ طبیعی، دسته‌بندی فایل‌ها، پشتیبان JSON و پارسرهای DOCX/PPTX.

---

## Version 1.6 — Built-in PDF, Word & PowerPoint Readers

- **Built-in offline PDF reader** (`PdfRenderer`): smooth vertical scrolling, pinch & double-tap zoom, jump-to-page, comfortable night reading mode, resume last-read page, share & open externally.
- **Built-in Word (`.docx`) reader**: headings, bold/italic/underline/strikethrough, colors, lists, scrollable tables, inline images with fullscreen zoom, per-paragraph RTL/LTR auto-direction, in-document search, font size controls, and copy all text.
- **Built-in PowerPoint (`.pptx`) reader**: horizontal slide pager, deck overview mode, speaker notes panel, slide backgrounds, images, tables, and resume last slide.
- **Built-in Text & Code viewer** with monospace toggle, auto RTL/LTR, and font sizing.
- **Attach library files to tasks** and open them directly from the expanded task card.
- Full bug-hunt & polish pass, backward-compatible with v1.5 JSON backups, and JVM unit tests covering core logic, Jalali math, JSON backups, DOCX, and PPTX parsing.
