# GeoSnap website

Serve this directory as static HTML. The landing page uses scroll position to move the train scenes and animate six fictional ads around the centered figure. The site respects reduced-motion settings, and the footer can pause motion. The artwork uses generated WebP images. The product walkthrough uses screenshots of the Android app.

- `index.html` is the journey and Android download.
- `about.html` explains GeoSnap, GPS behavior and the open-source project.
- `help.html` has installation help, export instructions, GitHub Issues, Discussions and optional financial support.

## Hosted donations

Set `checkoutUrl` in `support.json` to the public checkout link issued by the project owner's payment provider. The help page supports hosted links from GitHub Sponsors, Stripe, PayPal, Ko-fi and Razorpay. Store the public checkout link only. The file is delivered to every visitor and must never contain a payment credential, private UPI address, account details or a secret. The site hides the payment button until a supported HTTPS checkout is configured.

Generated train and advertising images follow the mood and composition of the supplied references. The header and favicon use the GeoSnap mark already in the app.
