# WebRTC Call — Android Native (Kotlin + Jetpack Compose) & Signaling Server

نظام مكالمات صوتية وفيديو متكامل يعمل بـ **WebRTC** و**Socket.IO** مع إشعارات مكالمات نيتيف (**Native CallStyle + Full-Screen Intent**) ودعم **FCM** لإيقاظ التطبيق حتى في حالة الإغلاق التام (**Terminated State**)، بالإضافة إلى **سجل المكالمات**، **البحث اللحظي عن المستخدمين**، وتحميل إعدادات **TURN Server** تلقائيًا.

---

## هيكل المشروع

```text
webrtc-call-android/
├── signaling-server/          # Node.js + Express + Socket.IO + Firebase Admin (اختياري)
│   ├── package.json
│   ├── .env.example
│   └── server.js
└── android-app/               # Android Native (Kotlin + Jetpack Compose + WebRTC)
    └── app/src/main/java/com/example/webrtccall/
        ├── data/CallStorage.kt                 # حفظ الجلسة + FCM Token + سجل المكالمات
        ├── signaling/SignalingClient.kt        # Socket.IO Signaling + تحديث FCM Token
        ├── webrtc/WebRtcClient.kt              # PeerConnection + STUN/TURN + Audio Routing
        ├── service/
        │   ├── CallNotificationManager.kt      # إشعارات CallStyle + Full-Screen Intent
        │   ├── CallForegroundService.kt        # الحفاظ على المكالمة في الخلفية
        │   ├── CallActionReceiver.kt           # أزرار القبول والرفض + رفض HTTP في الحالة المغلقة
        │   └── CallFirebaseMessagingService.kt # استقبال المكالمات عند إغلاق التطبيق
        └── ui/
            ├── CallViewModel.kt
            ├── IncomingCallActivity.kt         # شاشة المكالمة الواردة فوق شاشة القفل
            └── screens/
                ├── HomeScreen.kt               # المتصلون + البحث + سجل المكالمات + شارات FCM/TURN
                ├── VoiceCallScreen.kt          # تصميم مميز للمكالمات الصوتية
                └── VideoCallScreen.kt          # مكالمات فيديو + معاينة PiP + حالة كاميرا الطرف الآخر
```

---

## 1. تشغيل Signaling Server

```bash
cd signaling-server
npm install
npm start
```

- يعمل السيرفر افتراضيًا على `http://0.0.0.0:3000`.
- نقاط الفحص المتاحة:
  - `GET /health` — حالة السيرفر، عدد المتصلين، المكالمات النشطة، وحالة `fcmEnabled` و`turnEnabled`.
  - `GET /ice-servers` — يعيد خوادم STUN/TURN التي يقرأها تطبيق الأندرويد تلقائيًا عند الاتصال.
  - `POST /api/calls/reject` — يستقبل رفض المكالمة من إشعار الأندرويد حتى عند إغلاق التطبيق.
  - `POST /api/fcm/test` — لاختبار إرسال إشعار FCM لمستخدم مسجّل (`{ "userId": "user_1" }`).

---

## 2. إعداد Firebase / FCM (للحالة المغلقة Terminated State)

التطبيق يعمل مباشرة بدون Firebase للاختبار المحلي عبر Socket.IO، ولتفعيل إيقاظ التطبيق المغلق تمامًا:

1. أنشئ مشروعًا في **Firebase Console** وأضف تطبيق أندرويد بالمعرّف `com.example.webrtccall`.
2. حمّل ملف `google-services.json` وضعه داخل `android-app/app/google-services.json` (يُفعّل `com.google.gms.google-services` تلقائيًا في Gradle، ويقرأ التطبيق FCM Token ويرسله للسيرفر تلقائيًا).
3. من Firebase Console → **Project Settings → Service Accounts**، أنشئ ملف مفتاح خاص `service-account.json`.
4. أنشئ ملف `signaling-server/.env` من `.env.example` وأضف:
   ```env
   FIREBASE_SERVICE_ACCOUNT_PATH=./service-account.json
   ```

---

## 3. إعداد TURN Server (لبيئة الإنتاج خلف شبكات مقيدة)

أضف بيانات خادم **Coturn / TURN** في `signaling-server/.env`:

```env
TURN_URL=turn:your-turn-server.com:3478
TURN_USERNAME=webrtcuser
TURN_PASSWORD=strongpassword
```

يقوم تطبيق الأندرويد بجلب `/ice-servers` تلقائيًا عند الاتصال بالسيرفر، وتتحول الشارة في الشاشة الرئيسية إلى **«TURN جاهز»**.

---

## 4. تشغيل تطبيق Android Native

1. افتح المجلد `android-app` في **Android Studio** أو ابنِ النسخة عبر `gradlew.bat :app:assembleDebug`.
2. شغّل التطبيق على محاكيين (Emulators) أو جهازين فعليين:
   - على **المحاكي (Emulator)**: الرابط الافتراضي `http://10.0.2.2:3000` يتصل مباشرة بالسيرفر على جهازك.
   - على **هاتف حقيقي**: أدخل عنوان IP المحلي لجهاز الكمبيوتر (مثل `http://192.168.1.10:3000`) في حقل السيرفر داخل التطبيق.
3. يمكنك الضغط على **«معاينة تصميم شاشة المكالمة الصوتية»** لتجربة التصميم فورًا على جهاز واحد.
