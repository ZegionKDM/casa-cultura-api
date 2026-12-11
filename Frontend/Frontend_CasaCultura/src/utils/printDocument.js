/**
 * Motor de impresión aislado mediante <iframe> limpio.
 * Evita imprimir UI de fondo (#app, modales, barras, tablas) y garantiza
 * dimensiones exactas sin hojas en blanco al final.
 */

import { resolveMediaUrl } from './mediaUrl.js'

function escapeHtml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

export function resolvePrintableImageUrl(url) {
  const normalized = resolveMediaUrl(url)
  if (!normalized) return ''
  if (normalized.startsWith('data:') || normalized.startsWith('blob:') || /^https?:\/\//i.test(normalized)) {
    return normalized
  }
  if (typeof window !== 'undefined' && window.location?.href) {
    try {
      return new URL(normalized, window.location.href).href
    } catch {
      return normalized
    }
  }
  return normalized
}

export function waitForDocumentImages(doc, timeoutMs = 6000) {
  const images = Array.from(doc?.querySelectorAll?.('img') || [])
  if (images.length === 0) return Promise.resolve()

  const imagePromises = images.map((img) => {
    const loadPromise = img.complete
      ? Promise.resolve()
      : new Promise((resolve) => {
          img.addEventListener('load', resolve, { once: true })
          img.addEventListener('error', resolve, { once: true })
        })

    return loadPromise.then(() => {
      if (typeof img.decode === 'function') {
        return img.decode().catch(() => {})
      }
      return undefined
    })
  })

  const timeoutPromise = new Promise((resolve) => setTimeout(resolve, timeoutMs))
  return Promise.race([Promise.all(imagePromises), timeoutPromise])
}

export async function printIsolatedHtml({ title = 'Documento Oficial - SIGEC', styles = '', bodyHtml = '' }) {
  if (typeof document === 'undefined') return false

  const iframe = document.createElement('iframe')
  iframe.setAttribute('aria-hidden', 'true')
  iframe.dataset.printIsolate = 'true'
  iframe.style.position = 'fixed'
  iframe.style.right = '0'
  iframe.style.bottom = '0'
  iframe.style.width = '0'
  iframe.style.height = '0'
  iframe.style.border = '0'
  iframe.style.visibility = 'hidden'
  document.body.appendChild(iframe)

  const win = iframe.contentWindow
  const doc = win?.document
  if (!doc || !win) {
    iframe.remove()
    return false
  }

  doc.open()
  doc.write(`<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <title>${escapeHtml(title)}</title>
  <style>
    * {
      box-sizing: border-box;
      -webkit-print-color-adjust: exact !important;
      print-color-adjust: exact !important;
      color-adjust: exact !important;
    }
    html, body {
      margin: 0;
      padding: 0;
      background: #ffffff;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
    }
    ${styles}
  </style>
</head>
<body>
${bodyHtml}
</body>
</html>`)
  doc.close()

  await waitForDocumentImages(doc)

  // Dar un frame de layout para que el motor de render pinte las imágenes decodificadas
  await new Promise((resolve) => setTimeout(resolve, 120))

  let cleaned = false
  const cleanup = () => {
    if (cleaned) return
    cleaned = true
    iframe.remove()
  }

  win.addEventListener?.('afterprint', cleanup, { once: true })
  win.focus?.()
  win.print?.()

  // Limpieza segura de respaldo si afterprint no se dispara en algún navegador
  setTimeout(cleanup, 3000)
  return true
}

/**
 * Genera el HTML y CSS exacto para impresión de Credenciales QR en plantilla Carta (2×4) u Oficio (2×5).
 * Todas las credenciales conservan exactamente las dimensiones físicas CR80 (85.6mm × 54mm).
 */
