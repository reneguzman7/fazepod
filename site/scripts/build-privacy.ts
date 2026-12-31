import { marked } from 'marked'
import { palette, supportUrl } from './content'

export async function privacy(stylesheet: string) {
  const policy = (await Bun.file('../docs/PRIVACY_POLICY.md').text()).replaceAll('\r', '')
  const parts = policy.split('\n---\n')
  if (parts.length !== 2) throw Error('Expected both privacy policy languages')
  const html = parts
    .map((part, i) => {
      const lang = i ? 'es' : 'en'
      const heading = i ? 'español' : 'english'
      const body = marked.parse(part, { async: false }).replace('<h2>', '<h2 id="' + heading + '">')
      return '<section lang="' + lang + '">' + body + '</section>'
    })
    .join('\n')
  return `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>FazePod — Privacy / Privacidad</title>
<link rel="icon" href="./logo.svg">
<link rel="stylesheet" href="${stylesheet}">${await palette()}</head>
<body class="policy"><main><a href="./">← FazePod</a>
${html}
<a href="./">← FazePod</a> ·
<a href="${await supportUrl()}" target="_blank" rel="noopener noreferrer">Support on Ko-fi / <span lang="es">Apoyar en Ko-fi</span></a>
</main></body></html>`
}

if (import.meta.main) {
  const index = await Bun.file('dist/index.html').text()
  const css = index.match(/href="([^"]+\.css)"/)?.[1]
  if (!css) throw Error('Missing stylesheet')
  await Bun.write('dist/privacy.html', await privacy(css))
}
