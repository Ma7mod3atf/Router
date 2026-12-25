# راوتر لينك (RouterLink)

تطبيق أندرويد لإدارة راوترات الإنترنت في مصر (**WE / Vodafone / Orange / e&**) متوافق مع أجهزة **ZTE H188A (V2.0.1EG1T14_TE)** و**H168N** و**H108N** و**Huawei DG8045 / HG630 V2 / HG633 / DN8245V / HG531** و**TP-Link / D-Link**، مع **فاحص البطء الذكي (طبيب الراوتر)** وتحليل زحام قنوات الواي فاي.

---

## تحميل ملف APK مباشرة من GitHub (بدون Android Studio)

المشروع يحتوي على **GitHub Actions** جاهز يبني ملف `RouterLink.apk` تلقائياً مع كل تحديث على GitHub:

1. افتح صفحة المستودع على GitHub ثم ادخل إلى تبويب **Actions**.
2. اختر **Build Android APK** ← ثم آخر تشغيل ناجح (علامة صح خضراء ✅).
   *(ويمكنك الضغط يدوياً على **Run workflow** في أي وقت لإنشاء **Release** برابط تحميل مباشر للـ APK).*
3. من قسم **Artifacts** بالأسفل، اضغط على **RouterLink-APK** لتحميل الملف المضغوط، فك الضغط وثبّت **`RouterLink.apk`** مباشرة على موبايلك.

> **تحديثات مستقبلية بنفس التوقيع:** ملف البناء يفك `debug.keystore.base64` تلقائياً ليبقى توقيع التطبيق ثابتاً فتُثبَّت التحديثات فوق النسخة السابقة بدون مسح بياناتك.

---

## البناء محلياً بأمر واحد (اختياري)

لو لديك JDK 17 وAndroid SDK:

```bash
chmod +x gradlew
./gradlew :app:assembleDebug
```

ستجد ملف الـ APK الجاهز في:
`app/build/outputs/apk/debug/app-debug.apk`
