# التوثيق الرسمي للإصدار — تطبيق «وَصل — Wasl» (v1.0.0)

هذا الملف يوثّق البنية التقنية، المنظومة الأمنية، إعدادات توقيع الإصدار (**Release Signing**)، وخطوات إصدار نسخة **Release** الرسمية (`APK` / `AAB`) لتطبيق **وَصل (Wasl)**.

---

## 1. بطاقة تعريف الإصدار (Release Metadata)

| البند | القيمة |
|---|---|
| **اسم التطبيق** | وَصل (`Wasl`) |
| **معرّف الحزمة (`applicationId`)** | `com.example.webrtccall` *(يُفضّل تغييره لدومينك الخاص قبل النشر على Google Play مثل `com.wasl.messenger`)* |
| **رقم الإصدار (`versionName` / `versionCode`)** | `1.0.0` / `1` |
| **أدنى إصدار أندرويد (`minSdk`)** | Android 8.0 (API 26) |
| **الإصدار المستهدف (`targetSdk` / `compileSdk`)** | Android 15 (API 35) |
| **لغة وتقنية البناء** | Kotlin 2.0.21 + Jetpack Compose + WebRTC (`stream-webrtc-android:1.3.8`) + Socket.IO 2.1.1 |
| **رابط خادم الإشارات المثبّت (`SIGNALING_URL`)** | `https://webrtc-signaling-server-s16f.onrender.com` |
| **التعتيم وتقليص الحجم (`R8 / ProGuard`)** | مفعّل (`isMinifyEnabled = true`, `isShrinkResources = true`) |

---

## 2. الهيكل المعماري والمكونات الرئيسية

