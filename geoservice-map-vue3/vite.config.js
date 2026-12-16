import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { VitePWA } from 'vite-plugin-pwa'
import fs from 'fs'
import path from 'path'
import { createRequire } from 'module'

// vite-plugin-prerender : la build ESM (dist/index.mjs) appelle require() sans createRequire, on charge la version CJS
const require = createRequire(import.meta.url)
const VitePrerender = require('vite-plugin-prerender')
const PuppeteerRenderer = require('@prerenderer/renderer-puppeteer')

// Copy index.html to 404.html so GitHub Pages serves the SPA for unknown routes
const spaFallbackPlugin = {
  name: 'spa-fallback',
  apply: 'build',
  closeBundle() {
    const outDir = 'dist'
    const index = `${outDir}/index.html`
    const fallback = `${outDir}/404.html`
    if (fs.existsSync(index)) fs.copyFileSync(index, fallback)
  }
}

// Plugin to generate version.json from package.json
const versionPlugin = {
  name: 'version-plugin',
  apply: 'build',
  enforce: 'pre',
  resolveId(id) {
    if (id.includes('virtual-version')) {
      return id
    }
    return null
  },
  async generateBundle() {
    const packageJson = JSON.parse(fs.readFileSync('./package.json', 'utf-8'))
    const timestamp = new Date().toISOString().replace(/[:.-]/g, '').slice(0, -4).replace(/[T]/g, '-')
    const version = `${packageJson.version}_${timestamp}`
    
    const versionJson = JSON.stringify({ version }, null, 2)
    
    this.emitFile({
      type: 'asset',
      fileName: 'version.json',
      source: versionJson
    })
  }
}

// Root path: '/' for custom domain (CNAME), '/parcs-et-jardins/' for GitHub Pages repo URL
const ROOT_PATH = '/'
// const ROOT_PATH = '/parcs-et-jardins/'

// Routes pré-rendues en HTML réel (GitHub Pages sert dist/<route>/index.html en 200 au lieu du 404)
const territoires = JSON.parse(fs.readFileSync('./src/data/territoires.json', 'utf-8'));
// VITE_PRERENDER_MAX limite le nombre de pages territoriales (budget de build Puppeteer), les plus peuplées d'abord.
const maxTerritoires = Number(process.env.VITE_PRERENDER_MAX) || territoires.communes.length;
const prerenderRoutes = [
  '/', '/carte', '/stats', '/information', '/aideVideo', '/etude-insee',
  ...territoires.communes.slice(0, maxTerritoires).map((commune) => `/stats/${commune.insee}`),
  ...territoires.epcis.map((epci) => `/stats/epci/${epci.siren}`)
];
if (process.env.VITE_FEATURE_NDVI === 'true') prerenderRoutes.push('/ndvi')


// https://vite.dev/config/
export default defineConfig({
  plugins: [
    versionPlugin,
    spaFallbackPlugin,
    vue(),
    VitePWA({
      registerType: 'autoUpdate',
      strategies: 'injectManifest',
      srcDir: 'src',
      filename: 'sw.js',
      includeAssets: ['favicon.ico', 'robots.txt'],
      manifest: {
        name: 'Analyse des Parcs et Jardins selon l\'OMS',
        short_name: 'Parcs & Jardins',
        description: 'Application d\'analyse géographique des parcs et jardins selon les standards OMS',
        theme_color: '#2d5016',
        background_color: '#ffffff',
        display: 'standalone',
        scope: ROOT_PATH,
        start_url: `${ROOT_PATH}carte`,
        icons: [
          {
            src: `${ROOT_PATH}icons/icon-192x192.png`,
            sizes: '192x192',
            type: 'image/png',
            purpose: 'any'
          },
          {
            src: `${ROOT_PATH}icons/icon-512x512.png`,
            sizes: '512x512',
            type: 'image/png',
            purpose: 'any'
          },
          {
            src: `${ROOT_PATH}icons/icon-maskable-192x192.png`,
            sizes: '192x192',
            type: 'image/png',
            purpose: 'maskable'
          },
          {
            src: `${ROOT_PATH}icons/icon-maskable-512x512.png`,
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable'
          }
        ]
      },
    }),
    VitePrerender({
      staticDir: path.resolve('dist'),
      routes: prerenderRoutes,
      renderer: new PuppeteerRenderer({
        headless: true,
        renderAfterTime: 10000,
        // Le Chromium de puppeteer 1.20 (Chrome 78) ne parse pas le JS es2021 : on préfère un Chrome système s'il existe.
        executablePath: process.env.PUPPETEER_EXECUTABLE_PATH
          || (fs.existsSync('/snap/bin/chromium') ? '/snap/bin/chromium' : undefined),
        args: ['--no-sandbox', '--disable-setuid-sandbox'],
      }),
      postProcess(renderedRoute) {
        renderedRoute.html = renderedRoute.html.replace(
          /<link rel="canonical" href="[^"]*"\s*\/?>/,
          `<link rel="canonical" href="https://parcs-et-jardins.autmel.ovh${renderedRoute.route}" />`
        )
        return renderedRoute
      },
    }),
  ],
  build: {
    target: "es2021"
  },
  base: ROOT_PATH,
  server: {
    historyApiFallback: true,
    cors: {
      origin: false,
    },
    // VITE_DEV_PROXY=true (test.sh / Docker) : /isochrone est redirigé vers le backend, sans CORS
    // VITE_DEV_PROXY_TARGET permet de cibler le service Docker (http://geoservice-isochrone:8980).
    proxy: process.env.VITE_DEV_PROXY === 'true'
      ? { '/isochrone': process.env.VITE_DEV_PROXY_TARGET || 'http://localhost:8980' }
      : undefined,

    //middlewareMode: "html"
  },
  
  
})
