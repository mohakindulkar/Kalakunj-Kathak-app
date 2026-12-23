# Avartan

An Android app for small classes run by one teacher. It keeps fees, attendance and notices for
everyone in the class, and gives students their own side of it. It was made for Kalakunj Kathak
Kendra. An avartan is one full cycle of a taal.

**[Download the APK](https://github.com/mohakindulkar/Kalakunj-Kathak-app/raw/HEAD/dist/Avartan.apk)** (Android 8 or newer)

| Teacher | Student |
| --- | --- |
| <img src="docs/screens/teacher_today.webp" width="260"> | <img src="docs/screens/student_home.webp" width="260"> |

## What it does

**Teacher portal** (green)
- Today: the next class, attendance not taken yet, this month's fees, students who have stopped coming
- Fees: who has paid and who hasn't, reminders over WhatsApp, receipts as PDF
- Attendance: tap only who is missing, or scan passes at the door
- Notices, study material, exams and marks
- Backup, and the fee register as a spreadsheet

**Student portal** (pink)
- What is owed, with a button that opens their UPI app with the amount filled in
- A reminder every day from the due date until the fee is paid
- An attendance pass, timetable, receipts, notices and study material

English and Marathi, light and dark.

## How attendance works

1. **Roll call.** Everyone starts as here. Tap whoever is away, press and hold for late, save.
2. **Passes.** A student opens *My pass*, which is a QR code that changes every 30 seconds. The
   teacher's phone reads it at the door. The code is an HMAC of the time and a secret that only the
   two phones share, so it works without internet and a forwarded screenshot goes stale. More than
   ten minutes after the start counts as late.
3. **Nudges.** The teacher's phone asks when a class starts and again when it ends, until
   attendance is taken. *Everyone is here* can be tapped in the notification itself.

## How payments work

A payment goes from the student's UPI app straight to the teacher's UPI ID. There is no company in
between, so nothing is charged and nothing needs setting up beyond the UPI ID. It also means nobody
tells the app that the money arrived. The student's payment waits as *to confirm* until the teacher
has seen it in the bank.

Cards, netbanking and wallets need a payment gateway such as Razorpay. The screens are there and can
be tried in the sample class, where no money moves. `PaymentGateway.kt` lists what connecting a real
one takes. The secret key must live on a server and never in this app.

## How the two phones talk

There is no server yet. A student joins by scanning a QR code or pasting a WhatsApp message from the
teacher. It holds only that student's fees, attendance and notices, and sending it again brings the
student's phone up to date. Brothers and sisters can share a phone. To make updates instant, put a server (Firebase, for example) behind
`Repo`. `ClassPass` is already the shape of what a student may see.

## Building

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- Text lives in `ci/strings.txt` (key, English, Marathi). `python3 ci/strings.py` writes the resources.
- `python3 ci/icons.py` draws the launcher icon and the splash.
- `[screens]`, `[device]`, `[update]` or `[apk]` in a commit message asks CI for more. See `.github/workflows/build.yml`.

### Releasing

The updater reads `dist/version.json` and `dist/Avartan.apk` from the default branch.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and push with `[apk]` in the
   commit message. CI leaves the unsigned build in `dist/unsigned`.
2. `ci/release.sh dist/unsigned/app-release-unsigned.apk avartan-release.jks password.txt "What changed"`
3. Delete `dist/unsigned`, commit `dist`, push. Phones find the update the next time the app opens.

Sign with the same key as every release before: Android refuses an update signed with a different
one. The key is not in this repository. Lose it and everyone has to uninstall and start again.

## Licences

Anek (SIL Open Font License) and Material Symbols (Apache 2.0). See `licenses/`.
