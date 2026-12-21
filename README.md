# Live Manager — أساس تطبيق Android

## ما أُنشئ
- `src/database/schema.sql`: مخطط SQLite المعتمد، ويُضمّن تلقائيًا داخل التطبيق كأصل `schema.sql`.
- `app/`: تطبيق Android أولي بلغة Kotlin يفتح قاعدة البيانات المحلية.
- `tests/test_schema.py`: اختبارات Python للمخطط فقط؛ لا تدخل في تطبيق Android.
- `.github/workflows/android-build.yml`: يبني APK تجريبيًا عند الدفع إلى `main` أو يدويًا من تبويب Actions.

## بناء APK
بعد رفع الملفات وتشغيل workflow بنجاح، افتح GitHub → Actions → Android build، ثم نزّل artifact باسم `live-manager-debug-apk`. هذا APK تجريبي للتثبيت والاختبار، وليس إصدارًا للنشر على Google Play.

## تنبيه
لم يُختبر بناء Android محليًا في بيئة Hermes لعدم توفر Java وGradle وAndroid SDK. يجب أن ينجح GitHub Actions قبل اعتبار APK جاهزًا.
