# أساس Sham Play الأصلي لنظام Android

## الهدف
نقل تطبيق Sham Play تدريجيًا إلى واجهة Android أصلية باستخدام Kotlin وJetpack Compose، مع الحفاظ على Cloudflare Worker ومخزن الحسابات الحاليين.

## ما أُضيف في 0.7.0
- هيكل واجهة Compose أصلي وثيم كحلي/ذهبي/أخضر.
- شاشة رئيسية ومركز ألعاب وتصفح سفلي أصلي.
- لعبة خمسة متتالية محلية أصلية على لوحة 15×15، مع خمسة متصلة وفوز/تعادل وخصم كمبيوتر بسيط.
- تسجيل الدخول وإنشاء الحساب عبر Cloudflare من واجهة Compose.
- تخزين رمز الجلسة مشفرًا باستخدام Android Keystore، وتمرير الجلسة إلى WebView الخاص بالمباريات القديمة عند الحاجة.
- شاشة محفظة Compose تعرض الرصيد، وعنوان Binance للإيداع عبر USDT TRC20، والتحقق من TXID، وتقديم طلبات السحب ومتابعتها.
- شاشة الشطرنج ظاهرة في مركز الألعاب كميزة مخطط لها فقط؛ محرك الشطرنج والمطابقة لم يُنفذا بعد.
- مباريات XO الأونلاين والمدفوعة ما زالت تستخدم WebView مؤقتًا حتى نقل اتصال WebSocket وتسوية Coins إلى طبقة Android الأصلية.

## البنية المستهدفة
- ui: مكونات التصميم والتنقل والثيم.
- feature/home: الصفحة الرئيسية.
- feature/games: كتالوج الألعاب واختيار نمط المباراة.
- feature/auth: تسجيل الدخول والحساب.
- feature/wallet: الرصيد والإيداع والسحب.
- feature/xo: محرك وقواعد خمسة متتالية.
- feature/chess: محرك الشطرنج ومبارياته.
- data/remote: عميل Cloudflare API.
- domain: نماذج وحالات الاستخدام المستقلة عن الواجهة.

## ملاحظة انتقالية
ملف Android/app/src/main/assets/index.html محفوظ كما هو. تستخدمه شاشات اللعب والمحفظة والحساب مؤقتًا عبر WebView، حتى يتم نقل كل وظيفة إلى Kotlin واختبارها بشكل منفصل. لا يعني ظهور الشطرنج في الكتالوج أن قواعده أو المطابقة قد نُفذت بعد.

## متطلبات SDK
الواجهة الأصلية تستخدم AndroidX Activity وCore اللتين تتطلبان Android SDK Platform 35. أبقينا targetSdk على 34 حاليًا لتجنب تغيير سلوك النظام وقت التشغيل.
ثبّت الحزم التالية داخل Termux:
```bash
sdkmanager "platforms;android-35" "build-tools;35.0.0"
```

## البناء في Termux
بعد دمج الفرع في main:
```bash
git pull --ff-only origin main
export ANDROID_HOME="$HOME/lib/android-sdk-9123335"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
bash build-termux.sh
```
