# خادم Sham Play على Cloudflare — دليل النشر من الهاتف

الخادم يستخدم Cloudflare Worker + Durable Object مع SQLite مدمجة. لا تحتاج في هذه المرحلة إلى PostgreSQL أو D1 أو VPS. لعبة XO ضد الكمبيوتر تعمل محلياً على الهاتف، والخادم مخصص للحسابات والجلسات ولوحة الإدارة.

## تنبيه مهم لمستخدمي Termux

نسخة Wrangler الرسمية لا تدعم Android/Termux حالياً؛ توثيق Cloudflare يحدد أن Wrangler مدعوم على macOS وWindows وتوزيعات Linux التي توفر glibc، كما أن مكون `workerd` لا يملك حزمة Android/Bionic رسمية. لذلك **لا تنفذ `npm install` داخل `Workers` في Termux وتتوقع أن يعمل Wrangler**.

الطريقة التي أعددتها لك هي النشر عبر GitHub Actions: ترفع ملفات المشروع من Termux إلى مستودع GitHub خاص، ثم ينفذ GitHub عملية النشر على خادم Ubuntu مدعوم. بهذه الطريقة لا نثبت أدوات غير رسمية على هاتفك. (المرجع: توثيق Wrangler الرسمي ومتطلبات النظام، وتوثيق Cloudflare لنشر Workers من GitHub Actions).

## المرحلة 1: إنشاء حساب Cloudflare

1. افتح https://dash.cloudflare.com/ من المتصفح.
2. أنشئ حساباً مجانياً ببريدك وكلمة مرور قوية، ثم أكمل تأكيد البريد.
3. لا تشترِ نطاقاً ولا تضف موقعاً. سنستخدم العنوان المجاني `workers.dev`.
4. بعد الدخول، افتح قسم **Workers & Pages** وفعّل Workers عند ظهور شاشة التهيئة.
5. افتح **Workers & Pages** ثم **Account Details** وانسخ **Account ID** إلى ملاحظة خاصة. لا ترسله هنا.

## المرحلة 2: إنشاء API Token في Cloudflare

هذا الرمز يسمح لـ GitHub Actions بنشر Worker في حسابك. سنمنحه صلاحية Workers فقط:

1. من Cloudflare افتح صورة الحساب ثم **My Profile** ثم **API Tokens**.
2. اختر **Create Token** ثم **Custom token**.
3. سمّه `Sham Play GitHub Deploy`.
4. ضمن Permissions اختر **Account → Workers → Admin** (أو الدور المكافئ Workers Admin في واجهة حسابك).
5. ضمن Account Resources اختر حسابك فقط، ولا تختر All accounts.
6. أنشئ الرمز وانسخه فوراً إلى مكان آمن؛ لن يظهر كاملاً مرة أخرى.

سبب اختيار Admin هنا أن أول نشر سينشئ Worker جديداً واسم Durable Object. بعد إنشاء الخدمة يمكن تقليل صلاحية الرمز إلى Editor عند الحاجة. لا تعطِ الرمز لأي شخص ولا ترسله في المحادثة.

## المرحلة 3: إنشاء حساب GitHub ومستودع خاص

1. افتح https://github.com/ وأنشئ حساباً مجانياً إن لم يكن لديك حساب.
2. اضغط **New repository**.
3. اكتب الاسم `sham-play`.
4. اختر **Private**.
5. لا تضف README أو .gitignore أو License لأن المشروع يحتوي هذه الملفات بالفعل.
6. اضغط **Create repository** واترك صفحة المستودع مفتوحة.

## المرحلة 4: إضافة الأسرار إلى GitHub

من صفحة المستودع الخاص على GitHub:

1. افتح **Settings**.
2. من القائمة اختر **Secrets and variables → Actions**.
3. اختر **New repository secret** وأضف الأسرار التالية واحداً تلو الآخر:

| الاسم | القيمة |
|---|---|
| `CLOUDFLARE_API_TOKEN` | API Token الذي أنشأته في المرحلة 2 |
| `CLOUDFLARE_ACCOUNT_ID` | Account ID من المرحلة 1 |
| `ADMIN_BOOTSTRAP_KEY` | مفتاح جديد طويل ستولّده الآن |

لتوليد مفتاح المدير في Termux (ثبّت OpenSSL أولاً إن لم يكن موجوداً):

```bash
pkg install openssl -y
openssl rand -hex 32
```

انسخ الناتج مباشرة إلى Secret باسم `ADMIN_BOOTSTRAP_KEY`. لا تضع المفتاح في ملف داخل المشروع ولا ترسله لي. هذا المفتاح يستخدم لإنشاء حساب المدير الأول مرة واحدة فقط.


