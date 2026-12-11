# Sham Play v0.6.4 — هوية بصرية زرقاء وموفية

## تحديثات الواجهة
- اعتماد هوية بصرية جديدة بالأزرق الملكي والموف والتركواز.
- إضافة صورة رئيسية أصلية للعبة XO بتأثير ثلاثي الأبعاد داخل الشاشة الرئيسية.
- إعادة تصميم بطاقات اللعب المجاني والأونلاين وطاولات Coins.
- تحديث شريط التنقل السفلي والبطاقات والأزرار والمحفظة وصفحة الحساب.
- تحسين رقعة 15×15 بخلايا زجاجية متباينة، مع تمييز X بالأزرق السماوي وO بالموف.
- تحسين التباين والحدود وأحجام اللمس على الشاشات الصغيرة.
- الحفاظ على معرّفات الأزرار والصفحات وربط الخادم ومنطق اللعب والشحن دون تغيير وظيفي مقصود.
- رفع إصدار Android إلى `versionCode=10` و`versionName=0.6.4`.

## التحديث من Termux

```bash
cd ~/sham_play/sham-play
git branch backup-before-v064
mkdir -p ~/sham_play_update
unzip -o ~/storage/shared/Download/sham-play-v0.6.4-ui.zip -d ~/sham_play_update
cp -a ~/sham_play_update/sham-play/. ~/sham_play/sham-play/
cd ~/sham_play/sham-play
git add .
git commit -m "Refresh Sham Play UI with blue violet game identity"
git push origin main
```

بعد نجاح GitHub Actions، ابنِ APK بالأمر `bash build-termux.sh` بعد ضبط `ANDROID_HOME` و`ANDROID_SDK_ROOT`.
