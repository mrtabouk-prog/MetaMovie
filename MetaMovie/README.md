# متامووی

## ساخت APK
1. در گیت‌هاب یک مخزن خصوصی بسازید.
2. محتوای همین پوشه (همراه پوشه‌ی مخفی `.github`) را در ریشه‌ی مخزن قرار دهید.
3. تب Actions ← Build APK ← پس از سبز شدن، فایل MetaMovie-apk را دانلود کنید.

اگر `.github` آپلود نشد: Add file ← Create new file، نام `.github/workflows/build.yml` و متن آن را بچسبانید.

## تنظیمات
آدرس API و شناسه‌ی ref در `app/build.gradle.kts` هستند.
