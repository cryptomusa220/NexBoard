# NexBoard — Gboard-Style AI Keyboard (Android / Kotlin)

## মূল ফিচারসমূহ
1. **Gboard-স্টাইল ইন্টারফেস ও ৫টি থিম:** Gboard Dark, Gboard Light, AMOLED Pure Black, Material Ocean Blue, Material Violet (কিবোর্ডের টপ বার থেকেই এক ট্যাপে থিম পরিবর্তন করা যায়)।
2. **English QWERTY + `abc → বাংলা` ফোনেটিক টাইপিং:** Gboard-এর মতোই ইংরেজি অক্ষরে টাইপ করলে রিয়েল-টাইমে বাংলা শব্দ তৈরি হবে এবং সাজেশন বারে দেখাবে (যেমন `ami bangla likhi` → `আমি বাংলা লিখি`)।
3. **Gemini AI ভয়েস প্যানেল:**
   - মাইক বাটনে চাপ দিলে কিবোর্ডের জায়গাতেই ভয়েস প্যানেল ওপেন হয়।
   - ওপরে ৪টি ভাষার অপশন: **বাংলা**, **বাংলিশ**, **English**, **Tiếng Việt**।
   - নিচে **✕ (Cancel)** ও **✓ (Confirm)** বাটন—কথা শেষে ভাষা সিলেক্ট করে **✓** চাপলেই সরাসরি টাইপিং বক্সে লেখা বসে যায়।
4. **Gemini API Key অটো-টেস্ট ও Primary/Backup মডেল:**
   - API Key সেভ করার সাথে সাথেই টেস্ট হয়ে স্ট্যাটাস দেখায়।
   - ডিফল্ট Primary মডেল: `gemini-3.5-flash-lite` এবং Backup মডেল: `gemini-3.1-flash-lite` (যেকোনো সময় Dropdown বা Custom ID দিয়ে পরিবর্তন করা যাবে; Primary ফেইল করলে অটোমেটিক Backup কাজ করবে)।
5. **কাস্টম রাইটিং ইন্সট্রাকশন ও অটো-লার্নিং ব্যাকআপ (`.json`):**
   - সেটিংসে নিজের লেখার ধরন লিখে রাখা যায়।
   - যা টাইপ করা হয় তা লোকাল ডাটাবেসে অটো সেভ হয়ে সাজেশন বারে আসে।
   - **Export (.json)** দিয়ে পুরো প্রোফাইল (শেখা শব্দ, ফ্রেজ, ইন্সট্রাকশন, থিম, মডেল) একটি ফাইলে সেভ করে অন্য ফোনে **Import (.json)** করলেই সব হুবহু চলে আসবে।

## কীভাবে APK পাবেন ও বানাবেন
### GitHub Release / Actions
1. [GitHub Releases](https://github.com/cryptomusa220/NexBoard/releases) থেকে `NexBoard-v1.0.0.apk` ডাউনলোড করুন।
2. **Actions → Build NexBoard APK** থেকে প্রতিটি বিল্ডের `NexBoard-apk` আর্টিফ্যাক্টও পাওয়া যাবে।
3. ফোনে ইনস্টল করে Android-এর **Settings → System → Keyboard → On-screen keyboard** থেকে NexBoard চালু করুন এবং ইনপুট মেথড হিসেবে বেছে নিন। AI ভয়েসের জন্য নিজের Gemini API Key ও মাইক্রোফোন পারমিশন লাগবে।

GitHub APK-টি সরাসরি ইনস্টল/পরীক্ষার জন্য Android debug key দিয়ে সাইন করা; Google Play-এ আপলোডের জন্য নয়। আগের APK-এর সাইনিং সার্টিফিকেট আলাদা হলে আপডেটের আগে পুরোনোটি আনইনস্টল করতে হতে পারে।

### Android Studio / Gradle CLI
JDK 17 ও Android SDK (API 35, Build Tools 35.0.0) প্রয়োজন।
```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```
ইনস্টলযোগ্য debug APK: `app/build/outputs/apk/debug/app-debug.apk`। `assembleRelease` একটি আনসাইনড release APK তৈরি করে (`app/build/outputs/apk/release/app-release-unsigned.apk`)। Windows-এ `gradlew.bat` ব্যবহার করুন।
