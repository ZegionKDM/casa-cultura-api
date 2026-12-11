import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { readFileSync, readdirSync } from 'node:fs'
import { resolve, join, relative } from 'node:path'
import { Users } from 'lucide-vue-next'
import AppModuleHeader from '../../components/common/AppModuleHeader.vue'

function walkFiles(dir) {
  let out = []
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const full = join(dir, entry.name)
    if (entry.isDirectory()) out = out.concat(walkFiles(full))
    else if (/\.(css|vue)$/.test(entry.name)) out.push(full)
  }
  return out
}

describe('Tipografía global, encabezados de módulo e integración con los 4 temas', () => {
  const srcRoot = resolve(__dirname, '../..')

  it('AppModuleHeader renderiza la estructura estándar (.page-title.module-header, .title-icon, h1 y subtítulo)', () => {
    const wrapper = mount(AppModuleHeader, {
      props: {
        title: 'Gestión de Alumnos',
        subtitle: 'Padrón estudiantil y control',
        icon: Users
      },
      slots: {
        actions: '<button class="primary-button">Nuevo</button>'
      }
    })

    expect(wrapper.find('.page-title.module-header').exists()).toBe(true)
    expect(wrapper.find('.title-with-icon .title-icon svg').exists()).toBe(true)
    expect(wrapper.find('h1').text()).toBe('Gestión de Alumnos')
    expect(wrapper.find('p').text()).toBe('Padrón estudiantil y control')
    expect(wrapper.find('.module-header-actions .primary-button').text()).toBe('Nuevo')
  })

  it('main.css establece una única fuente sans-serif global heredada y dimensiones estrictas para encabezados', () => {
    const mainCss = readFileSync(resolve(srcRoot, 'assets/main.css'), 'utf8')

    expect(mainCss).toContain('--font-sans:')
    expect(mainCss).toMatch(/html,\s*body,\s*#app[\s\S]*font-family:\s*var\(--font-sans\)/)
    expect(mainCss).toMatch(/button,\s*input,\s*select,\s*textarea[\s\S]*font-family:\s*inherit/)
    expect(mainCss).toContain('--module-icon-box-size: 48px;')
    expect(mainCss).toContain('--module-icon-radius: 12px;')
    expect(mainCss).toContain('--module-icon-svg-size: 24px;')
    expect(mainCss).toContain('--module-icon-stroke: 2;')
    expect(mainCss).toContain('--page-title-size: 24px;')
  })

  it('themes.css define los tokens de tipografía, iconos de encabezado y acentos para los 4 temas', () => {
    const themesCss = readFileSync(resolve(srcRoot, 'assets/styles/themes.css'), 'utf8')
    const tokens = [
      '--text-primary:',
      '--text-secondary:',
      '--accent-primary:',
      '--accent-primary-hover:',
      '--accent-soft-bg:',
      '--accent-soft-text:',
      '--module-icon-bg:',
      '--module-icon-border:',
      '--module-icon-color:'
    ]

    for (const token of tokens) {
      const count = themesCss.split(token).length - 1
      expect(count).toBeGreaterThanOrEqual(4)
    }

    // No legacy dark hardcoded .title-icon override fighting tokens
    expect(themesCss).not.toMatch(/\[data-theme="dark"\]\s+\.title-icon\s*\{/)
  })

  it('no existen sobrescrituras locales de font-family no-monospace ni de .title-icon / .page-title h1 en vistas o CSS', () => {
    const files = walkFiles(srcRoot)

    for (const file of files) {
      const rel = relative(srcRoot, file).replace(/\\/g, '/')
      if (rel === 'assets/main.css' || rel.includes('DiplomaPrintModal')) continue
      const content = readFileSync(file, 'utf8')

      // No local sans-serif/serif font-family overrides outside main.css and DiplomaPrintModal
      const fontMatches = content.match(/font-family\s*:[^;\n]+/gi) || []
      for (const m of fontMatches) {
        expect(m, `Unexpected font-family override in ${rel}: ${m}`).toMatch(/mono|inherit/i)
      }

      // No local scoped overrides of .title-icon or .page-title h1 or .title-with-icon h1
      expect(content, `Unexpected .title-icon CSS override in ${rel}`).not.toMatch(/^\s*\.title-icon\s*\{/m)
      expect(content, `Unexpected .page-title h1 CSS override in ${rel}`).not.toMatch(/^\s*\.page-title\s+h1\s*\{/m)
      expect(content, `Unexpected .title-with-icon h1 CSS override in ${rel}`).not.toMatch(/^\s*\.title-with-icon\s+h1\s*\{/m)

      // Every <div class="title-icon"> icon uses standardized 24px size
      if (content.includes('<div class="title-icon">')) {
        expect(content, `Unstandardized title-icon size in ${rel}`).not.toMatch(/<div class="title-icon">\s*<[A-Za-z0-9_]+\s+:size="(?:26|28)"/)
      }
    }
  })
})
