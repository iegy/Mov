"""Deterministically build sentences_ar_en.txt (>=300 lines) for parity tests."""
import itertools, random
random.seed(7)
base = [
 "اتفقنا نعمل ال meeting بكرة الصبح، فياريت كل واحد يجهز ال presentation بتاعته.",
 "السلام عليكم ورحمة الله وبركاته.", "إزيك يا باشا، عامل إيه النهارده؟", "Hello, how are you doing today?",
 "The meeting is at 10:30 tomorrow, please be on time.", "ده [laughter] كان يوم طويل أوي.", "[sigh] مش عارف أعمل إيه.",
 "كلمني على 01012345678 في أقرب وقت.", "ابعتلي على info@example.com لو سمحت.", "الموقع هو https://iegy.net/apps دخله وجرّب.",
 "الاجتماع يوم 25/12/2026 الساعة 9:15 مساءً.", "السعر 1500 جنيه مصري فقط لا غير.", "دفعت $250.50 على الاشتراك.",
 "اشتريت 3 كيلو تفاح و 12 برتقانة.", "النسبة وصلت 99.9% بحمد الله.", "د. أحمد وصل المستشفى الساعة 7 الصبح.",
 "قُلْ هُوَ اللَّهُ أَحَدٌ.", "مَرْحَبًا بِكُمْ فِي تَطْبِيقِنَا.", "The price is 45.99 dollars, which is cheap.",
 "اتصل بـ Mohammed و Sarah و Ali.", "ال project بتاعنا محتاج deadline واضح.", "ليه؟ ازاي؟ امتى؟!", "...", "أ ب ت ث", "123456789",
]
nums = [0, 1, 2, 3, 10, 11, 15, 20, 21, 99, 100, 101, 250, 999, 1000, 1001, 2500, 10000, 123456, 1000000, 3.14, 0.5, 12.75]
units = ["جنيه", "دولار", "كيلو", "متر", "ساعة", "يوم", "دقيقة", "شخص"]
dates = ["1/1/2026", "15/6/2025", "31/12/2024", "2026-03-09", "9/9/1999"]
times = ["8:00", "12:30", "17:45", "23:59", "0:15"]
mix = ["meeting", "email", "deadline", "update", "bug", "feature", "app", "server", "ticket", "design"]
ar = ["اتفقنا", "هنعمل", "النهارده", "بكرة", "الشغل", "المشروع", "الفريق", "التقرير", "الموعد", "الاجتماع"]
out = list(base)
for n in nums:
    for u in units:
        out.append(f"عندي {n} {u} في الحساب.")
for d in dates: out.append(f"الموعد يوم {d} بالظبط.")
for t in times: out.append(f"هنتقابل الساعة {t} إن شاء الله.")
for a, m in itertools.product(ar, mix):
    if random.random() < 0.35: out.append(f"{a} نخلص ال {m} قبل ما نمشي.")
for m in mix:
    out.append(f"Please send the {m} before 5:00 PM, thanks.")
    out.append(f"لازم نراجع ال {m} [confirmation-en] ونبعته.")
out += [f"رقم الطلب {random.randint(1000,99999)} جاهز للتسليم." for _ in range(40)]
out = list(dict.fromkeys(out))
assert len(out) >= 300, len(out)
open("sentences_ar_en.txt", "w", encoding="utf-8").write("\n".join(out) + "\n")
print(len(out))
