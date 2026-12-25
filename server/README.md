# Avartan’s server

It carries updates between the teacher’s phone and the families’ phones, so nobody has to send anything:

1. A family pays, or says they have.
2. The teacher gets a notification. A payment made online is already marked. A direct UPI payment has one button, “Money came in”.
3. The family gets the receipt, and their daily reminders stop. Everyone else keeps getting theirs.

It runs on Cloudflare’s free plan: one Worker, one D1 database and a timer. While there is no server, the app works as before, with updates sent on WhatsApp.

## Putting it online

You need a computer, about half an hour, and two free accounts. The keys go into this repository’s **secrets**, where only the deploy job can read them. Never put them in a file here, and never send them to anyone in a chat.

### 1. Cloudflare, which runs the server

1. Make an account at [dash.cloudflare.com/sign-up](https://dash.cloudflare.com/sign-up) and confirm your email.
2. Open [API tokens](https://dash.cloudflare.com/profile/api-tokens), then **Create Token**, then **Create Custom Token**.
3. Give it these three permissions, then create it and copy it:

   | | | |
   |---|---|---|
   | Account | Workers Scripts | Edit |
   | Account | D1 | Edit |
   | Account | Account Settings | Read |

   Under Account Resources, include only the account for this app. If the token can see any other account, the job stops without changing anything.

4. In this repository on GitHub, open **Settings**, **Secrets and variables**, **Actions**, **New repository secret**. Name it `CLOUDFLARE_API_TOKEN` and paste the token.

### 2. Firebase, which makes notifications arrive at once

Without this step everything still works, but a phone may take about 15 minutes to notice.

1. Make a project at [console.firebase.google.com](https://console.firebase.google.com). Leave Google Analytics off. Stay on the free Spark plan.
2. Add an **Android** app with the package name `app.avartan`. Download `google-services.json` and skip the rest of that page.
3. Open **Project settings**, **Service accounts**, **Generate new private key**. A second file downloads.
4. Add two more repository secrets. Open each file in a text editor and paste all of it:

   | Secret | File |
   |---|---|
   | `GOOGLE_SERVICES` | `google-services.json` |
   | `FIREBASE_SERVICE_ACCOUNT` | the private key file |

### 3. Switch it on

1. Open **Actions**, **Server**, **Run workflow**. It takes about two minutes and says what is wrong if something is.
2. It writes the server’s address into `server/address.txt`. The next release of the app uses it.

Run it again whenever the server’s code changes. The database and its keys stay.

### 4. Razorpay, for payments that mark themselves

This belongs to the teacher, not to the server, because the money goes to the account’s owner.

1. The teacher opens an account at [razorpay.com](https://razorpay.com) in the name on their bank account, and finishes the ID and bank check.
2. Razorpay gives out live keys only once it has checked a website or app link, which it says takes up to three working days. A small site for the class should do, with the pages Razorpay asks for: contact, fees, terms, privacy, cancellation and refunds, and shipping (say that nothing is shipped). See [API keys](https://razorpay.com/docs/payments/dashboard/account-settings/api-keys) and [business website details](https://razorpay.com/docs/payments/dashboard/account-settings/business-website-details/).
3. In Razorpay’s settings they make an API key.
4. In Avartan they open **Settings**, **Getting paid**, and paste both parts.

Until then families pay by UPI straight to the teacher, and one tap on “Money came in” marks it. That needs no Razorpay and costs nothing.

Test keys (`rzp_test_…`) need no website. Payments made with them are labelled as tests, and no money moves.

## What it can see

| | |
|---|---|
| Names, phone numbers, attendance, notices, UPI details | Nothing. They are locked on the teacher’s phone with a key that only that family’s invite holds. |
| Payments made online | The amount, the time and Razorpay’s reference. |
| At the moment of paying online | The student’s name and phone number, passed on to Razorpay and not kept. |
| The teacher’s Razorpay secret | Kept locked with `VAULT`, a key that is made at the first deploy and never leaves Cloudflare. |

Turning off **Keep them up to date** in the teacher’s settings deletes the class from the server.

## Working on it

```bash
cd server && npm ci && npm test
```

`npm run phone` leaves it running with a pretend Razorpay. `ci/online.py` drives the real app against that on an emulator (put `[online]` in a commit message), and `app/src/test/java/app/avartan/OnlineTest.kt` has two phones talk through it.
