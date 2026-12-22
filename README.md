# Otium (Mobile & Desktop)

قارئ PDF أصيل، خفيف، وسريع — **100% أوفلاين وبدون أي تتبع**.

## التحميل المباشر (آخر الإصدارات الرسمية)

| المنصة | الإصدار | رابط التحميل المباشر |
| :--- | :--- | :--- |
| **Android (الهاتف)** | أحدث إصدار (`Latest`) | [تحميل APK لأندرويد](https://github.com/XRTM8/Otium-Mobile/releases/latest) |
| **Windows (الحاسب)** | `desktop-latest` | [تحميل Otium-Desktop-Setup.exe](https://github.com/XRTM8/Otium-Mobile/releases/download/desktop-latest/Otium-Desktop-Setup.exe) |
| **Web (المتصفح)** | نسخة الويب المستقلة | [فتح Otium Web](https://xrtm8.github.io/Otium/) |

> جميع إصدارات الهاتف والحاسب تدعم **التحديث التلقائي من داخل التطبيق** بدون حذف أو إعادة تنصيب.

---

## المزايا الرئيسية (Android `v3.11.2` | Desktop `v5.1.2`)
- **محرك قراءة PDF أصيل** مع كاش مقيد بالذاكرة (KB-bounded `LruCache`)، ريندر بالبلاطات (Tiled Rendering) للتكبير العالي على الهاتف والحاسب، وحفظ نسب أبعاد الصفحات مع توحيد `cropBox`، وتقليب عمودي أو أفقي (RTL/LTR).
- **بحث صرفي عربي فائق السرعة في Rust (`otium-core`):** يدعم البحث بالجذر للكلمة الواحدة والعبارات متعددة الكلمات وتجاهل التشكيل والتطويل مع نتائج تدريجية (Streaming Search) وفهرسة SQLite FTS على الهاتف.
- **تظليل النصوص والملاحظات والعلامات المرجعية في SQLite** مع تضمين التظليلات تلقائياً عند التصدير أو المشاركة (`DocumentExporter`) وتصدير Markdown مشترك عبر `:shared-core`.
- **دعم كامل للعربية والإنجليزية:** تبديل ديناميكي للغة واتجاه الواجهة (RTL/LTR) حسب لغة النظام أو اختيار المستخدم.
- **تنظيم المكتبة:** مجلدات مخصصة (`folder`)، فرز (الأحدث / أبجدي)، تحديد متعدد، دمج ملفات الـ PDF (`PdfMerger`)، واستيراد آمن للملفات الخارجية.
- **خصوصية كاملة:** بدون كاميرا، بدون خدمات Google، وبدون تحليلات أو تتبع.

## تطبيق الماسح الضوئي المستقل
تم فصل الماسح الضوئي في مستودع مستقل لتطبيق خفيف وسريع:
- **[Otium-Scanner](https://github.com/XRTM8/Otium-Scanner)**

---

## هيكلية المونوريبو (Monorepo: Mobile + Desktop)

يضم المستودع موديولات معزولة تماماً بحيث لا يدخل كود منصة في الأخرى:
- **`:app`**: تطبيق أندرويد الأصيل (Jetpack Compose + `PdfRenderer` + SQLite+FTS + `otium-bridge`).
- **`:desktop`**: تطبيق الحاسب لويندوز (Compose Desktop + PDFBox 3 + SQLite+FTS5 + التحديث الذاتي داخل التطبيق).
- **`:shared-design`**: حزمة التصميم المشتركة (ثيمات **Light / Cream / AMOLED**، الأشكال، والخطوط).
- **`:shared-core`**: منطق النطاق المشترك (KMP: مطابقة البحث العربي، دمج التقدم، سجل القفزات، تصدير Markdown).
- **`:shared-protocol`**: بروتوكول Otium Beam والتحقق الأمني ومحوّل JSON بدون تبعيات.
- **`crates/`**: مساحة عمل Rust (`otium-core` + `otium-bridge` لـ Android JNI وDesktop JNA).

### أوامر التشغيل وبناء نسخة الحاسب (Windows)
- تشغيل مباشر للتطوير:
  ```powershell
  .\gradlew.bat :desktop:run
  ```
- بناء ملف التثبيت الرسمي (`.exe`) القابل للترقية المباشرة:
  ```powershell
  .\gradlew.bat :desktop:packageExe
  ```
  يُخرج المثبّت في `desktop/build/compose/binaries/main/exe/`.
- لإصدار نسخة جديدة تتحدث تلقائياً داخل التطبيق: ارفع `desktopVersion` في `desktop/build.gradle.kts` ثم ادفع وسماً بصيغة `desktop-v1.0.1` ليقوم [release-desktop.yml](.github/workflows/release-desktop.yml) بنشر `.exe` و`latest-desktop.json`.

> راجع [ARCHITECTURE.md](ARCHITECTURE.md) لقواعد العزل الصارمة وثوابت التحديث الذاتي.