```text
android-app/
├── wasl-release.jks                       # مفتاح التوقيع الرسمي للإصدار (محمي ومستبعد من Git)
├── keystore.properties                    # إعدادات التوقيع المحلية (مستبعدة من Git)
├── RELEASE_DOCUMENTATION.md               # هذا الملف (التوثيق الرسمي للإصدار)
└── app/
    ├── build.gradle.kts                   # إعدادات البناء والتوقيع وR8 وSIGNALING_URL
    ├── proguard-rules.pro                 # قواعد حفظ WebRTC وSocket.IO وFirebase وحذف السجلات
    └── src/main/
        ├── AndroidManifest.xml            # الصلاحيات، PiP، خدمات الخلفية، منع Cleartext
        ├── res/xml/network_security_config.xml # فرض HTTPS/TLS فقط
        └── java/com/example/webrtccall/
            ├── security/
            │   ├── DeviceCryptoManager.kt # تشفير E2EE V2 (ECDH P-256 + HKDF + AES-256-GCM) + AndroidKeyStore + PBKDF2 PIN
            │   └── CallSecurity.kt        # استخراج بصمات DTLS-SRTP وتوليد رمز الأمان SAS + AES-256-GCM لدردشة المكالمة
            ├── data/
            │   ├── CallStorage.kt         # تخزين الجلسة، الرسائل (Write-Through Cache)، السجل، جهات الاتصال، الخصوصية
            │   └── EncryptedMediaStore.kt # حفظ الصور والصوتيات كملفات مشفّرة بـ AndroidKeyStore داخل filesDir
            ├── media/
            │   ├── ImageMediaHelper.kt    # ضغط WebP + LruCache (16MB) لمنع تقطيع التمرير
            │   └── VoiceNoteManager.kt    # تسجيل وتشغيل الرسائل الصوتية المشفّرة (AAC/M4A)
            ├── signaling/
            │   └── SignalingClient.kt     # Socket.IO + ping-health + E2EE Chat + Rooms/Polls + Contacts Presence
            ├── webrtc/
            │   └── WebRtcClient.kt        # WebRTC HD + DataChannel + getStats + ICE Restart + Screen Sharing + Bluetooth
            ├── service/
            │   ├── AppConnectionManager.kt       # إدارة الاتصال الشاملة + مراقبة الإنترنت + طابور الإرسال عند الانقطاع
            │   ├── CallBackgroundService.kt      # خدمة الخلفية الدائمة (START_STICKY) للرن عند إغلاق التطبيق
            │   ├── CallForegroundService.kt      # خدمة المكالمة النشطة (Microphone/Camera/MediaProjection)
            │   ├── CallNotificationManager.kt    # إشعارات CallStyle + Full-Screen Intent + الرسائل + المكالمات الفائتة
            │   ├── CallFirebaseMessagingService.kt # دعم إشعارات FCM في الحالة المغلقة
            │   ├── CallProximityManager.kt       # مستشعر القرب لإطفاء الشاشة عند الأذن
            │   ├── CallTonePlayer.kt             # نغمة الرنين الصادر (Ringback Tone)
            │   ├── NetworkMonitor.kt             # رصد تبدّل الشبكة لتشغيل ICE Restart تلقائيًا
            │   └── BootReceiver.kt               # إعادة تشغيل الخدمة الخلفية تلقائيًا بعد إعادة تشغيل الهاتف
            └── ui/
                ├── CallViewModel.kt              # إدارة الحالة والتزامن الشامل
                ├── IncomingCallActivity.kt       # شاشة المكالمة الواردة فوق شاشة القفل
                ├── components/
                │   ├── WaslAvatar.kt             # صور شخصية مشفّرة / أفاتارات متدرجة متعددة الألوان
                │   ├── ConnectivityBanner.kt     # شريط حالة الإنترنت الحي (لا اتصال / ضعيف / جارٍ الاتصال)
                │   └── InCallChatSheet.kt        # دردشة P2P مشفّرة داخل المكالمة
                └── screens/
                    ├── AppLockScreen.kt          # شاشة قفل PIN بتصميم تليجرام + حماية ضد التخمين
                    ├── HomeScreen.kt             # شاشة الدخول برقم الجوال + المحادثات + المكالمات + المتصلون
                    ├── ChatScreen.kt             # المحادثات الفورية (رد، تعديل، حذف، تفاعل، تثبيت، بحث، صور، صوت، تدمير ذاتي)
                    ├── RoomScreen.kt             # المجموعات وقنوات البث + استطلاعات الرأي (Polls)
                    ├── SettingsScreen.kt         # إعدادات تليجرام الكاملة + معرض الصور المتعددة + صلاحيات الظهور
                    ├── VoiceCallScreen.kt        # شاشة المكالمة الصوتية (Equalizer + جودة الاتصال + SAS + تحويل لفيديو)
                    └── VideoCallScreen.kt        # شاشة مكالمة الفيديو (PiP + مشاركة الشاشة + تبديل الكاميرا)
```

---

## 3. المنظومة الأمنية والتشفير

1. **تشفير المحادثات من جهاز لجهاز (`WASL_E2EE_V2`):**
   - يولّد كل جهاز زوج مفاتيح **ECDH P-256**؛ المفتاح الخاص مغلّف داخل **Android Hardware Keystore** (`AES-256-GCM`) ولا يغادر الهاتف أبدًا.
   - لكل رسالة **Salt عشوائي (16 بايت)** يُدمج في **HKDF-SHA256** لاشتقاق مفتاح `AES-256-GCM` فريد لكل رسالة.
   - **منع خفض التشفير الصامت (Zero Silent Downgrade):** يرفض التطبيق إرسال أي رسالة نصية صريحة عند غياب المفتاح العام للطرف الآخر.
   - **التحقق البصري (`Safety Number`):** رقم أمان متطابق من 30 خانة داخل كل محادثة لكشف أي محاولة MITM.
2. **تشفير المكالمات الصوتية والفيديو:**
   - **DTLS-SRTP** مباشر بين الجهازين + **رمز تحقق أمان (`SAS`)** مستخرج من بصمات شهادات DTLS SHA-256.
   - دردشة P2P داخل المكالمة مشفّرة بـ **AES-256-GCM** عبر `WebRTC DataChannel`.
