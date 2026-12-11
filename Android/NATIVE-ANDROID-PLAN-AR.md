# أساس Sham Play الأصلي لنظام Android

## الهدف
نقل تطبيق Sham Play تدريجيًا إلى واجهة Android أصلية باستخدام Kotlin وJetpack Compose، مع الحفاظ على Cloudflare Worker ومخزن الحسابات الحاليين.

## ما أُضيف في 0.7.0
- هيكل واجهة Compose أصلي.
- شاشة رئيسية ومركز ألعاب وتصفح سفلي أصلي.
- بطاقة لعبة خمسة متتالية ومركز خيارات اللعب.
- ربط مؤقت بواجهة WebView الحالية للعبة والمحفظة والحساب، لتجنب فقدان وظائف الإصدار السابق أثناء النقل.
- الشطرنج ظاهر كعنوان قادم، وليس كميزة مكتملة.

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
