# Sham Play v0.6.3 — رسائل شحن أوضح

## التعديلات
- استبدال تحذير TXID بالنص: «بعد تحويل USDT لا تشارك رقم المعاملة TXID مع لاعب آخر».
- تمييز أخطاء الشحن باللون الأحمر ورسائل النجاح باللون الأخضر وحالة التحقق بلون محايد.
- فصل TXID غير الموجود عن المعاملة الموجودة التي لم تصل بعد إلى التأكيد النهائي.
- توضيح أسباب الرفض: TXID غير صالح، معاملة غير موجودة، غير مؤكدة، مكررة، فاشلة، أو لا تتضمن تحويل USDT إلى محفظة الاستقبال.
- إضافة اختبار يثبت التفريق بين TXID غير موجود ومعاملة معلقة بانتظار التأكيد.
- رفع إصدار Android إلى `versionCode=9` و`versionName=0.6.3`.

## التحديث من Termux

```bash
cd ~/sham_play/sham-play
mkdir -p ~/sham_play_update
unzip -o ~/storage/shared/Download/sham-play-v0.6.3-messages.zip -d ~/sham_play_update
cp -a ~/sham_play_update/sham-play/. ~/sham_play/sham-play/
git add .
git commit -m "Clarify USDT deposit messages and status colors"
git push origin main
```

بعد نجاح GitHub Actions، ابنِ APK بالأمر `bash build-termux.sh` بعد ضبط `ANDROID_HOME` و`ANDROID_SDK_ROOT` كما في تعليمات المشروع.