export function buildCredentialsPrintDocument({
  pages = [],
  paperSize = 'letter',
  selectedVigencia = '',
  customBgUrl = '',
  qrMap = {}
}) {
  const isLegal = paperSize === 'legal'
  const pageRule = isLegal
    ? '@page { size: 215.9mm 340mm; margin: 0; }'
    : '@page { size: letter portrait; margin: 0; }'

  const sheetHeight = isLegal ? '339.5mm' : '279mm'
  const sheetPadding = isLegal ? '17mm 17.35mm' : '19mm 17.35mm'
  const gridRows = isLegal ? 'repeat(5, 54mm)' : 'repeat(4, 54mm)'
  const rowGap = isLegal ? '6.5mm' : '7mm'

  const resolvedBg = resolvePrintableImageUrl(customBgUrl)

  const styles = `
    ${pageRule}
    html, body {
      width: 215.9mm;
      background: #ffffff;
    }
    .printable-sheet {
      width: 215.9mm;
      height: ${sheetHeight};
      max-height: ${sheetHeight};
      padding: ${sheetPadding};
      margin: 0;
      background: #ffffff;
      overflow: hidden;
      page-break-inside: avoid;
      break-inside: avoid;
    }
    .printable-sheet:not(:last-child) {
      page-break-after: always;
      break-after: page;
    }
    .printable-sheet:last-child {
      page-break-after: avoid;
      break-after: avoid;
    }
    .cards-grid {
      display: grid;
      grid-template-columns: repeat(2, 85.6mm);
      grid-template-rows: ${gridRows};
      column-gap: 10mm;
      row-gap: ${rowGap};
      justify-content: center;
      align-content: start;
      width: 100%;
    }
    .id-card {
      width: 85.6mm;
      height: 54mm;
      min-width: 85.6mm;
      max-width: 85.6mm;
      min-height: 54mm;
      max-height: 54mm;
      border-radius: 3.18mm;
      background: linear-gradient(135deg, #ffffff 0%, #f8fafc 100%);
      border: 0.35mm solid #334155;
      position: relative;
      overflow: hidden;
      display: flex;
      flex-direction: column;
      padding: 3mm 4mm;
      page-break-inside: avoid;
      break-inside: avoid;
    }
    .card-bg-img {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: cover;
      z-index: 0;
    }
    .card-layer {
      position: relative;
      z-index: 1;
      display: flex;
      flex-direction: column;
      height: 100%;
      width: 100%;
    }
    .cut-corner {
      position: absolute;
      width: 3mm;
      height: 3mm;
      z-index: 2;
      pointer-events: none;
    }
    .cut-corner.top-left { top: 0; left: 0; border-top: 0.3mm solid #94a3b8; border-left: 0.3mm solid #94a3b8; }
    .cut-corner.top-right { top: 0; right: 0; border-top: 0.3mm solid #94a3b8; border-right: 0.3mm solid #94a3b8; }
    .cut-corner.bottom-left { bottom: 0; left: 0; border-bottom: 0.3mm solid #94a3b8; border-left: 0.3mm solid #94a3b8; }
    .cut-corner.bottom-right { bottom: 0; right: 0; border-bottom: 0.3mm solid #94a3b8; border-right: 0.3mm solid #94a3b8; }
    .card-brand-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      border-bottom: 0.35mm solid #1e293b;
      padding-bottom: 1.5mm;
      margin-bottom: 2mm;
    }
    .institution-name {
      font-size: 8pt;
      font-weight: 800;
      color: #0f172a;
      display: block;
      letter-spacing: -0.01em;
    }
    .institution-sub {
      font-size: 5.5pt;
      font-weight: 600;
      color: #475569;
      display: block;
    }
    .brand-badge-tag {
      background: #172033;
      color: #ffffff;
      font-size: 5pt;
      font-weight: 700;
      padding: 1mm 2mm;
      border-radius: 2mm;
      letter-spacing: 0.04em;
    }
    .card-main-body {
      display: flex;
      gap: 2.5mm;
      flex: 1;
      align-items: center;
    }
    .card-photo-box {
      width: 20mm;
      height: 25mm;
      border: 0.3mm solid #cbd5e1;
      border-radius: 2mm;
      overflow: hidden;
      background: #e2e8f0;
      flex-shrink: 0;
      display: flex;
      align-items: center;
      justify-content: center;
    }
    .card-photo-img {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }
    .card-photo-initials {
      font-size: 10pt;
      font-weight: 800;
      color: #475569;
    }
    .card-qr-box {
      width: 19mm;
      height: 25mm;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      flex-shrink: 0;
      background: rgba(255, 255, 255, 0.92);
      border-radius: 1.5mm;
      padding: 0.8mm;
    }
    .card-qr-img {
      width: 17.5mm;
      height: 17.5mm;
      object-fit: contain;
      display: block;
    }
    .qr-label {
      font-size: 4pt;
      font-weight: 700;
      color: #475569;
      margin-top: 0.5mm;
    }
    .card-details {
      flex: 1;
      min-width: 0;
      display: flex;
      flex-direction: column;
      gap: 1mm;
    }
    .student-name {
      font-size: 7.5pt;
      font-weight: 800;
      color: #0f172a;
      line-height: 1.15;
      overflow: hidden;
    }
    .detail-row {
      display: flex;
      align-items: center;
      gap: 1.5mm;
      font-size: 6pt;
    }
    .detail-label {
      font-weight: 600;
      color: #475569;
    }
    .detail-val {
      font-weight: 700;
      color: #0f172a;
    }
    .matricula-val {
      color: #4051a3;
      letter-spacing: 0.02em;
    }
    .status-pill-print {
      background: #dcfce7;
      color: #15803d;
      font-size: 5pt;
      font-weight: 800;
      padding: 0.5mm 1.5mm;
      border-radius: 1mm;
      border: 0.25mm solid #86efac;
    }
    .status-pill-print.inactive {
      background: #fee2e2;
      color: #b91c1c;
      border-color: #fca5a5;
    }
    .card-footer-strip {
      margin-top: auto;
      border-top: 0.25mm solid #e2e8f0;
      padding-top: 1mm;
      font-size: 4.5pt;
      color: #475569;
      text-align: center;
    }
  `

  const sheetsHtml = pages
    .map((pageCards) => {
      const cardsHtml = pageCards
        .map((alumno) => {
          const fullName = `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim()
          const initials = `${(alumno.nombre || 'A')[0]}${(alumno.apellidoPaterno || '')[0] || ''}`.toUpperCase()
          const photoUrl = resolvePrintableImageUrl(alumno.fotoUrl)
          const qrSrc = qrMap[alumno.id] || ''
          const matricula = alumno.matricula || 'ALU-2026'
          const isInactive = ['INACTIVO', 'BAJA'].includes(alumno.estado)

          return `
            <article class="id-card">
              ${resolvedBg ? `<img src="${escapeHtml(resolvedBg)}" alt="" class="card-bg-img" />` : ''}
              <div class="cut-corner top-left"></div>
              <div class="cut-corner top-right"></div>
              <div class="cut-corner bottom-left"></div>
              <div class="cut-corner bottom-right"></div>
              <div class="card-layer">
                <div class="card-brand-header">
                  <div class="brand-left">
                    <span class="institution-name">CASA DE LA CULTURA</span>
                    <span class="institution-sub">Heroica Ciudad de Tlaxiaco</span>
                  </div>
                  <div class="brand-badge-tag">CREDENCIAL OFICIAL</div>
                </div>
                <div class="card-main-body">
                  <div class="card-photo-box">
                    ${
                      photoUrl
                        ? `<img src="${escapeHtml(photoUrl)}" alt="Foto" class="card-photo-img" />`
                        : `<span class="card-photo-initials">${escapeHtml(initials)}</span>`
                    }
                  </div>
                  <div class="card-qr-box">
                    ${qrSrc ? `<img src="${escapeHtml(qrSrc)}" alt="QR" class="card-qr-img" />` : ''}
                    <span class="qr-label">QR SEGURO</span>
                  </div>
                  <div class="card-details">
                    <div class="student-name">${escapeHtml(fullName)}</div>
                    <div class="detail-row">
                      <span class="detail-label">Matrícula:</span>
                      <strong class="detail-val matricula-val">${escapeHtml(matricula)}</strong>
                    </div>
                    <div class="detail-row">
                      <span class="detail-label">Vigencia:</span>
                      <span class="detail-val">${escapeHtml(selectedVigencia)}</span>
                    </div>
                    <div class="detail-row">
                      <span class="detail-label">Estatus:</span>
                      <span class="status-pill-print${isInactive ? ' inactive' : ''}">${isInactive ? 'INACTIVO / BAJA' : 'ESTUDIANTE ACTIVO'}</span>
                    </div>
                  </div>
                </div>
                <div class="card-footer-strip">
                  <span>Válida para talleres formativos y actividades culturales oficiales</span>
                </div>
              </div>
            </article>
          `
        })
        .join('')

      return `<section class="printable-sheet ${isLegal ? 'legal' : 'letter'}"><div class="cards-grid">${cardsHtml}</div></section>`
    })
    .join('')

  return {
    title: `Credenciales Estudiantiles (${isLegal ? 'Oficio' : 'Carta'}) - SIGEC`,
    styles,
    bodyHtml: sheetsHtml
  }
}

/**
 * Genera el HTML y CSS exacto para impresión de Diploma en 1 hoja Carta Horizontal (279.4mm × 215.9mm).
 */
export function buildDiplomaPrintDocument({ form = {}, customBgUrl = '', logoUrl = '' }) {
  const resolvedBg = resolvePrintableImageUrl(customBgUrl)
  const resolvedLogo = resolvePrintableImageUrl(logoUrl)

  const styles = `
    @page {
      size: letter landscape;
      margin: 0;
    }
    html, body {
      margin: 0;
      padding: 0;
      width: 279.4mm;
      height: 215.9mm;
      overflow: hidden;
      background: #ffffff;
    }
    .diploma-sheet {
      width: 279.4mm;
      height: 215.5mm;
      max-height: 215.5mm;
      position: relative;
      overflow: hidden;
      background-color: #ffffff;
      page-break-after: avoid;
      break-after: avoid;
      page-break-inside: avoid;
      break-inside: avoid;
    }
    .diploma-bg-img {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: cover;
      z-index: 0;
    }
    .diploma-frame {
      width: 100%;
      height: 100%;
      padding: 9mm;
      border: 10px double #b45309;
      background: #fffbeb;
    }
    .diploma-inner-frame {
      width: 100%;
      height: 100%;
      border: 1.5px solid #d97706;
      padding: 6mm 14mm 8mm;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: space-between;
      text-align: center;
      background: radial-gradient(circle at center, #ffffff 40%, #fef3c7 100%);
    }
    .diploma-header {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .diploma-logo-img {
      width: auto;
      max-width: 175px;
      height: 46px;
      object-fit: contain;
      object-position: center;
    }
    .diploma-inst-titles {
      text-align: left;
    }
    .inst-main-title {
      font-family: 'Georgia', serif;
      font-size: 14pt;
      font-weight: 800;
      color: #78350f;
      margin: 0;
      letter-spacing: 0.05em;
    }
    .inst-sub-title {
      font-size: 8pt;
      font-weight: 600;
      color: #92400e;
      display: block;
    }
    .inst-motto {
      font-size: 7pt;
      font-style: italic;
      color: #b45309;
      display: block;
    }
    .diploma-doc-type {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 2mm;
    }
    .diploma-doc-type h2 {
      font-family: 'Times New Roman', serif;
      font-size: 26pt;
      font-weight: 900;
      letter-spacing: 0.12em;
      color: #92400e;
      margin: 0;
    }
    .doc-type-accent-line {
      width: 60mm;
      height: 2px;
      background: linear-gradient(90deg, transparent, #b45309, transparent);
    }
    .diploma-award-text {
      font-size: 9.5pt;
      color: #475569;
      font-style: italic;
    }
    .diploma-student-name {
      font-family: 'Times New Roman', serif;
      font-size: 24pt;
      font-weight: 800;
      color: #0f172a;
      border-bottom: 2px solid #b45309;
      padding-bottom: 2mm;
      width: 80%;
      margin: 0 auto;
    }
    .diploma-statement p {
      font-size: 9.5pt;
      color: #334155;
      margin: 0 0 2mm;
      line-height: 1.35;
    }
    .diploma-course-name {
      font-family: 'Times New Roman', serif;
      font-size: 16pt;
      font-weight: 800;
      color: #78350f;
      margin-bottom: 2mm;
    }
    .diploma-meta-line {
      font-size: 9pt;
      color: #475569;
    }
    .diploma-location-date {
      font-style: italic;
      font-size: 8.5pt;
      color: #64748b;
    }
    .diploma-signatures-row {
      width: 100%;
      display: flex;
      align-items: flex-end;
      justify-content: space-between;
      padding: 0 10mm;
    }
    .signature-column {
      width: 55mm;
      display: flex;
      flex-direction: column;
      align-items: center;
      text-align: center;
    }
    .signature-line {
      width: 100%;
      border-bottom: 1px solid #1e293b;
      margin-bottom: 2mm;
    }
    .sign-name {
      font-family: 'Georgia', serif;
      font-size: 8pt;
      color: #0f172a;
    }
    .sign-role {
      font-size: 7pt;
      color: #64748b;
    }
    .diploma-seal-center {
      display: flex;
      align-items: center;
      justify-content: center;
    }
    .seal-circle {
      width: 20mm;
      height: 20mm;
      border: 2px dashed #b45309;
      border-radius: 50%;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      color: #b45309;
      background: rgba(254, 243, 199, 0.4);
    }
    .seal-text {
      font-size: 4.5pt;
      font-weight: 800;
      letter-spacing: 0.05em;
      margin-top: 1mm;
    }
    .diploma-custom-overlay {
      position: relative;
      z-index: 1;
      width: 100%;
      height: 100%;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: space-around;
      text-align: center;
      padding: 20mm;
    }
    .custom-doc-type {
      font-family: 'Times New Roman', serif;
      font-size: 26pt;
      font-weight: 900;
      color: #92400e;
    }
    .custom-student-name {
      font-family: 'Times New Roman', serif;
      font-size: 26pt;
      font-weight: 800;
      color: #0f172a;
    }
    .custom-course-name {
      font-family: 'Times New Roman', serif;
      font-size: 18pt;
      font-weight: 800;
      color: #78350f;
    }
    .custom-meta-text {
      font-size: 11pt;
      color: #334155;
    }
    .custom-date {
      font-style: italic;
      font-size: 10pt;
      color: #475569;
    }
    .custom-signatures {
      width: 100%;
      display: flex;
      justify-content: space-around;
    }
    .custom-sign {
      display: flex;
      flex-direction: column;
      align-items: center;
      border-top: 1px solid #334155;
      padding-top: 2mm;
      width: 60mm;
    }
    .custom-sign .c-name {
      font-weight: 700;
      font-size: 9pt;
      color: #0f172a;
    }
    .custom-sign .c-cargo {
      font-size: 7.5pt;
      color: #64748b;
    }
  `

  const innerContent = resolvedBg
    ? `
      <img src="${escapeHtml(resolvedBg)}" alt="" class="diploma-bg-img" />
      <div class="diploma-custom-overlay">
        <div class="custom-doc-type">${escapeHtml(form.tipoDocumento || 'DIPLOMA')}</div>
        <div class="custom-student-name">${escapeHtml(form.nombreAlumno || 'Nombre del Estudiante')}</div>
        <div class="custom-course-name">${escapeHtml(form.nombreCurso || 'Taller Artístico')}</div>
        <div class="custom-meta-text">${escapeHtml(form.horasLectivas || '')} &bull; ${escapeHtml(form.ciclo || '')}</div>
        <div class="custom-date">${escapeHtml(form.lugarFecha || '')}</div>
        <div class="custom-signatures">
          <div class="custom-sign">
            <span class="c-name">${escapeHtml(form.firmante1Nombre || '')}</span>
            <span class="c-cargo">${escapeHtml(form.firmante1Cargo || '')}</span>
          </div>
          <div class="custom-sign">
            <span class="c-name">${escapeHtml(form.firmante2Nombre || '')}</span>
            <span class="c-cargo">${escapeHtml(form.firmante2Cargo || '')}</span>
          </div>
        </div>
      </div>
    `
    : `
      <div class="diploma-frame">
        <div class="diploma-inner-frame">
          <div class="diploma-header">
            ${resolvedLogo ? `<img src="${escapeHtml(resolvedLogo)}" alt="Logo Casa de la Cultura" class="diploma-logo-img" />` : ''}
            <div class="diploma-inst-titles">
              <h4 class="inst-main-title">CASA DE LA CULTURA</h4>
              <span class="inst-sub-title">Heroica Ciudad de Tlaxiaco, Oaxaca</span>
              <span class="inst-motto">"Cuna de Historia, Arte y Tradición Mixteca"</span>
            </div>
          </div>

          <div class="diploma-doc-type">
            <h2>${escapeHtml(form.tipoDocumento || 'DIPLOMA')}</h2>
            <div class="doc-type-accent-line"></div>
          </div>

          <div class="diploma-award-text">
            <span>Otorga el presente reconocimiento a:</span>
          </div>

          <div class="diploma-student-name">
            ${escapeHtml(form.nombreAlumno || 'Nombre del Estudiante')}
          </div>

          <div class="diploma-statement">
            <p>${escapeHtml(form.textoReconocimiento || '')}</p>
            <div class="diploma-course-name">"${escapeHtml(form.nombreCurso || 'Taller de Expresión Cultural')}"</div>
            <p class="diploma-meta-line">
              Con una duración de <strong>${escapeHtml(form.horasLectivas || '')}</strong>, correspondiente al <strong>${escapeHtml(form.ciclo || '')}</strong>.
            </p>
          </div>

          <div class="diploma-location-date">
            <span>${escapeHtml(form.lugarFecha || '')}</span>
          </div>

          <div class="diploma-signatures-row">
            <div class="signature-column">
              <div class="signature-line"></div>
              <strong class="sign-name">${escapeHtml(form.firmante1Nombre || '')}</strong>
              <span class="sign-role">${escapeHtml(form.firmante1Cargo || '')}</span>
            </div>

            <div class="diploma-seal-center">
              <div class="seal-circle">
                <span class="seal-text">SELLO OFICIAL</span>
              </div>
            </div>

            <div class="signature-column">
              <div class="signature-line"></div>
              <strong class="sign-name">${escapeHtml(form.firmante2Nombre || '')}</strong>
              <span class="sign-role">${escapeHtml(form.firmante2Cargo || '')}</span>
            </div>
          </div>
        </div>
      </div>
    `

  return {
    title: `${form.tipoDocumento || 'Diploma'} - ${form.nombreAlumno || 'SIGEC'}`,
    styles,
    bodyHtml: `<section class="diploma-sheet">${innerContent}</section>`
  }
}
