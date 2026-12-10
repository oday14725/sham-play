# Sham Play v0.6.0 — ملاحظات الإصدار

## التغييرات

- إضافة طاولات لعب Coins بقيم الخادم الثابتة: (2 دخول، 3 جائزة، 1 رسوم منصة)، (3 دخول، 5 جائزة، 1 رسوم منصة)، (5 دخول، 8 جائزة، 2 رسوم منصة).
- حجز رصيد الطرفين عند اكتمال المطابقة فقط، والتحقق من كفاية الرصيد على الخادم.
- التسوية تتم على الخادم: الجائزة إلى الفائز، ورسوم المنصة إلى محفظة المنصة الداخلية؛ التعادل يعيد الدخول للطرفين.
- إضافة سجل استرداد لمباريات Coins في Durable Object. عند إعادة تشغيل غرفة اللعب، تُعاد أي مبالغ كانت محجوزة ولم تستطع الجلسة مواصلة اللعب.
- إضافة واجهة إيداع USDT TRC20 عبر TXID. الخادم يتحقق من المستلم والعقد والمبلغ ونجاح التأكيد النهائي، ويرفض TXID المستعمل سابقاً.
- لا يشترط تطابق مرسل USDT مع اللاعب الذي يطلب Coins. أول حساب يقدّم TXID صحيحاً وغير مستخدم يحصل على الرصيد.
- إيقاف جميع واجهات ومسارات السحب. Coins للاستخدام داخل اللعبة فقط.
- تحديث رقم التطبيق إلى `versionCode=6` و`versionName=0.6.0`.

## إعدادات التشغيل الافتراضية

في `Workers/wrangler.jsonc` تظل القيم:

```jsonc
"PAYMENTS_ENABLED": "false",
"PAYMENTS_MODE": "test",
"PAID_MATCHES_ENABLED": "false",
"TRON_RECEIVE_ADDRESS": ""
```

الإيداع الحقيقي والطاولات مغلقان افتراضياً. للاختبار دون أموال حقيقية، يمكن تفعيل `PAID_MATCHES_ENABLED=true` مع إبقاء `PAYMENTS_MODE=test` و`PAYMENTS_ENABLED=false`، ثم استخدام رصيد الاختبار على حسابين مختلفين.

## ملاحظة TXID والعنوان المشترك

رقم المعاملة TXID معلومة عامة على شبكة TRON. قاعدة أول مطالبة صحيحة تعني أن من يعثر على TXID غير مستخدم قد يطالب به قبل اللاعب الأصلي، حتى لو لم يعرف كلمة مروره. منع التكرار يضمن عدم إضافة المعاملة مرتين، لكنه لا يضمن هوية المطالب. هذا السلوك مقصود حسب سياسة المشغل ويجب إظهاره للاعبين بوضوح.

## تحديث نسخة Git الحالية بأمان من Termux

لا تستبدل مجلد Git ولا تحذف `.git`. ابدأ بفحص الحالة:

```bash
cd ~/sham_play/sham-play
git status --short
git branch --show-current
git log -1 --oneline
```

إذا ظهرت تعديلات محلية مهمة، احفظها أو أنشئ نسخة احتياطية قبل نسخ الإصدار الجديد. بعد تنزيل `sham-play-coins-v060.zip` إلى Download:

```bash
mkdir -p ~/sham_play_update
unzip -o ~/storage/shared/Download/sham-play-coins-v060.zip -d ~/sham_play_update
cp -a ~/sham_play_update/sham-play/. ~/sham_play/sham-play/
cd ~/sham_play/sham-play
git status --short
```

راجع التغييرات ثم:

```bash
git add .
git commit -m "Add Coin tables and USDT deposit verification"
git push origin main
```

لا تستخدم `git reset --hard` أو `git clean -fd` أو `git push --force`.

## النشر والبناء

- راقب GitHub Actions؛ لم يتم نشر هذه الحزمة إلى حسابك من بيئة الإنشاء.
- بعد نجاح النشر اختبر عنوان Worker مع `/health`.
- لبناء Debug APK من Termux:

```bash
cd ~/sham_play/sham-play
export ANDROID_HOME="$HOME/lib/android-sdk-9123335"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
bash build-termux.sh
```

الناتج `output/Sham-Play-debug.apk`. هذه الحزمة Debug وليست Release موقعة.

## ما تم اختباره محلياً

- 15/15 اختبار Node نجحت: قواعد اللعبة، جداول Coins، وفحوص مدقق TRON.
- `npm run check` نجح لملفات Worker.
- JavaScript المضمن في واجهة التطبيق تم فحصه منفصلاً.

لم يتم اختبار نشر Cloudflare أو بناء APK أو تشغيل مباراة فعلية بين جهازين في هذه البيئة. يجب استكمال ذلك بعد رفع التغييرات.
