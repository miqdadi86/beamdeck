# بروتوكول BeamDeck

كل الاتصالات تجري على الشبكة المحلية. الهاتف هو الخادم والشاشة هي العميل.

- المنفذ الافتراضي: `8765` (قابل للتغيير من إعدادات التطبيق).
- HTTP: `http://<phone-ip>:8765`
- WebSocket: `ws://<phone-ip>:8765/ws`
- ترميز الرسائل: JSON بترميز UTF-8، ما عدا إطارات بث الشاشة فهي ثنائية.
- اكتشاف الخدمة: mDNS/DNS-SD من النوع `_beamdeck._tcp`.

---

## 1. الاقتران

1. الهاتف يعرض رمزاً من ستة أرقام في الشاشة الرئيسية.
2. الشاشة ترسل `hello` مع `pin`.
3. الهاتف يتحقق بمقارنة ثابتة الزمن، ويصدر توكن عشوائي 24 بايت (Base64 URL-safe).
4. الشاشة تحتفظ بالتوكن وتستخدمه في الاتصالات اللاحقة بدلاً من الرمز.
5. `POST /api/pair` يوفّر نفس العملية عبر HTTP للصفحات التي لا تدعم WebSocket مبكراً.

يُخزَّن حتى 32 توكناً على الهاتف. زر «إلغاء كل الأجهزة» يحذفها كلها.

### hello (شاشة ← هاتف)

```json
{
  "type": "hello",
  "role": "tv",
  "deviceId": "bG9rYWw",
  "name": "Living room TV",
  "model": "NVIDIA SHIELD",
  "token": "",
  "pin": "418302",
  "protocol": 1
}
```

### welcome (هاتف ← شاشة)

```json
{
  "type": "welcome",
  "protocol": 1,
  "token": "…",
  "deviceId": "bG9rYWw",
  "hubName": "Pixel 8",
  "hubId": "…",
  "port": 8765,
  "files": []
}
```

### rejected

```json
{ "type": "rejected", "reason": "pin", "message": "رمز الاقتران غير صحيح" }
```

الهاتف يغلق الاتصال بعدها، وعلى الشاشة إعادة المحاولة برمز صحيح.

---

## 2. أوامر التشغيل (هاتف ← شاشة)

| النوع | الحقول | الوصف |
| --- | --- | --- |
| `play` | `url, title, mime, kind, startPositionMs` | تشغيل رابط مباشر أو ملف مستضاف على الهاتف. |
| `open_file` | مثل `play` + `fileId` | مرادف لـ `play` عند اختيار ملف. |
| `pause` / `resume` / `stop` | — | تحكم أساسي. |
| `seek` | `positionMs` | الانتقال لموضع محدد. |
| `volume` | `level` (0-100) | مستوى صوت المشغّل. |
| `mute` | `muted` | كتم/إلغاء الكتم. |
| `speed` | `value` | سرعة التشغيل (0.25–3.0). |
| `install_apk` | `url, name, size, fileId` | تنزيل APK من الهاتف ثم فتح المثبّت. |

---

## 3. الريموت (هاتف ← شاشة)

### mouse

```json
{ "type": "mouse", "action": "move", "dx": 12.5, "dy": -4.0 }
```

`action` أحد: `move`, `tap`, `long_press`, `scroll`, `show`, `hide`.

الإحداثيات نسبية (فرق عن الموضع السابق)، والشاشة تحوّلها إلى مؤشر داخلي ثم تنفّذ لمسة عبر خدمة إمكانية الوصول.

### key

```json
{ "type": "key", "key": "DOWN" }
```

القيم: `UP`, `DOWN`, `LEFT`, `RIGHT`, `ENTER`, `BACK`, `HOME`, `MENU`, `PLAY_PAUSE`, `VOLUME_UP`, `VOLUME_DOWN`, `MUTE`, `BACKSPACE`, `TAB`.

### text

```json
{ "type": "text", "text": "السلام عليكم" }
```

### global

```json
{ "type": "global", "action": "recents" }
```

القيم: `back`, `home`, `recents`, `notifications`, `quick_settings`, `screen_off`.

### launch_app

```json
{ "type": "launch_app", "package": "com.netflix.ninja" }
```

### toast

رسالة قصيرة تظهر على الشاشة لطمأنة المستخدم.

---

## 4. حالة الشاشة (شاشة ← هاتف، كل ثانية)

```json
{
  "type": "state",
  "title": "قناة الأخبار",
  "url": "https://example.com/live.m3u8",
  "playing": true,
  "positionMs": 42000,
  "durationMs": 0,
  "buffering": false,
  "volume": 60,
  "muted": false,
  "mirroring": false
}
```

الهاتف يستخدم هذه الرسالة لتحديث أشرطة التقدّم والصوت وحالة العرض.

---

## 5. بث الشاشة

1. الهاتف يطلب إذن MediaProjection من النظام.
2. يرسل `mirror_start` مع `width`, `height`, `fps`.
3. يرسل إطارات ثنائية بالصيغة: بايت واحد `0xB1` متبوعاً بصورة JPEG.
4. الشاشة تفكّ الترميز وتعرضها بنسبة العرض المناسبة.
5. `mirror_stop` ينهي الجلسة.

الإطارات تُبث لجميع الشاشات المتصلة في نفس الوقت.

---

## 6. واجهة HTTP

| المسار | الطريقة | المصادقة | الوصف |
| --- | --- | --- | --- |
| `/` | GET | — | صفحة البداية. |
| `/tv` | GET | — | صفحة الاستقبال للمتصفح. |
| `/health` | GET | — | `ok` لفحص الجاهزية. |
| `/api/info` | GET | — | اسم الهاتف وإصدار البروتوكول والمنفذ. |
| `/api/pair` | POST | رمز الاقتران | `{"pin":"418302"}` ← `{"token":"…"}`. |
| `/api/files` | GET | Bearer | قائمة الملفات. |
| `/api/files` | POST | Bearer | رفع ملف (يتطلب `Content-Length`). |
| `/api/file/{id}` | GET | `?token=` | بث الملف مع دعم `Range`. |
| `/api/file/{id}` | DELETE | Bearer | حذف الملف. |

مثال رفع ملف:

```bash
curl -X POST "http://192.168.1.20:8765/api/files?name=clip.mp4&mime=video/mp4" \
  -H "Authorization: Bearer <token>" \
  --data-binary @clip.mp4
```

مثال تشغيل ملف مباشرة في المتصفح:

```
http://192.168.1.20:8765/api/file/<id>?token=<token>
```

---

## 7. اعتبارات أمنية

- كل الاتصالات محلية؛ لا يوجد أي اتصال بالإنترنت من الخادم.
- التوكن مطلوب لكل مسارات الملفات، والرمز يُقارن زمنياً بشكل ثابت.
- يمكن إلغاء كل التوكنات من إعدادات الهاتف في أي وقت.
- لا يُخزَّن الرمز أو التوكن في سجلات.