## المرحلة 5: تجهيز ملفات Sham Play ورفعها من Termux

نزّل ملف المشروع ZIP إلى مجلد Download. ثم افتح Termux ونفّذ:

```bash
pkg update -y
pkg install git unzip openssl -y
termux-setup-storage
mkdir -p ~/sham_play
unzip -o ~/storage/shared/Download/sham-play-cloudflare-v020.zip -d ~/sham_play
cd ~/sham_play/sham-play
```

جهّز مجلداً مستقلاً للعمل ثم ارفع الملفات إلى GitHub. استبدل `YOUR_GITHUB_USERNAME` باسم حسابك:

```bash
git init
git config user.name "Sham Play Developer"
git config user.email "YOUR_GITHUB_EMAIL"
git add .
git commit -m "Initial Sham Play source"
git branch -M main
git remote add origin https://github.com/YOUR_GITHUB_USERNAME/sham-play.git
git push -u origin main
```

استبدل البريد واسم المستخدم بالقيم الخاصة بك. عند طلب اسم المستخدم اكتب اسم GitHub. وعند طلب Password لا تكتب كلمة مرور GitHub؛ استخدم **Fine-grained Personal Access Token** الذي أنشأته من GitHub Settings → Developer settings → Personal access tokens، للمستودع `sham-play` فقط مع صلاحية **Contents: Read and write** و**Workflows: Read and write** لأننا نرفع ملف GitHub Actions. لا ترسل هذا الرمز هنا ولا تحفظه داخل ملفات المشروع.

## المرحلة 6: تشغيل النشر التلقائي

بعد إضافة الأسرار، افتح تبويب **Actions** في مستودع GitHub. يجب أن يظهر Workflow باسم **Deploy Sham Play Worker** من الملفات التي رفعتها. إذا لم يبدأ تلقائياً:

1. افتح Workflow.
2. اضغط **Run workflow**.
3. انتظر حتى تصبح جميع الخطوات خضراء.

سيشغّل GitHub Wrangler على Ubuntu، ثم ينشئ Worker وDurable Object SQLite وينشر الخادم. من Cloudflare افتح Workers & Pages وتأكد من ظهور `sham-play-api`.

## المرحلة 7: اختبار الخادم وإنشاء المدير

افتح رابط Worker الذي يظهر في Cloudflare، وغالباً يكون بصيغة:

```text
https://sham-play-api.YOUR-SUBDOMAIN.workers.dev
```

اختبر الصحة بإضافة `/health` إلى الرابط. يجب أن ترى استجابة JSON فيها `"ok":true`.

افتح لوحة الإدارة بإضافة `/admin`:

```text
https://sham-play-api.YOUR-SUBDOMAIN.workers.dev/admin
```

في شاشة الإدارة أدخل:
- اسم المدير: من 3 إلى 24 حرفاً إنجليزياً أو رقماً أو `_`.
- كلمة مرور قوية: 10 أحرف على الأقل.
- مفتاح Bootstrap: نفس القيمة التي خزنتها في GitHub Secret باسم `ADMIN_BOOTSTRAP_KEY`.

اضغط **Create first administrator**. إنشاء المدير الأول متاح مرة واحدة فقط. بعد نجاحه، استخدم اسم المدير وكلمة مروره لتسجيل الدخول مستقبلاً. لا تحتاج إلى مفتاح Bootstrap في تسجيلات الدخول العادية.

## المرحلة 8: ربط التطبيق بالخادم

1. افتح تطبيق Sham Play.
2. انزل إلى قسم **حساب Sham Play**.
3. في حقل **Server URL** ألصق عنوان Worker الأساسي بدون `/admin` أو `/health` أو `/api`.
4. أدخل اسم مستخدم وكلمة مرور واضغط «إنشاء حساب».
5. سجّل الخروج ثم الدخول لاختبار الجلسة.

اللعب ضد الكمبيوتر يعمل حتى لو لم تنشر الخادم أو لم تدخل عنوانه. الحسابات ولوحة الإدارة تتطلب الإنترنت والخادم.

## المرحلة 9: تحديث الخادم لاحقاً

أي تعديل في ملفات `Workers/` ارفعه إلى GitHub:

```bash
cd ~/sham_play/sham-play
git add .
git commit -m "Update Sham Play Worker"
git push
```

سيبدأ GitHub Actions النشر تلقائياً عند دفع تحديثات `Workers/` إلى فرع `main`.

## ما الذي يفعله الخادم حالياً؟

