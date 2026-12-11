# Sham Play — الإصدار v0.6.1

تطبيق Android ثنائي اللغة (العربية والإنجليزية) للعبة خمسة متتالية Gomoku على لوحة 15×15. يتضمن هذا الإصدار اللعب ضد الكمبيوتر، والمطابقة العامة عبر الإنترنت، ومحفظة Coins داخل اللعبة، وثلاث طاولات مباريات برسوم Coins. أضيف مسار تحقق إيداع USDT TRC20 على الخادم، لكنه **مغلق افتراضياً** ولا يقبل أموالاً حتى تهيئة المشغل وتفعيل الإعدادات صراحةً.

## محتويات المشروع

- `Android/`: تطبيق Android WebView؛ الواجهة في `Android/app/src/main/assets/index.html`.
- `Workers/`: Cloudflare Worker + Durable Objects + SQLite للحسابات والمحفظة والمباريات.
- `.github/workflows/deploy-workers.yml`: نشر Worker تلقائياً من GitHub Actions.
- `Workers/README_AR.md`: إعداد Cloudflare وGitHub والدفع والاختبار.
- `RELEASE-v0.6.1-AR.md`: ملاحظات هذا الإصدار وخطوات تحديث النسخة المحلية.
- `build-termux.sh`: بناء APK من خلال Termux.

## ما الجديد في v0.6.1؟

- ثلاث طاولات Coins: دخول 2 → جائزة 3 ورسوم منصة 1؛ دخول 3 → جائزة 5 ورسوم 1؛ دخول 5 → جائزة 8 ورسوم 2.
- لا تخصم Coins إلا بعد مطابقة خصمين على الطاولة نفسها. الحجز والتسوية على الخادم، وليس من واجهة الهاتف.
- عند الفوز تُضاف الجائزة إلى حساب الفائز، وتُضاف رسوم المنصة إلى رصيد المنصة الداخلي. عند التعادل يُعاد الدخول للاعبين.
- الانسحاب أو قطع الاتصال أو انتهاء المهلة ينهي المباراة لصالح الخصم في النسخة الحالية.
- الإيداع المصمم هو USDT على شبكة TRON TRC20 بسعر 1 USDT = 1 Coin. عنوان محفظة واحد مشترك، ولا يشترط تطابق مرسل التحويل مع حساب اللاعب؛ أول حساب يقدّم TXID صالحاً وغير مستخدم يحصل على الرصيد.
- التحقق من المعاملة وإضافة Coins يحدثان على الخادم. يُمنع استعمال TXID نفسه أكثر من مرة، وتُرفض التحويلات التي تقع قبل كتلة بدء الإيداعات المحددة من المشغل.
- لا يوجد سحب أو تحويل Coins إلى أموال حقيقية. Coins مخصصة للاستخدام داخل اللعبة.

## إعدادات الأمان الافتراضية

في `Workers/wrangler.jsonc`:

```jsonc
"PAYMENTS_ENABLED": "false",
"PAYMENTS_MODE": "test",
"PAID_MATCHES_ENABLED": "true",
"TRON_RECEIVE_ADDRESS": "",
"TRON_MIN_DEPOSIT_BLOCK": "0"
```

في هذه الحزمة طاولات Coins مفعّلة (`PAID_MATCHES_ENABLED=true`) للاختبار برصيد تجريبي. الإيداع الحقيقي ما زال مغلقاً (`PAYMENTS_ENABLED=false` و`PAYMENTS_MODE=test`) وعنوان الاستقبال فارغ وحد بدء الإيداعات مضبوط على 0؛ لذلك لا ترسل USDT الآن. لتفعيل الشحن الحقيقي لاحقاً، ستحتاج عنوان استقبال USDT على TRON TRC20 ومفتاح TronGrid محفوظاً في GitHub Actions Secrets. لا تضع مفتاح TronGrid أو المفتاح الخاص أو عبارة الاسترداد في ملفات التطبيق أو Git. راجع متطلبات بلد التشغيل قبل قبول أموال حقيقية.

**مهم:** TXID معلومة عامة على البلوكشين. مع المحفظة المشتركة وقاعدة «أول مطالبة صحيحة تفوز»، قد يطالب حساب آخر بالتحويل إذا حصل على TXID قبل صاحبه، حتى من دون معرفة كلمة مرور صاحب الحساب. هذا السلوك يطابق اختيار المشغل، لكنه يحمل مخاطرة واضحة.

## بناء APK من Termux

متطلبات بيئة البناء المذكورة في ملف التسليم السابق: Java 17 وGradle 8.9 وAndroid SDK Platform 34. انقل ZIP إلى مجلد Download، ثم نفّذ:

```bash
mkdir -p ~/sham_play_android
unzip -o ~/storage/shared/Download/sham-play-v0.6.1-secure.zip -d ~/sham_play_android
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

هذا Debug APK للاختبار، وليس إصدار Release موقعاً للنشر التجاري. راجع `RELEASE-v0.6.1-AR.md` قبل تحديث مستودع Git الحالي حتى لا تفقد تعديلاتك المحلية.

## الاختبارات المنفذة على المصدر

- `npm test` داخل `Workers/`: 15 اختباراً نجح.
- `npm run check` داخل `Workers/`: فحص صياغة ملفات Worker نجح.
- تم فحص JavaScript المضمن في واجهة HTML منفصلاً.

هذه اختبارات مصدر محلية فقط؛ لم يتم نشر Worker إلى حساب Cloudflare الخاص بك، ولم يتم بناء APK أو اختبار مباراة على جهازين في هذه البيئة. يجب إجراء هذه الاختبارات بعد التحديث.
