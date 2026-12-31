import { useEffect, useRef, useState, memo } from 'react'
import { createRoot } from 'react-dom/client'
import { motion, MotionConfig, useReducedMotion, useScroll, useTransform } from 'motion/react'
import Lenis from 'lenis'
import {
  ArrowUpRight,
  ArrowUp,
  ArrowDown,
  Download,
  Github,
  Check,
  Copy,
  CircleSlash,
  Sun,
  AudioLines,
  Menu,
  X,
  CircleDot,
  ChevronDown,
  MessageCircle,
} from 'lucide-react'
import type { readme } from '../scripts/content'

type Language = 'en' | 'es'
declare const __DOCS__: Record<Language, Awaited<ReturnType<typeof readme>>>
const repo = 'https://github.com/reneguzman7/fazepod'
const latest = repo + '/releases/latest'
const support = document.querySelector<HTMLLinkElement>('link[rel="payment"]')!.href
const screens = ['dashboard', 'popup', 'widget']
const anchors = ['features', 'screens', 'privacy', 'install']

// A family of phase-shifted curves drawn behind the phone.
const Signal = memo(function Signal() {
  return (
    <svg className="signal" aria-hidden viewBox="0 0 1000 700" preserveAspectRatio="none">
      {Array.from({ length: 64 }, (_, i) => {
        const t = i / 63
        const path = Array.from({ length: 201 }, (_, n) => {
          const x = n * 5
          const a = x / 1000
          const y =
            390 +
            Math.sin(a * 8.6 - 1.35 + t * 2.35) * Math.pow(a, 0.8) * 220 +
            Math.cos(a * 15 - 1.1 + t * 2) * Math.sin(a * 4.7) * 64 +
            (t - 0.5) * a * 115
          return (n ? 'L' : 'M') + x + ' ' + y.toFixed(1)
        }).join('')
        return <path key={i} d={path} opacity={0.24 + 0.54 * (1 - t)} />
      })}
    </svg>
  )
})

function Noise({ es }: { es: boolean }) {
  const reduce = useReducedMotion()
  const [mode, setMode] = useState(3)
  const [aware, setAware] = useState(false)
  const labels = es
    ? ['Desactivado', 'Transparencia', 'Adaptativo', 'ANC']
    : ['Off', 'Transparency', 'Adaptive', 'ANC']
  const descriptions = es
    ? [
        'Escucha sin procesamiento de ruido.',
        'Deja pasar los sonidos del entorno.',
        'Combina transparencia y cancelación según tu entorno.',
        'Reduce el ruido exterior con la cancelación activa.',
      ]
    : [
        'Listen without noise processing.',
        'Let the sounds around you through.',
        'Blend transparency and cancellation as your surroundings change.',
        'Reduce outside sound with active noise cancellation.',
      ]
  return (
    <section id="features" className="wrap split">
      <div>
        <small>01 / {es ? 'Controles' : 'Controls'}</small>
        <h2>
          {es ? 'Tu sonido' : 'Your sound'}
          <br />
          <em>{es ? 'Tu entorno' : 'Your space'}</em>
        </h2>
        <p>
          {es
            ? 'Prueba los modos de ruido aquí. Esta demo no se conecta a tus auriculares.'
            : 'Try the noise modes here. This demo never connects to your earbuds.'}
        </p>
      </div>
      <div className="mixer">
        <small>
          <i /> {es ? 'Demo interactiva' : 'Interactive demo'}
        </small>
        <div className="bars" aria-hidden>
          {Array.from({ length: 75 }, (_, i) => {
            const x = (i - 37) / 37
            const v = Math.abs(Math.sin(i * 0.28 + mode) * 0.6 + Math.cos(i * 1.67) * 0.4)
            const height =
              [32, 85, 68, 13][mode] * v * (1 - x * x) + (aware ? 50 * Math.exp(-x * x * 18) * v : 0)
            return (
              <motion.b
                key={i}
                animate={{ height: Math.min(100, 4 + height) + '%' }}
                transition={{ duration: reduce ? 0 : 0.26 }}
              />
            )
          })}
        </div>
        <div className="modes">
          {[CircleSlash, Sun, AudioLines, CircleDot].map((Icon, i) => (
            <button key={i} aria-pressed={i === mode} onClick={() => setMode(i)}>
              <Icon />
              {labels[i]}
            </button>
          ))}
        </div>
        <p aria-live="polite">{descriptions[mode]}</p>
        <button className="switch" role="switch" aria-checked={aware} onClick={() => setAware(!aware)}>
          <MessageCircle size={18} />
          {es ? 'Detección de conversación' : 'Conversation Awareness'}
          <span />
        </button>
        {aware && (
          <p>
            {es
              ? 'Baja el volumen cuando empiezas a hablar.'
              : 'Lower playback volume when you start talking.'}
          </p>
        )}
      </div>
    </section>
  )
}