- إنشاء حساب باسم مستخدم وكلمة مرور.
- تسجيل الدخول والخروج بجلسة عشوائية محفوظة على الهاتف، مع حفظ بصمة الجلسة فقط في الخادم.
- تخزين كلمة المرور باستخدام PBKDF2-HMAC-SHA256 مع Salt عشوائي.
- تحديد محاولات تسجيل الدخول الخاطئة لكل عنوان IP واسم مستخدم.
- لوحة إدارة أولية لعرض المستخدمين والحظر وفك الحظر وإحصاء الحسابات.

## ما الذي لم يُنفذ بعد؟

هذه نسخة تأسيسية وليست النسخة النهائية. مباريات لاعب ضد لاعب، الغرف الخاصة، دعوات الأصدقاء، إعادة الاتصال، وإعادة المباراة عبر الإنترنت لم يتم تفعيلها بعد في الخادم. لم يتم تفعيل أي إيداع أو سحب أو محفظة أو USDT؛ وزر اللعب المدفوع معطّل عمداً.

لا تضع `ADMIN_BOOTSTRAP_KEY` أو Cloudflare API Token أو GitHub Token أو كلمات المرور في ملفات المشروع أو التطبيق. لا تشارك أي كلمة مرور أو رمز سري في المحادثة.

## إضافة محفظة USDT (Sham Play v0.3.0)

أضيفت طبقة إيداع أولية تعتمد على إدخال اللاعب TXID:

- الشبكة: TRON Mainnet، ورمز USDT TRC20 بالعقد الرسمي `TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t`.
- عنوان الاستقبال المشترك مضبوط في `wrangler.jsonc` على العنوان العام الذي زودنا به المستخدم: `TPG5RBoRoFN5rHZcR62WTfCkXesLf6rVzN`.
- السعر: 1 USDT = 1 Coin، مع حفظ الوحدات المصغرة (6 منازل عشرية) كأعداد صحيحة.
- اللاعب يرسل TXID فقط. الخادم يقرأ إيصال التنفيذ الصلب من TronGrid، ويتحقق من نجاح عقد TRC20 ومن سجل Transfer الصادر عن عقد USDT والموجه إلى عنوان الاستقبال.
- مفتاح TXID فريد عالمياً؛ أول مطالبة صحيحة تقيد الرصيد، والمحاولات اللاحقة ترفض. هذا يطابق اختيار المنتج، لكنه يعني أن أي مستخدم يعرف TXID عاماً يمكنه المطالبة به قبل صاحبه؛ واجهة التطبيق تصرح بهذه القاعدة.
- التحقق لا يعتمد على المبلغ الذي يكتبه اللاعب، ولا يثق بمعلومات التطبيق.
- لكل لاعب دفتر رصيد وسجل قيود، وتعرض لوحة الإدارة آخر 100 إيداع.

### إعداد TronGrid

1. أنشئ API Key في TronGrid مخصصاً لـ Mainnet.
2. في Cloudflare → Workers & Pages → `sham-play-api` → Settings → Variables and Secrets أضف Secret باسم `TRONGRID_API_KEY` والصق المفتاح.
3. لا تحفظ المفتاح في GitHub أو ملفات المشروع أو APK.

### تفعيل الإيداع الحقيقي

الإيداع معطّل افتراضياً في هذا الإصدار بواسطة `PAYMENTS_ENABLED: "false"` داخل `wrangler.jsonc`. لا ترسل أموالاً إلى عنوان التطبيق قبل الاختبار. بعد اختبار نسخة منشورة تجريبية، ومراجعة لوحة الإيداعات والرصيد، يمكن تغيير القيمة إلى `"true"` ثم رفع التحديث إلى GitHub لإعادة النشر.

### نقاط لم تنفذ بعد

- لا يوجد سحب ولا توقيع معاملات، ولا يجب وضع مفتاح محفظة خاص في Cloudflare Worker أو APK.
- لا توجد مطابقة مصدر المحفظة بهوية اللاعب؛ سياسة أول TXID مطالبة مقبولة حسب قرار صاحب التطبيق.
- رصيد Coins محفوظ حالياً في دفتر داخلي، لكنه غير مربوط بعد بمباريات مدفوعة أو خصم رسوم أو تسوية جوائز.
- لا تفعّل زر اللعب المدفوع قبل تنفيذ واختبار نظام السحب، دفتر قيود كامل، تسوية المباراة، وحماية التلاعب.

### الفحص المحلي

```bash
cd Workers
npm install
npm run check
npm test
```

اختبارات التحقق تستخدم إيصالات مصطنعة؛ لا تعتبرها اختباراً على أموال أو معاملات Mainnet فعلية.