3. **حماية الجهاز والخصوصية:**
   - قفل التطبيق بـ **PBKDF2WithHmacSHA256 (100,000 دورة)** مع قفل تلقائي 30 ثانية بعد 5 محاولات خاطئة.
   - حفظ الصور والصوتيات كملفات مشفّرة مستقلة داخل `filesDir/wasl_media/` بدل `SharedPreferences`.
   - خيار منع لقطات الشاشة (`FLAG_SECURE`) + فرض `HTTPS/TLS` عبر `network_security_config.xml`.
   - خصوصية جهات الاتصال والظهور: لا يظهر الغرباء أبدًا، ويتم فرض قواعد رؤية **الصورة الشخصية / آخر ظهور / المكالمات** (`الجميع / جهات اتصالي / لا أحد`) على السيرفر.

---

## 4. بيانات توقيع الإصدار (Release Signing & Keystore)

> [!CAUTION]
> احتفظ بنسخة احتياطية آمنة من ملف `wasl-release.jks` وكلمات المرور خارج المشروع، ولا ترفعهما إلى GitHub أبدًا (هما مضافان بالفعل في `.gitignore`). فقدان المفتاح يمنعك من تحديث التطبيق لاحقًا على Google Play.

- **ملف المفتاح:** `android-app/wasl-release.jks`
- **الاسم المستعار (`keyAlias`):** `wasl_release`
- **بصمات الشهادة (لإضافتها في Firebase Console وGoogle Play):**
  - **SHA-1:** `7A:F5:EA:E8:2E:F4:92:AC:E6:42:9E:C4:3B:E5:90:9B:B0:0A:CA:4C`
  - **SHA-256:** `38:DC:21:9F:40:00:CD:8D:F8:50:00:AD:17:CD:4B:32:4D:F6:7F:01:97:BA:A9:CE:D2:54:60:EE:CB:4A:A6:EE`

*(قبل النشر النهائي على المتجر، يُنصح بتغيير كلمات المرور في `keystore.properties` أو إنشاء Keystore خاص بك باسم مؤسستك).*

---

## 5. أوامر إصدار نسخة Release الرسمية

من داخل مجلد `android-app/`:

### أ) إصدار ملف APK موقّع ومضغوط بـ R8 (للتثبيت المباشر على الهواتف):
```powershell
.\gradlew.bat :app:assembleRelease
```
- **المسار الناتج:** `android-app/app/build/outputs/apk/release/app-release.apk`

### ب) إصدار حزمة Android App Bundle (`.aab`) للرفع على Google Play Console:
```powershell
.\gradlew.bat :app:bundleRelease
```
- **المسار الناتج:** `android-app/app/build/outputs/bundle/release/app-release.aab`

---

## 6. قائمة التحقق قبل النشر للإنتاج (Pre-Release Checklist)

- [x] تثبيت رابط السيرفر الآمن (`HTTPS`) وإخفاؤه من واجهة المستخدم.
- [x] تفعيل التعتيم وتقليص الحجم (`isMinifyEnabled = true`, `isShrinkResources = true`) مع `proguard-rules.pro`.
- [x] إعداد توقيع الإصدار (`wasl-release.jks` + `keystore.properties`) واستبعاده من Git.
- [x] تعطيل `usesCleartextTraffic` و`allowBackup` في `AndroidManifest.xml`.
- [ ] *(عند النشر التجاري العام)*: رفع آخر نسخة من `signaling-server` مع تفعيل `JWT_SECRET` + قاعدة بيانات دائمة (`PostgreSQL`) + خادم `TURN` (Coturn/Metered) + ملف `google-services.json` لـ Firebase FCM.
- [ ] *(عند الرفع على Google Play)*: تغيير `applicationId` من `com.example.webrtccall` إلى معرّف فريد (مثل `com.wasl.app`) ورفع `versionCode` عند كل تحديث.
