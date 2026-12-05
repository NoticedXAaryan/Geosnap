# GeoSnap website

Astro static site with GSAP and Lenis, deployed to Cloudflare Pages at `geospace.aaaryan.space`.

| Command | What it does |
| --- | --- |
| `npm install` | Install dependencies (Node 22.12+; Astro 7.4 needs 22.23+). |
| `npm run dev` | Local server at http://localhost:4321. |
| `npm run build` | Static build into `dist/`. |
| `npm run deploy` | Build, then upload `dist/` to the `geosnap` Cloudflare Pages project. Run `npx wrangler login` once first. |

Pages: Home, Place names, Features, Privacy, Help, About, Download and 404 live in `src/pages/`. Brand colours and type come from `assets/brand-field/tokens.json` and are set in `src/styles/global.css`. The download links resolve the newest APK from GitHub releases at runtime (`src/scripts/release.ts`).

## Custom domain

In Cloudflare, open **Workers & Pages → geosnap → Custom domains → Set up a domain** and enter `geospace.aaaryan.space`. Because `aaaryan.space` is on the same Cloudflare account, Cloudflare creates the `CNAME geospace → geosnap.pages.dev` record and the certificate automatically.
