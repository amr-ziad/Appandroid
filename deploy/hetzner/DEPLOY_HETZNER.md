# دليل النشر الدائم على Hetzner Cloud VPS (Signaling + SSL + Coturn TURN)

هذه الحزمة تنشر النظام بالكامل على سيرفر **Hetzner** واحد (بداية من `CX22` بسعر ~4€ شهريًا) مع:
- **Signaling Server** (Node.js + Socket.IO + JWT + FCM + حفظ دائم).
- **Caddy** لإصدار وتجديد شهادة **HTTPS / WSS** مجانًا وتلقائيًا عبر Let's Encrypt.
- **Coturn TURN Server** بمفاتيح HMAC مؤقتة لتمرير المكالمات على شبكات 4G/5G والجدران النارية المقيدة.

---

## الخطوة 1: إنشاء السيرفر وربط الدومين
1. في **Hetzner Cloud Console**، أنشئ سيرفر **Ubuntu 24.04** (مثل `CX22` — 2 vCPU / 4 GB RAM).
2. من لوحة الدومين (Cloudflare / Namecheap / GoDaddy)، أضف سجل **DNS A Record**:
   - **Name:** `call` (ليصبح `call.yourdomain.com`)
   - **Value:** عنوان `IPv4` العام لسيرفر Hetzner
   - *(ملاحظة: إذا كنت تستخدم Cloudflare، اجعل السحابة **رمادية DNS Only** لأن WebRTC TURN والـ WebSockets المباشرة تحتاج الاتصال مباشرة بالسيرفر).*

---

## الخطوة 2: رفع المشروع إلى السيرفر
اتصل بالسيرفر عبر SSH:
```bash
ssh root@YOUR_HETZNER_IP
```

ارفع المشروع (عبر Git أو `scp` من جهازك):
```bash
git clone <YOUR_REPO_URL> webrtc-call-android
cd webrtc-call-android/deploy/hetzner
```

---

## الخطوة 3: إعداد متغيرات الإنتاج `.env`
انسخ ملف الإعدادات وعدّله:
```bash
cp .env.production.example .env
```

ولّد مفتاحين سريين قويين:
```bash
openssl rand -hex 32   # ضعه في JWT_SECRET
openssl rand -hex 32   # ضعه في TURN_SECRET
```

عدّل ملف `.env`:
```bash
nano .env
```
ضع:
- `DOMAIN=call.yourdomain.com`
- `PUBLIC_IP=عنوان_IPv4_السيرفر`
- `JWT_SECRET=...`
- `TURN_SECRET=...`

*(اختياري لـ FCM في الحالة المغلقة)*: ارفع ملف `service-account.json` من Firebase إلى المسار:
`webrtc-call-android/deploy/hetzner/secrets/service-account.json`

---

## الخطوة 4: تشغيل النظام بأمر واحد
```bash
chmod +x setup-hetzner.sh
./setup-hetzner.sh
```

*(إذا فعّلت Hetzner Cloud Firewall من لوحة التحكم، افتح نفس المنافذ: `22/tcp`, `80/tcp`, `443/tcp`, `3478/tcp+udp`, و`49152-65535/udp`).*

---

## الخطوة 5: التحقق من التشغيل
افتح في المتصفح:
- `https://call.yourdomain.com/health`
ستظهر النتيجة:
```json
{
  "status": "ok",
  "onlineUsers": 0,
  "activeCalls": 0,
  "fcmEnabled": true,
  "turnEnabled": true,
  "jwtRequired": true
}
```

---

## الخطوة 6: ربط تطبيق الأندرويد بالسيرفر الدائم
في ملف `android-app/app/build.gradle.kts`، عدّل السطر `SIGNALING_URL` إلى رابطك الدائم:
```kotlin
buildConfigField("String", "SIGNALING_URL", "\"https://call.yourdomain.com\"")
```
ثم أعد بناء التطبيق — وسيعمل النظام بشكل دائم وثابت من أي شبكة في العالم!
