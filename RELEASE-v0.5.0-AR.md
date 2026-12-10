# Sham Play v0.5.0 — دليل التحديث والاختبار

## ماذا أضيف؟
- مطابقة عامة للاعبين اثنين عبر الإنترنت باستخدام WebSocket وCloudflare Durable Objects.
- التحقق من الحساب في الخادم قبل دخول قائمة الانتظار.
- قرارات اللعب والحركات والفوز والمهلة تحسم في الخادم، لا في هاتف اللاعب.
- تبقى المباريات مجانية، ولا تستهلك Coins ولا تمنح جوائز.
- الدفع الحقيقي والإيداع والسحب ما زالت معطلة عمداً.

## رفع التحديث من Termux
نزّل `sham-play-cloudflare-v050-online.zip` إلى Download ثم نفّذ:

```bash
mkdir -p ~/sham_play_update
unzip -o ~/storage/shared/Download/sham-play-cloudflare-v050-online.zip -d ~/sham_play_update
cp -a ~/sham_play_update/sham-play/. ~/sham_play/sham-play/
cd ~/sham_play/sham-play
git status
git add .
git commit -m "Add free online Gomoku matchmaking"
git push origin main
```

إذا ظهرت رسالة `nothing to commit` فهذا يعني أن الملفات لم تتغير في مجلد المشروع؛ افحص مكان فك ZIP قبل المتابعة. إذا ظهر تعارض Git لا تستخدم `reset --hard` ولا تحذف الملفات، بل أرسل نص الخطأ.

## تأكيد نشر السيرفر
افتح GitHub Actions وانتظر نجاح Deploy Sham Play Worker. يجب أن يطبق النشر migration `v2` وينشئ `GameLobby` كـ SQLite-backed Durable Object. لا تنشئ namespace يدوياً ولا تحذف `AccountStore`.

## بناء APK
```bash
cd ~/sham_play/sham-play
export ANDROID_HOME="$HOME/lib/android-sdk-9123335"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
bash build-termux.sh
mkdir -p ~/storage/shared/Download/sham_play
cp output/Sham-Play-debug.apk ~/storage/shared/Download/sham_play/Sham-Play-v050-online.apk
```

ثبّت الملف الجديد على جهازين. إذا رفض Android التحديث بسبب اختلاف التوقيع، أزل النسخة السابقة بعد التأكد من أنك لا تحتاج بياناتها المحلية، ثم ثبّت APK الجديد.

## اختبار مباراة أونلاين
1. استخدم جهازين أو جلستين منفصلتين، وأنشئ حسابين مختلفين.
2. أدخل عنوان Worker نفسه في حقل Server URL على الجهازين، وسجّل الدخول.
3. من الجهاز الأول اضغط «العب أونلاين ضد لاعب» وانتظر.
4. من الجهاز الثاني اضغط الزر نفسه. يجب أن تتم المطابقة.
5. اختبر أن اللاعب الذي عليه الدور فقط يستطيع اللعب، وأن خمس علامات متصلة تنهي المباراة، وأن مهلة الدور 15 ثانية.
6. اختبر مغادرة لاعب أو قطع اتصاله: في هذه النسخة الأولية يحتسب ذلك انسحاباً. لا توجد استعادة للمباراة بعد الانقطاع.

## قيود يجب معرفتها
هذه نسخة أولية للعب أونلاين المجاني، وليست بعد بنية تنافسية عالية التوفر: قائمة الانتظار وحالة المباراة في ذاكرة Durable Object وقد تفقد عند إعادة تشغيل الكائن. يجب إضافة تخزين حالة دائم، وآلية استئناف، وحماية إساءة الاستخدام، ومراقبة واختبارات ضغط قبل التوسع التجاري.

لا توجد في هذا الإصدار دفعات USDT حقيقية أو سحب حقيقي أو مباريات مدفوعة. لا تغيّر إعدادات الدفع إلى live. لا ترسل مفتاح محفظة أو عبارة استرداد إلى GitHub أو Cloudflare Worker أو APK أو المحادثة.
