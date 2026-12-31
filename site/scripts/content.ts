export async function supportUrl() {
  const funding = Bun.YAML.parse(await Bun.file('../.github/FUNDING.yml').text()) as { ko_fi?: string }
  const user = funding?.ko_fi
  if (typeof user !== 'string' || !/^[a-zA-Z0-9_-]+$/.test(user)) {
    throw Error('Expected a Ko-fi username in .github/FUNDING.yml')
  }
  return 'https://ko-fi.com/' + user
}

export const images = [
  'logo.svg',
  ...['dashboard', 'popup', 'widget'].map((name) => 'screenshots/' + name + '.png'),
]

export async function palette() {
  const source = await Bun.file('../core/design/src/main/kotlin/dev/fazepod/design/Palette.kt').text()
  const dark = source.split('val DarkPalette = Palette(')[1].split('val OledPalette')[0]
  const colors = [...dark.matchAll(/(\w+) = Color\(0xFF([\dA-F]{6})\)/g)]
  const oled = source.match(/OledPalette = .*Color\(0xFF([\dA-F]{6})\)/)?.[1]
  if (!oled || colors.length !== 10) throw Error('Review Palette.kt tokens')
  return (
    '<style>:root{' +
    colors.map(([, key, hex]) => '--' + key + ':#' + hex + ';').join('') +
    '--oled:#' +
    oled +
    '}</style>'
  )
}

export async function readme(es: boolean) {
  const md = (await Bun.file(es ? '../README.es.md' : '../README.md').text()).replaceAll('\r', '')
  const section = (title: string) =>
    md
      .split('## ' + title + '\n')[1]
      .split('\n## ')[0]
      .trim()
  const clean = (s: string) => s.replace(/[*`]/g, '').trim()
  const table = (s: string) =>
    s
      .split('\n')
      .filter((row) => row.startsWith('|') && !row.startsWith('|---'))
      .map((row) => row.split('|').slice(1, -1).map(clean))
  const compatibility = section(es ? 'Compatibilidad' : 'Compatibility')
  const privacy = section(es ? 'Privacidad' : 'Privacy')
  const features = section(es ? 'Qué hace' : 'What it does')
  const models = table(compatibility)
  const permissions = table(privacy)
  const [question, answer] = section(es ? 'Preguntas frecuentes' : 'FAQ')
    .split('\n\n')
    .map(clean)
  const languages = features
    .split('\n')
    .find((line) => line.includes(es ? 'portugués de Brasil' : 'Brazilian Portuguese'))
    ?.slice(2)
    .split('.')[0]
  const size = md.match(/alt="APK ([^"]+)"/)?.[1]
  if (!size || !languages || models.length < 6 || permissions.length < 14 || !answer)
    throw Error('Review README content')
  return {
    models,
    permissions,
    question,
    answer,
    languages,
    size,
    tested: clean(compatibility.split('\n')[0]),
    limits: compatibility.split('\n\n').slice(-2),
    privacy: privacy.split('\n\n').slice(0, 3).map(clean),
    legal: section(es ? 'Marcas comerciales' : 'Trademarks'),
    steps: section(es ? 'Instalación' : 'Install')
      .split('\n')
      .filter((line) => /^\d\. /.test(line))
      .map((line) => clean(line.slice(3).replace(/\[([^\]]+)\]\([^)]+\)/g, '$1'))),
  }
}
