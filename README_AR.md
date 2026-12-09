# Sham Play — مشروع XO ثنائي اللغة

هذه النسخة تعيد توجيه المشروع إلى لعبة XO باسم Sham Play، بواجهة عربية/إنجليزية. الوضع المجاني الحالي لاعب ضد كمبيوتر سهل، ويعمل محلياً على الهاتف دون إنترنت. مؤقت دور اللاعب 15 ثانية. لا توجد نقاط خبرة أو ترتيب أو Coins أو جوائز في هذا الوضع. زر اللعب المدفوع ظاهر لكنه معطّل.

## محتويات المشروع

- `Android/`: تطبيق Android WebView؛ الواجهة في `Android/app/src/main/assets/index.html`.
- `Workers/`: خادم Cloudflare Workers + Durable Objects + SQLite مدمجة.
- `.github/workflows/deploy-workers.yml`: نشر تلقائي إلى Cloudflare بعد رفع المصدر إلى GitHub.
- `Workers/README_AR.md`: دليل إنشاء حساب Cloudflare والنشر خطوة بخطوة من Termux.
- `build-termux.sh`: بناء APK من خلال Termux.

## 1. بناء تطبيق Android

البيئة عندك سبق أن ضُبطت على Java 17 وGradle 8.9 وAndroid SDK 34 في:

```bash
$HOME/lib/android-sdk-9123335
```

انقل ملف ZIP إلى مجلد Download، ثم نفّذ في Termux:

```bash
mkdir -p ~/sham_play_android
unzip -o ~/storage/shared/Download/sham-play-cloudflare-v020.zip -d ~/sham_play_android
cd ~/sham_play_android/sham-play

export ANDROID_HOME="$HOME/lib/android-sdk-9123335"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

bash build-termux.sh
```

إذا نجح البناء سيظهر APK في:

```text
output/Sham-Play-debug.apk
```

يمكنك نسخه إلى Download بهذا الأمر:

```bash
mkdir -p ~/storage/shared/Download/sham_play
cp -f output/Sham-Play-debug.apk ~/storage/shared/Download/sham_play/Sham-Play.apk
```

ملاحظة: أبقينا `applicationId` الحالي `com.example.xopvp` كي يتمكن Android غالباً من تحديث النسخة التجريبية السابقة فوقها دون تغيير هوية الحزمة. يمكننا تغيير Package ID لاحقاً إلى اسم احترافي، لكن ذلك قد يتطلب إزالة التطبيق القديم قبل تثبيت النسخة الجديدة.

## 2. تشغيل خادم Cloudflare

اللعب ضد الكمبيوتر لا يحتاج إلى خادم. الخادم الحالي مسؤول عن الحسابات والجلسات ولوحة الإدارة فقط. لا تحتاج في هذه المرحلة إلى PostgreSQL أو D1 أو VPS. بيانات الحسابات تحفظ في SQLite داخل Durable Object.

ملاحظة: Wrangler الرسمي لا يدعم Android/Termux؛ لذلك لا تحاول تثبيته أو تشغيله مباشرة على الهاتف. أعددنا النشر عبر GitHub Actions، حيث ينفذ GitHub عملية النشر على خادم Ubuntu مدعوم. افتح `Workers/README_AR.md` واتبع الخطوات بالترتيب. الدليل يتضمن:

1. إنشاء حساب Cloudflare مجاني واستخراج Account ID.
2. إنشاء Cloudflare API Token وحفظه في GitHub Secrets.
3. إنشاء مستودع GitHub خاص وإضافة أسرار النشر.
4. رفع المشروع من Termux باستخدام Git.
5. نشر Worker وDurable Object تلقائياً من GitHub Actions.
6. إنشاء أول حساب مدير من `/admin`.
7. اختبار الخادم وربطه بالتطبيق.

## 3. الوظائف الموجودة

- اختيار اللغة بين العربية والإنجليزية.
- اللعب المحلي ضد الكمبيوتر بمستوى سهل.
- مهلة 15 ثانية لكل دور للاعب.
- إعادة المباراة والعودة للرئيسية.
- تسجيل وإنشاء حساب باسم مستخدم وكلمة مرور عبر Cloudflare Worker.
- جلسة دخول باستخدام رمز عشوائي، وتخزين بصمة الرمز في الخادم.
- لوحة إدارة أولية: إنشاء أول مدير، عرض إحصاءات الحسابات، عرض المستخدمين، الحظر وفك الحظر.
- زر اللعب المدفوع معطّل.

## 4. ما لم يتم تفعيله بعد

هذه النسخة ليست النسخة الكاملة النهائية. لم تُفعّل بعد مباريات لاعب ضد لاعب أو الغرف الخاصة أو دعوات الأصدقاء أو إعادة الاتصال بالمباراة، ولم يتم ربط أي وسيلة دفع أو محفظة أو USDT. ستُنفذ هذه الخصائص في مراحل لاحقة بعد اختبار حسابات Cloudflare والخادم الأساسي.

لوحة الإدارة الحالية لإدارة الحسابات فقط؛ لا تدير الأرصدة أو المعاملات المالية. لا تُدخل مفاتيح محفظة أو عبارات استرداد في التطبيق أو في Worker.

## 5. حدود الاختبار

تم فحص صياغة JavaScript للواجهة وملفات Worker محلياً باستخدام `node --check`. لم يتم نشر Worker إلى حساب Cloudflare خاص بك، ولم يتم بناء APK في بيئة الإنشاء هذه، لذلك يجب تنفيذ أوامر Termux واختبار النشر عندك. أرسل سجل الخطأ عند ظهور أي مشكلة وسنعالجها على أساس مخرجاتها الفعلية.
