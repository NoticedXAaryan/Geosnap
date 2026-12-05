// @ts-check
import { defineConfig } from 'astro/config';
import sitemap from '@astrojs/sitemap';

// Static multi-page site, deployed to Cloudflare Pages at geospace.aaaryan.space.
export default defineConfig({
  site: 'https://geospace.aaaryan.space',
  output: 'static',
  trailingSlash: 'ignore',
  // Astro 7 defaults to JSX-style whitespace; keep normal HTML spacing between inline elements.
  compressHTML: true,
  build: { format: 'directory' },
  integrations: [sitemap()],
});
