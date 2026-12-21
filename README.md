# Live Manager — قاعدة البيانات (المرحلة الأولى)

## الملفات
- `src/database/schema.sql`: مخطط SQLite الأساسي.
- `tests/test_schema.py`: اختبارات تحقق تُشغّل على الكمبيوتر باستخدام Python، وليست جزءًا من تطبيق Android.

## رفع الملفات إلى GitHub
ارفع `src/database/schema.sql` إلى المسار نفسه داخل المستودع.
ارفع `tests/test_schema.py` إلى `tests/test_schema.py` إذا أردت حفظ اختبار التحقق أيضًا.

## تنبيه تكاملي
هذا المخطط قاعدة SQLite أولية. ربطه بتطبيق Android (مثل Room أو SQLiteOpenHelper) يحتاج معرفة بنية التطبيق ولغته وملفات إعداد البناء؛ لا تضع ملف الاختبار Python داخل تطبيق Android.
