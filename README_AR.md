# Sham Play — الإصدار v0.6.3

يتضمن هذا الإصدار استمرار المباراة بواسطة الكمبيوتر السهل عند انتهاء مهلة اللاعب أو انتقاله إلى صفحة أخرى، وإعداد شحن USDT عبر شبكة TRON TRC20.

## ما الجديد في v0.6.3؟
- تحسين رسائل الشحن وألوان النجاح والخطأ، مع تمييز TXID غير الموجود عن المعاملة قيد التأكيد. راجع `RELEASE-v0.6.3-AR.md`.

## ما الجديد في v0.6.2؟

- لا تنتهي المباراة تلقائياً بعد 15 ثانية من عدم اللعب؛ ينفذ الكمبيوتر السهل حركة قانونية لذلك الدور.
- عند مغادرة صفحة المباراة، يتولى الكمبيوتر أدوار اللاعب حتى عودته أو انتهاء المباراة.
- يستمر الكمبيوتر تلقائياً عند انقطاع الاتصال.
- عنوان استقبال USDT مضبوط على عنوان TRON المقدم من مالك المشروع.
- GitHub Actions يتحقق من `TRONGRID_API_KEY` واتصال TronGrid؛ وعند أول فتح موثّق للمحفظة بعد النشر يحفظ الخادم حد بداية الإيداع مرة واحدة من آخر كتلة TRON مؤكدة + 1 في SQLite، ثم يحتفظ به عبر التحديثات اللاحقة.

راجع `RELEASE-v0.6.2-AR.md` و`LIVE-PAYMENTS-SETUP-AR.md` قبل النشر. لا تشارك المفتاح الخاص أو عبارة استرداد المحفظة.

## محتويات المشروع

- `Android/`: تطبيق Android WebView؛ الواجهة في `Android/app/src/main/assets/index.html`.
- `Workers/`: Cloudflare Worker + Durable Objects + SQLite للحسابات والمحفظة والمباريات.
- `.github/workflows/deploy-workers.yml`: نشر Worker تلقائياً من GitHub Actions.
- `Workers/README_AR.md`: إعداد Cloudflare وGitHub والدفع والاختبار.
- `RELEASE-v0.6.3-AR.md`: ملاحظات تحسين رسائل الشحن وخطوات التحديث.
- `RELEASE-v0.6.2-AR.md`: ملاحظات إعداد اللعب الآلي والشحن الحي.
- `build-termux.sh`: بناء APK من خلال Termux.

## الطاولات والمباريات

- طاولات Coins: دخول 2 → جائزة 3 ورسوم منصة 1؛ دخول 3 → جائزة 5 ورسوم 1؛ دخول 5 → جائزة 8 ورسوم 2.
- لا تخصم Coins إلا بعد مطابقة خصمين على الطاولة نفسها؛ الحجز والتسوية على الخادم.
- عند التعادل يُعاد الدخول للطرفين.
- إذا انتهت مهلة 15 ثانية، ينفذ الكمبيوتر السهل حركة واحدة للاعب بدلاً من خسارته تلقائياً. وإذا غادر صفحة المباراة أو انقطع الاتصال، يتولى الكمبيوتر كل أدواره حتى عودته أو نهاية المباراة.

## إعداد الشحن الحي

`Workers/wrangler.jsonc` مضبوط على `PAYMENTS_ENABLED=true` و`PAYMENTS_MODE=live` وعنوان الاستقبال الذي قدمه مالك المشروع. لكن الشحن لا يظهر جاهزاً إلا بعد إضافة `TRONGRID_API_KEY` إلى GitHub Actions Secrets ونجاح Workflow. عند أول فتح موثّق للمحفظة بعد النشر، يحفظ الخادم أول كتلة مقبولة من آخر كتلة TRON مؤكدة + 1 مرة واحدة في SQLite عند أول طلب محفظة موثّق. لا ترسل USDT حتى تنجح عملية النشر ويظهر العنوان داخل التطبيق.

- الشحن يقبل USDT على شبكة TRON TRC20 فقط، بنسبة 1 USDT = 1 Coin.
- أول حساب يقدم TXID صحيحاً غير مستخدم يحصل على الرصيد، وفق سياسة مالك المشروع.
- لا توجد وظيفة سحب؛ Coins رصيد داخل اللعبة.
- لا تضع مفتاح TronGrid أو المفتاح الخاص أو عبارة استرداد المحفظة في ملفات التطبيق أو Git أو المحادثة.

راجع `LIVE-PAYMENTS-SETUP-AR.md` لمعرفة إعداد سر TronGrid وخطوات اختبار إيداع صغير.

## بناء APK من Termux

متطلبات بيئة البناء المذكورة في ملف التسليم السابق: Java 17 وGradle 8.9 وAndroid SDK Platform 34. انقل ZIP إلى مجلد Download، ثم نفّذ:

```bash
mkdir -p ~/sham_play_android
unzip -o ~/storage/shared/Download/sham-play-v0.6.3-messages.zip -d ~/sham_play_android
cd ~/sham_play_android/sham-play
export ANDROID_HOME="$HOME/lib/android-sdk-9123335"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
bash build-termux.sh
cp output/Sham-Play-debug.apk ~/storage/shared/Download/Sham-Play-debug.apk
```

الناتج المتوقع:

```text
output/Sham-Play-debug.apk
```

هذا Debug APK للاختبار، وليس إصدار Release موقعاً للنشر التجاري. راجع `RELEASE-v0.6.2-AR.md` قبل تحديث مستودع Git الحالي حتى لا تفقد تعديلاتك المحلية.

## الاختبارات المنفذة على المصدر

- `node --test test/*.test.js` داخل `Workers/`: 22 اختباراً ناجحاً.
- `npm run check` داخل `Workers/`: فحص صياغة ملفات Worker نجح.
- تم فحص JavaScript المضمن في واجهة HTML منفصلاً باستخدام `node --check`.

تم تشغيل 21 اختبار مصدر بنجاح محلياً، كما نجح فحص صياغة ملفات Worker وJavaScript الواجهة. لم يتم نشر Worker إلى حساب Cloudflare الخاص بك أو بناء APK أو تجربة تحويل حقيقي في هذه البيئة؛ يجب إكمال هذه الخطوات بعد التحديث.