function CopyRepo({ es }: { es: boolean }) {
  const [state, set] = useState('idle')
  async function copy() {
    try {
      await navigator.clipboard.writeText(repo)
      set('done')
    } catch {
      set('manual')
    }
    setTimeout(() => set('idle'), 3000)
  }
  return (
    <>
      <button className="copy" onClick={copy}>
        <code>{repo}</code>
        {state === 'done' ? <Check /> : <Copy />}
        <span aria-live="polite">
          {state === 'done' ? (es ? 'Copiado' : 'Copied') : es ? 'Copiar' : 'Copy'}
        </span>
      </button>
      {state === 'manual' && (
        <input aria-label="URL" readOnly value={repo} autoFocus onFocus={(e) => e.target.select()} />
      )}
    </>
  )
}

function App() {
  const [lang, change] = useState<Language>(() =>
    navigator.language.toLowerCase().startsWith('es') ? 'es' : 'en',
  )
  const [open, toggle] = useState(false)
  const es = lang === 'es'
  const t = (en: string, spanish: string) => (es ? spanish : en)
  const d = __DOCS__[lang]
  const download = t('Download APK', 'Descargar APK')
  const nav = es
    ? ['Funciones', 'Pantallas', 'Privacidad', 'Instalar']
    : ['Features', 'Screens', 'Privacy', 'Install']
  const caption = es
    ? ['Panel de control', 'Batería al conectar', 'Widgets de Android']
    : ['Control dashboard', 'Battery popup', 'Android widgets']
  const policy = './privacy.html#' + (es ? 'español' : 'english')
  const reduce = useReducedMotion()
  const hero = useRef<HTMLElement>(null)
  const { scrollYProgress } = useScroll({ target: hero, offset: ['start start', 'end start'] })
  const y = useTransform(scrollYProgress, [0, 1], [0, 74])
  useEffect(() => {
    document.documentElement.lang = lang
    document.title = 'FazePod — ' + t('AirPods on Android', 'AirPods en Android')
  }, [lang])
  useEffect(() => {
    if (reduce || !matchMedia('(pointer:fine) and (min-width: 960px)').matches) return
    const scroll = new Lenis({ autoRaf: true, anchors: true, duration: 0.88 })
    return () => scroll.destroy()
  }, [reduce])
  return (
    <MotionConfig reducedMotion="user">
      <header
        onKeyDown={(e) => {
          if (e.key === 'Escape') toggle(false)
        }}
      >
        <a className="brand" href="#top" onClick={() => toggle(false)}>
          <img alt="" src="./logo.svg" />
          FazePod
        </a>
        <nav className={open ? 'open' : ''}>
          {anchors.map((id, i) => (
            <a key={id} href={'#' + id} onClick={() => toggle(false)}>
              {nav[i]}
            </a>
          ))}
        </nav>
        <div className="lang">
          {(['en', 'es'] as const).map((l) => (
            <button key={l} lang={l} aria-pressed={lang === l} onClick={() => change(l)}>
              {l}
            </button>
          ))}
        </div>
        <a className="btn primary" href={latest}>
          <Download />
          {download}
        </a>
        <button
          className="menu"
          aria-label={t('Menu', 'Menú')}
          aria-expanded={open}
          onClick={() => toggle(!open)}
        >
          {open ? <X /> : <Menu />}
        </button>
      </header>
      <main>
        <section id="top" ref={hero}>
          <Signal />
          <motion.div
            className="intro"
            initial={reduce ? false : { opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.55 }}
          >
            <small>
              <i />
              {t('Open source', 'Código abierto')} <span>/</span> Android 12+
            </small>
            <h1>FazePod</h1>
            <p>{t('AirPods control for Android.', 'Control de AirPods para Android.')}</p>
            <div className="actions">
              <a className="btn primary" href={latest}>
                <Download />
                {download}
              </a>
              <a className="btn" href={repo}>
                <Github />
                GitHub
                <ArrowUpRight />
              </a>
            </div>
            <div className="stats">
              {[
                d.size,
                t('7 languages', '7 idiomas'),
                'GPL-3.0',
                t('Zero internet', 'Sin internet'),
              ].map((item) => (
                <span key={item}>{item}</span>
              ))}
            </div>
          </motion.div>
          <div className="device">
            <div className="dial" aria-hidden>
              <span />
              <span />
            </div>
            <motion.div className="phone" style={{ y: reduce ? 0 : y }}>
              <img
                src="./screenshots/dashboard.png"
                alt={caption[0]}
                fetchPriority="high"
                width="717"
                height="1600"
              />
            </motion.div>
          </div>
          <a className="explore" href="#features">
            <ArrowDown />
            {t('Explore', 'Explorar')}
          </a>
          <small className="figure">Fig. 01 &nbsp; / &nbsp; {t('Dashboard', 'Panel')}</small>
        </section>
        <div className="ticker">
          <div>
            {[0, 1, 2, 3].map((n) => (
              <div key={n} aria-hidden={n !== 0}>
                {[
                  t('No root', 'Sin root'),
                  t('No ads', 'Sin anuncios'),
                  t('No telemetry', 'Sin telemetría'),
                  'AAP + BLE',
                  'Android 12+',
                  t('Obtainium ready', 'Con Obtainium'),
                ].map((x) => (
                  <span key={x}>
                    {x}
                    <AudioLines aria-hidden="true" />
                  </span>
                ))}
              </div>
            ))}
          </div>
        </div>
        <Noise es={es} />
        <section id="screens" className="wrap gallery">
          <div>
            <small>02 / {nav[1]}</small>
            <h2>
              {t('On your', 'En tu')}
              <br />
              <em>Android</em>
            </h2>
            <p>
              {t(
                'Check each battery, switch modes and pause automatically when you take an earbud out.',
                'Consulta cada batería, cambia de modo y pausa la música al quitarte un auricular.',
              )}
            </p>
            <p>{d.languages}.</p>
          </div>
          <div className="photos">
            {screens.map((name, i) => (
              <motion.figure
                key={name}
                initial={reduce ? false : { y: 24 }}
                whileInView={{ y: 0 }}
                viewport={{ once: true }}
              >
                <img
                  loading="lazy"
                  src={'./screenshots/' + name + '.png'}
                  alt={caption[i]}
                  width={i === 2 ? 1080 : 717}
                  height={i === 2 ? 1224 : 1600}
                />
                <figcaption>
                  0{i + 1} / {caption[i]}
                </figcaption>
              </motion.figure>
            ))}
          </div>
        </section>
        <section className="wrap matrix">
          <small>03 / {t('Hardware', 'Dispositivos')}</small>
          <h2>{t('Compatibility', 'Compatibilidad')}</h2>
          <p>{d.tested}</p>
          <table>
            <thead>
              <tr>
                {d.models[0].map((k) => (
                  <th key={k}>{k}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {d.models.slice(1).map((row) => (
                <tr key={row[0]}>
                  {row.map((v, i) => (
                    <td key={i} data-label={d.models[0][i]}>
                      {v}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
          <p>
            {t(
              'Expected models are recognized but have not been tested on hardware.',
              'Los modelos con estado «Previsto» se reconocen, pero aún no se han probado físicamente.',
            )}
          </p>
          <a className="more" href={repo + '/issues/new?template=device_compatibility.yml'}>
            {t('Report compatibility', 'Informar de compatibilidad')} <ArrowUpRight />
          </a>
        </section>
        <section id="privacy" className="wrap split">
          <div>
            <small>04 / {nav[2]}</small>
            <h2>
              {t('Zero', 'Cero')}
              <br />
              <em>{t('tracking', 'rastreo')}</em>
            </h2>
            <a className="more" href={policy}>
              {t('Privacy policy', 'Política de privacidad')} <ArrowUpRight />
            </a>
          </div>
          <div>
            {d.privacy.map((line) => (
              <p key={line}>{line}</p>
            ))}
            <details>
              <summary>
                {d.permissions.length - 1} {t('permissions', 'permisos')}
                <ChevronDown />
              </summary>
              <dl>
                {d.permissions.slice(1).map(([key, value]) => (
                  <div key={key}>
                    <dt>{key}</dt>
                    <dd>{value}</dd>
                  </div>
                ))}
              </dl>
            </details>
          </div>
        </section>
        <section id="install" className="wrap split">
          <div>
            <small>05 / {nav[3]}</small>
            <h2>
              {t('Get', 'Instala')}
              <br />
              <em>FazePod</em>
            </h2>
            <a className="btn primary" href={latest}>
              <Download />
              {download}
            </a>
          </div>
          <div>
            <ol>
              {d.steps.map((step) => (
                <li key={step}>{step}</li>
              ))}
            </ol>
            <h3>Obtainium</h3>
            <p>
              {t(
                'Choose Add app, paste the repository URL and enable background checks and automatic updates.',
                'Elige Añadir aplicación, pega la URL y activa las comprobaciones en segundo plano y las actualizaciones automáticas.',
              )}
            </p>
            <CopyRepo es={es} />
          </div>
        </section>
        <section className="wrap faq">
          <small>06 / FAQ</small>
          {[
            [t('Do I need root?', '¿Necesito root?'), d.limits.join(' ')],
            [d.question, d.answer],
          ].map(([q, a]) => (
            <details key={q}>
              <summary>
                {q}
                <ChevronDown />
              </summary>
              <p>{a}</p>
            </details>
          ))}
        </section>
      </main>
      <footer>
        <div>
          {[
            [nav[2], policy],
            ['GitHub', repo],
            ['Releases', repo + '/releases'],
            [t('Support on Ko-fi', 'Apoyar en Ko-fi'), support],
            [t('Changelog', 'Cambios'), repo + '/blob/main/CHANGELOG.md'],
            [t('License', 'Licencia') + ' (GPL-3.0)', repo + '/blob/main/LICENSE'],
          ].map(([label, href]) => (
            <a
              key={href}
              href={href}
              target="_blank"
              rel="noopener noreferrer"
              aria-label={label + t(' (opens in a new tab)', ' (abre en otra pestaña)')}
            >
              {label}
              <ArrowUpRight size={14} aria-hidden="true" />
            </a>
          ))}
          <a href="#top" aria-label={t('Back to top', 'Volver arriba')}>
            <ArrowUp />
          </a>
        </div>
        <strong>FazePod</strong>
        <p>{d.legal}</p>
      </footer>
    </MotionConfig>
  )
}

createRoot(document.getElementById('root')!).render(<App />)
