import { defineConfig, type ViteDevServer } from 'vite'
import { images, palette, readme, supportUrl } from './scripts/content'
import { privacy } from './scripts/build-privacy'

export default defineConfig(async ({ command }) => ({
  base: command === 'build' ? './' : '/',
  esbuild: { jsx: 'automatic' as const },
  define: { __DOCS__: { en: await readme(false), es: await readme(true) } },
  plugins: [
    {
      name: 'fazepod-resources',
      async transformIndexHtml(html: string) {
        const support = `<link rel="payment" href="${await supportUrl()}">`
        return html.replace('</head>', support + (await palette()) + '</head>')
      },
      configureServer(server: ViteDevServer) {
        server.middlewares.use(async (req, res, next) => {
          const path = req.url?.split('?')[0].slice(1)
          try {
            if (path === 'privacy.html') {
              res.setHeader('Content-Type', 'text/html; charset=utf-8')
              res.end(await privacy('/src/style.css'))
            } else if (path && images.includes(path)) {
              const asset = Bun.file('../docs/assets/' + path)
              res.setHeader('Content-Type', asset.type)
              res.end(await asset.bytes())
            } else next()
          } catch (error) {
            next(error)
          }
        })
      },
      async generateBundle() {
        for (const family of ['anton', 'inter', 'jetbrains-mono']) {
          this.emitFile({
            type: 'asset',
            fileName: 'licenses/' + family + '.txt',
            source: await Bun.file('node_modules/@fontsource/' + family + '/LICENSE').text(),
          })
        }
        for (const fileName of images) {
          this.emitFile({
            type: 'asset',
            fileName,
            source: await Bun.file('../docs/assets/' + fileName).bytes(),
          })
        }
      },
    },
  ],
}))
