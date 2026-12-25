# The class's website

Razorpay looks at a business's website before it lets it take real payments. This one is for Kalakunj Kathak Kendra: what is taught, by whom, the fees, and about the teacher, and the pages Razorpay asks for (contact, terms, privacy, cancellation and refunds, shipping).

## Putting it online

1. In `class.json`, write each batch and its monthly fee: `"fees": [{ "batch": "Praveshika", "month": 1500 }]`. The other periods are worked out.
2. The teacher reads the refund rules. If they are right, set `"refundsApproved": true`.
3. The photographs are in `site/photos`, and `src/pages.mjs` notes which ones show children. This repository is public and a photograph cannot be taken back once it is here, so before adding a new one, ask everyone in it and a parent for each child. `"photosAgreed": true` says they agreed. Crop or blur number plates, phone numbers and strangers, and keep the teacher’s number off the logo picture.
4. Add these under Settings, Secrets and variables, Actions. They are not written in this repository, but **everyone who opens the website sees them**.
   - `SITE_PHONE`
   - `SITE_EMAIL`
   - `SITE_ADDRESS` (can wait)
5. Do part 1 of [the server’s guide](../server/README.md) and run **Server** first. The website uses the same `CLOUDFLARE_API_TOKEN`, and the address the server sets up.
6. Actions, **Website**, **Run workflow**. The last lines show the address.

It refuses to go online while something is missing.

## Trying it

`node site/build.mjs --preview` makes `site/out/preview.html`, the whole site in one file, with whatever is missing marked in yellow.

## Another teacher

Change `class.json`, the photographs, and `name` in `wrangler.jsonc`, which is the first part of the address. The colours at the top of `src/site.css` and the lace in `src/lace.txt` come from Kalakunj’s logo, so another class needs its own.
