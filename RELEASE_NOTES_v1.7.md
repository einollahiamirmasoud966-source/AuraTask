> [!IMPORTANT]
> **نکته نصب نسخه ۱.۷ روی نسخه ۱.۶:**  
> تا زمانی که کلید امضای ثابت (`KEYSTORE_*`) در GitHub Secrets ست نشده باشد، هر بیلد GitHub Actions امضای موقت جدیدی می‌سازد و برای ارتقا باید: **خروجی JSON ← حذف نسخه قبلی ← نصب `auratask-v1.7-debug.apk` ← بازیابی JSON** انجام شود.  
> پس از تنظیم کلید ثابت، همه آپدیت‌های بعدی (`1.8` و بعدتر) مستقیم و بدون حذف نصب می‌شوند.

## نسخه ۱.۷ — بخش «انجام‌شده» زیر صفحه اصلی

- **نمایش مستقیم کارهای انجام‌شده زیر کارهای انجام‌نشده:** در صفحه‌های **امروز**، **صندوق ورودی** و داخل هر **پروژه**، یک خط جداکننده و تیتر **«انجام‌شده»** (همراه با شمارنده سبز) اضافه شد که کارهای تیک‌خورده همان بخش را دقیقاً زیر کارهای باز نمایش می‌دهد.
- **طراحی شفاف و بدون محو شدن:** کارهای انجام‌شده مثل قبل **خط‌خورده** هستند اما دیگر محو (`alpha`) نمی‌شوند و کاملاً خوانا و شفاف نمایش داده می‌شوند.
- **دایره تیک‌خورده سبز در سمت راست + بازگشت با یک کلیک:** با یک ضربه روی دایره سبزِ تیک‌خورده، کار فوراً به حالت انجام‌نشده برمی‌گردد (سوایپ برگشت هم آیکون بازگرداندن نشان می‌دهد).
- **بایگانی کامل در «بیشتر ← انجام‌شده»:** همچنان تاریخچه روزهای قبل (امروز، دیروز، قبل‌تر) را با همین ظاهر جدید و بدون محو شدن نگه می‌دارد.
- شامل تمام امکانات نسخه ۱.۶: نمایشگرهای داخلی **PDF**، **Word (.docx)**، **PowerPoint (.pptx)** و **متن/کد**.

---

## Version 1.7 — Inline Completed Section

- Added a **Completed** section with a divider and Emerald count badge directly beneath active tasks on **Today**, **Inbox**, and **Project** screens.
- Completed tasks remain **struck through** but are now **fully crisp (no fading)** with a **checked Emerald circle on the start edge** (right side in RTL).
- **One tap** on the checked circle immediately restores a task to uncompleted.
- The **Completed** archive under **More** keeps the full day-grouped history with the same crisp, non-faded design.
- Includes all v1.6 built-in **PDF, Word (`.docx`), PowerPoint (`.pptx`), and Text/Code** readers.
