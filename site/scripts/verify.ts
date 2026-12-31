import { images, supportUrl } from './content'

const root = 'https://reneguzman7.github.io/fazepod/'
async function check(ref: string, from = root) {
  const url = new URL(ref, from)
  if (!url.href.startsWith(root)) throw Error('Asset outside Pages path: ' + ref)
  const path = url.pathname.slice('/fazepod/'.length) || 'index.html'
  const file = Bun.file('dist/' + path)
  if (!(await file.exists()) || !file.size) throw Error('Missing ' + path)
  if (url.hash && !(await file.text()).includes('id="' + decodeURIComponent(url.hash.slice(1)) + '"'))
    throw Error('Missing ' + url.hash)
}
const support = await supportUrl()
for (const name of ['index.html', 'privacy.html', ...images]) {
  await check(name)
  if (!name.endsWith('.html')) continue
  const html = await Bun.file('dist/' + name).text()
  if (!html.includes(`href="${support}"`)) throw Error('Missing Ko-fi link in ' + name)
  for (const [, attr, ref] of html.matchAll(/(src|href)="([^"]+)"/g)) {
    if (attr === 'href' && /^(https:|mailto:)/.test(ref)) continue
    await check(ref, root + name)
  }
}
for await (const css of new Bun.Glob('assets/*.css').scan('dist')) {
  const text = await Bun.file('dist/' + css).text()
  for (const [, ref] of text.matchAll(/url\(["']?([^"')]+)["']?\)/g)) {
    if (!ref.startsWith('data:')) await check(ref, root + css)
  }
}
console.log('Verified both HTML pages, local references, policy anchors, screenshots and fonts.')
