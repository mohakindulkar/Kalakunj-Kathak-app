# The class's website

Razorpay looks at a business's website before it lets it take real payments. This one is for Kalakunj Kathak Kendra: what is taught, by whom, where, what students say, and the pages Razorpay asks for (contact, terms, privacy, cancellation and refunds, shipping).

## Putting it online

1. In `class.json`, write the batches and the places. The teacher does not want fees on the website, so nobody should put them back without asking: the fees page tells people to call or message on WhatsApp.
2. The teacher reads the refund rules. If they are right, set `"refundsApproved": true`.
3. The photographs are in `site/photos`, and `src/pages.mjs` notes which ones show children. This repository is public and a photograph cannot be taken back once it is here, so before adding a new one, ask everyone in it and a parent for each child. `"photosAgreed": true` says they agreed. Crop or blur number plates, phone numbers and strangers, and keep the teacher’s number off the logo picture.
4. Add these under Settings, Secrets and variables, Actions. They are not written in this repository, but **everyone who opens the website sees them**.
   - `SITE_PHONE`, a number that is on WhatsApp: the message buttons open a chat with it
   - `SITE_EMAIL`
   - `SITE_ADDRESS` (can wait)
5. Do part 1 of [the server’s guide](../server/README.md) and run **Server** first. The website uses the same `CLOUDFLARE_API_TOKEN`, and the address the server sets up.
6. Actions, **Website**, **Run workflow**. The last lines show the address.

It refuses to go online while something is missing.

## Reviews

Anyone can write one at `/reviews`. It waits until the teacher opens `/reviews/manage`, reads it, and chooses to show it. Nothing tells her that a new one has come, so she looks now and then.

She opens that page once with her private link, `/reviews/manage?code=…`, and the phone remembers it. Only a fingerprint of the code is kept here, as `CODE` in `wrangler.jsonc`. If the link gets out, or is lost, make a new code, put its fingerprint there, and run **Website** again. The old link stops working.

```bash
node -e 'const c=crypto.randomUUID().replaceAll("-","");console.log("code",c,"\nCODE",require("crypto").createHash("sha256").update(c).digest("hex"))'
```

The reviews are in a Cloudflare database called `kalakunj-reviews`, made the first time the website is sent. Sending it again never empties it.

## The app

The page `/app` hands out `dist/Avartan.apk`. Releasing a new version of the app sends the website again by itself.

## Trying it

`node site/build.mjs --preview` makes `site/out/preview.html`, the whole site in one file, with whatever is missing marked in yellow. The reviews need the real thing: `node --test site/test.mjs` runs the built site on your computer and tries them.

## Another teacher

Change `class.json`, the photographs, and `name` in `wrangler.jsonc`, which is the first part of the address. The colours at the top of `src/site.css` and the lace in `src/lace.txt` come from Kalakunj’s logo, so another class needs its own.
