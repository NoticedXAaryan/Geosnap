# GeoSnap website

Astro static site with GSAP and Lenis, served from Cloudflare (Workers static assets) at https://geospace.aaaryan.space.

| Command | What it does |
| --- | --- |
| `npm install` | Install dependencies (Node 22.12+; Astro 7.4 needs 22.23+). |
| `npm run dev` | Local server at http://localhost:4321. |
| `npm run build` | Static build into `dist/`. Set `GITHUB_TOKEN` to avoid GitHub's anonymous rate limit when reading releases. |
| `npm run deploy` | Build, then upload with `wrangler deploy`. Run `npx wrangler login` once first. |

Deploys happen automatically from `.github/workflows/site.yml` on pushes to `main` and after each Android release. CI needs the `CLOUDFLARE_API_TOKEN` repository secret.

- **Pages:** Home, Place names, Features, Privacy, Help, Downloads, About, Download (auto-starts on Android, QR target) and 404, in `src/pages/`.
- **Release data:** `src/lib/releases.ts` reads GitHub releases at build time for the Downloads page, structured data and `llms.txt`. `src/scripts/release.ts` refreshes the download links in the browser.
- **Domain:** `wrangler.jsonc` attaches `geospace.aaaryan.space` as a custom domain, so Cloudflare manages its DNS record and certificate.
- **Brand:** colours and type come from `assets/brand-field/tokens.json`.
- **Discoverability:** JSON-LD (Organization, WebSite, MobileApplication, FAQPage), `llms.txt`, sitemap, Open Graph image (`public/og.png`) and a web manifest.
