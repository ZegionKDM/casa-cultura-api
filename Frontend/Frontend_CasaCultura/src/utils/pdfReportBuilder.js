import { getMexicoDateParts } from './academicCycle.js'
import { formatCurrencyMXN } from './financialAnalytics.js'

const PAGE_W = 612 // Letter width in pt (8.5in)
const PAGE_H = 792 // Letter height in pt (11in)
const MARGIN_X = 40
const CONTENT_W = PAGE_W - MARGIN_X * 2
const FOOTER_LIMIT_Y = 58

/**
 * Codifica texto Unicode a literal PDF en WinAnsiEncoding (100% ASCII seguro para xref).
 */
function encodePdfText(raw) {
  const str = String(raw ?? '')
  let out = ''
  for (let i = 0; i < str.length; i += 1) {
    const code = str.charCodeAt(i)
    if (code === 0x28 || code === 0x29 || code === 0x5c) {
      out += '\\' + str[i]
    } else if (code >= 0x20 && code <= 0x7e) {
      out += str[i]
    } else if (code >= 0xa0 && code <= 0xff) {
      out += '\\' + code.toString(8).padStart(3, '0')
    } else if (code === 0x2013) {
      out += '\\226' // en-dash
    } else if (code === 0x2014) {
      out += '\\227' // em-dash
    } else if (code === 0x2022) {
      out += '\\225' // bullet
    } else if (code === 0x2018 || code === 0x2019) {
      out += "'"
    } else if (code === 0x201c || code === 0x201d) {
      out += '"'
    } else {
      out += ' '
    }
  }
  return out
}

function truncateText(text, maxChars) {
  const str = String(text ?? '').trim()
  if (str.length <= maxChars) return str
  return `${str.slice(0, Math.max(1, maxChars - 3))}...`
}

function estimateTextWidth(text, fontSize, isBold = false) {
  const factor = isBold ? 0.56 : 0.52
  return String(text ?? '').length * fontSize * factor
}

function createPageCanvas() {
  return {
    ops: [],
    y: PAGE_H - 42
  }
}

function addRect(page, x, yBottom, w, h, fillRgb = null, strokeRgb = null, lineWidth = 0.6) {
  const parts = ['q']
  if (fillRgb) parts.push(`${fillRgb[0]} ${fillRgb[1]} ${fillRgb[2]} rg`)
  if (strokeRgb) {
    parts.push(`${lineWidth} w`)
    parts.push(`${strokeRgb[0]} ${strokeRgb[1]} ${strokeRgb[2]} RG`)
  }
  parts.push(`${x.toFixed(2)} ${yBottom.toFixed(2)} ${w.toFixed(2)} ${h.toFixed(2)} re`)
  if (fillRgb && strokeRgb) parts.push('B')
  else if (fillRgb) parts.push('f')
  else parts.push('S')
  parts.push('Q')
  page.ops.push(parts.join(' '))
}

function addLine(page, x1, y1, x2, y2, strokeRgb = [0.85, 0.88, 0.92], lineWidth = 0.7) {
  page.ops.push(
    `q ${lineWidth} w ${strokeRgb[0]} ${strokeRgb[1]} ${strokeRgb[2]} RG ${x1.toFixed(2)} ${y1.toFixed(2)} m ${x2.toFixed(2)} ${y2.toFixed(2)} l S Q`
  )
}

function addText(page, text, x, y, { font = 'F1', size = 10, color = [0.1, 0.14, 0.22], align = 'left', maxWidth = null } = {}) {
  const safe = String(text ?? '')
  const isBold = font === 'F2'
  let drawX = x
  if (align === 'right' && maxWidth != null) {
    drawX = x + maxWidth - estimateTextWidth(safe, size, isBold)
  } else if (align === 'center' && maxWidth != null) {
    drawX = x + Math.max(0, (maxWidth - estimateTextWidth(safe, size, isBold)) / 2)
  }
  page.ops.push(
    `BT /${font} ${size} Tf ${color[0]} ${color[1]} ${color[2]} rg 1 0 0 1 ${drawX.toFixed(2)} ${y.toFixed(2)} Tm (${encodePdfText(safe)}) Tj ET`
  )
}

/**
 * Construye el documento PDF 1.4 binario estructurado con encabezados, indicadores globales,
 * resumen y tabla de asistencias por taller, resumen financiero/cobros y pie de página paginado.
 */
export function buildInstitutionalReportPdfBytes(report = {}) {
  const nowParts = getMexicoDateParts(report.generatedAt || new Date())
  const generatedLabel = report.generatedLabel || nowParts.formattedDateTime
  const periodLabel = report.periodLabel || 'Últimos 12 meses'
  const dateRangeLabel = report.from && report.to ? `${report.from} a ${report.to}` : periodLabel

  const globalIndicators = report.globalIndicators || {}
  const attendanceMetrics = report.attendanceMetrics || {}
  const attendanceByWorkshop = Array.isArray(report.attendanceByWorkshop) ? report.attendanceByWorkshop : []
  const financial = report.financial || {}
  const workshopFinancials = Array.isArray(financial.workshopStats) ? financial.workshopStats : []
  const monthlySeries = Array.isArray(financial.monthlySeries) ? financial.monthlySeries : []
  const paymentDistribution = financial.paymentDistribution || {
    total: 0, pagados: 0, pendientes: 0, vencidos: 0, pagadosPct: 0, pendientesPct: 0, vencidosPct: 0
  }

  const pages = []
  let page = createPageCanvas()
  pages.push(page)

  function ensureSpace(neededHeight, repeatSectionTitle = null) {
    if (page.y - neededHeight < FOOTER_LIMIT_Y) {
      page = createPageCanvas()
      pages.push(page)
      // Subtle continuation header on subsequent pages
      addRect(page, 0, PAGE_H - 36, PAGE_W, 36, [0.50, 0.08, 0.21])
      addText(page, 'CASA DE LA CULTURA DE TLAXIACO · SIGEC TLAXIACO', MARGIN_X, PAGE_H - 23, {
        font: 'F2', size: 9.5, color: [1, 1, 1]
      })
      addText(page, periodLabel, PAGE_W - MARGIN_X - 220, PAGE_H - 23, {
        font: 'F1', size: 8.5, color: [0.97, 0.89, 0.91], align: 'right', maxWidth: 220
      })
      page.y = PAGE_H - 56
      if (repeatSectionTitle) {
        drawSectionHeading(repeatSectionTitle)
      }
    }
  }

  function drawSectionHeading(title) {
    ensureSpace(34)
    addRect(page, MARGIN_X, page.y - 16, 4, 15, [0.50, 0.08, 0.21])
    addText(page, title, MARGIN_X + 10, page.y - 12, {
      font: 'F2', size: 11.5, color: [0.11, 0.15, 0.24]
    })
    addLine(page, MARGIN_X, page.y - 20, PAGE_W - MARGIN_X, page.y - 20, [0.85, 0.88, 0.93], 0.8)
    page.y -= 30
  }

  function drawTable(columns, rows, sectionRepeatTitle) {
    const headerH = 22
    const rowH = 19

    function renderHeader() {
      addRect(page, MARGIN_X, page.y - headerH, CONTENT_W, headerH, [0.15, 0.20, 0.33])
      let cx = MARGIN_X
      for (const col of columns) {
        addText(page, col.label, cx + 6, page.y - 14.5, {
          font: 'F2',
          size: 8.5,
          color: [1, 1, 1],
          align: col.align || 'left',
          maxWidth: col.width - 12
        })
        cx += col.width
      }
      page.y -= headerH
    }

    ensureSpace(headerH + rowH + 8, sectionRepeatTitle)
    renderHeader()

    if (!rows.length) {
      addRect(page, MARGIN_X, page.y - rowH, CONTENT_W, rowH, [0.98, 0.98, 0.99], [0.88, 0.90, 0.94], 0.5)
      addText(page, 'Sin registros disponibles para el periodo seleccionado.', MARGIN_X + 8, page.y - 13, {
        font: 'F1', size: 8.5, color: [0.42, 0.47, 0.56]
      })
      page.y -= rowH + 8
      return
    }

    rows.forEach((row, rIdx) => {
      if (page.y - rowH < FOOTER_LIMIT_Y) {
        page = createPageCanvas()
        pages.push(page)
        addRect(page, 0, PAGE_H - 36, PAGE_W, 36, [0.50, 0.08, 0.21])
        addText(page, 'CASA DE LA CULTURA DE TLAXIACO · SIGEC TLAXIACO', MARGIN_X, PAGE_H - 23, {
          font: 'F2', size: 9.5, color: [1, 1, 1]
        })
        addText(page, periodLabel, PAGE_W - MARGIN_X - 220, PAGE_H - 23, {
          font: 'F1', size: 8.5, color: [0.97, 0.89, 0.91], align: 'right', maxWidth: 220
        })
        page.y = PAGE_H - 56
        if (sectionRepeatTitle) drawSectionHeading(`${sectionRepeatTitle} (cont.)`)
        renderHeader()
      }

      const isTotal = Boolean(row.__isTotal)
      const bg = isTotal
        ? [0.93, 0.95, 0.99]
        : (rIdx % 2 === 0 ? [1, 1, 1] : [0.97, 0.98, 0.99])
      addRect(page, MARGIN_X, page.y - rowH, CONTENT_W, rowH, bg, [0.89, 0.91, 0.95], 0.45)

      let cx = MARGIN_X
      columns.forEach((col) => {
        const val = truncateText(row[col.key] ?? '-', col.maxChars || 36)
        addText(page, val, cx + 6, page.y - 13, {
          font: isTotal || col.bold ? 'F2' : 'F1',
          size: 8.3,
          color: isTotal ? [0.11, 0.15, 0.25] : [0.18, 0.22, 0.30],
          align: col.align || 'left',
          maxWidth: col.width - 12
        })
        cx += col.width
      })
      page.y -= rowH
    })

    page.y -= 12
  }

  // =========================================================================
  // 1. ENCABEZADO INSTITUCIONAL (PÁGINA 1)
  // =========================================================================
  addRect(page, 0, PAGE_H - 84, PAGE_W, 84, [0.50, 0.08, 0.21])
  addText(page, 'CASA DE LA CULTURA DE TLAXIACO · SIGEC TLAXIACO', MARGIN_X, PAGE_H - 28, {
    font: 'F2', size: 13.5, color: [1, 1, 1]
  })
  addText(page, 'Informe Analítico de Asistencias, Permanencia y Cobros', MARGIN_X, PAGE_H - 46, {
    font: 'F1', size: 10.5, color: [0.98, 0.91, 0.93]
  })
  addText(page, `Periodo evaluado: ${periodLabel} (${dateRangeLabel})`, MARGIN_X, PAGE_H - 64, {
    font: 'F2', size: 8.8, color: [1, 1, 1]
  })
  addText(page, `Generado: ${generatedLabel}`, PAGE_W - MARGIN_X - 200, PAGE_H - 64, {
    font: 'F1', size: 8.3, color: [0.96, 0.86, 0.89], align: 'right', maxWidth: 200
  })

  page.y = PAGE_H - 104

  // =========================================================================
  // 2. INDICADORES GLOBALES DE LA INSTITUCIÓN
  // =========================================================================
  drawSectionHeading('1. Indicadores Globales de la Institución')
  ensureSpace(64)

  const kpiGap = 12
  const kpiW = (CONTENT_W - kpiGap * 2) / 3
  const kpiH = 54
  const globalCards = [
    {
      label: 'Padrón Estudiantil',
      value: `${globalIndicators.alumnosCount ?? 0} alumnos`,
      sub: `${globalIndicators.cursosCount ?? 0} talleres · ${globalIndicators.gruposCount ?? 0} grupos`,
      accent: [0.39, 0.40, 0.95]
    },
    {
      label: 'Control de Asistencias',
      value: `${globalIndicators.asistenciasCount ?? 0} registros`,
      sub: `${globalIndicators.presentesPct ?? 0}% asistencia registrada`,
      accent: [0.06, 0.65, 0.45]
    },
    {
      label: 'Plantilla Docente',
      value: `${globalIndicators.docentesCount ?? 0} instructores`,
      sub: 'Plantilla activa de talleristas',
      accent: [0.85, 0.47, 0.02]
    }
  ]

  globalCards.forEach((card, idx) => {
    const x = MARGIN_X + idx * (kpiW + kpiGap)
    addRect(page, x, page.y - kpiH, kpiW, kpiH, [0.98, 0.99, 1.0], [0.86, 0.89, 0.94], 0.7)
    addRect(page, x, page.y - kpiH, 4, kpiH, card.accent)
    addText(page, card.label, x + 11, page.y - 15, { font: 'F2', size: 8.5, color: [0.38, 0.44, 0.54] })
    addText(page, card.value, x + 11, page.y - 31, { font: 'F2', size: 12.5, color: [0.09, 0.13, 0.22] })
    addText(page, truncateText(card.sub, 32), x + 11, page.y - 45, { font: 'F1', size: 7.8, color: [0.45, 0.50, 0.59] })
  })
  page.y -= kpiH + 18

  // =========================================================================
  // 3. RESUMEN DE ASISTENCIAS Y PERMANENCIA POR TALLER
  // =========================================================================
  drawSectionHeading('2. Resumen de Asistencias y Permanencia por Taller')
  ensureSpace(76)

  const attGap = 10
  const attW = (CONTENT_W - attGap * 3) / 4
  const attH = 46
  const attBoxes = [
    { label: 'Total Evaluado', val: `${attendanceMetrics.total ?? 0}`, sub: 'Registros del periodo', accent: [0.39, 0.40, 0.95] },
    { label: 'Asistencias', val: `${attendanceMetrics.presentes ?? 0}`, sub: `${attendanceMetrics.presentesPct ?? 0}% presentes`, accent: [0.09, 0.64, 0.29] },
    { label: 'Retardos', val: `${attendanceMetrics.retardos ?? 0}`, sub: `${attendanceMetrics.retardosPct ?? 0}% con retardo`, accent: [0.90, 0.56, 0.04] },
    { label: 'Faltas', val: `${attendanceMetrics.faltas ?? 0}`, sub: `${attendanceMetrics.faltasPct ?? 0}% inasistencias`, accent: [0.86, 0.15, 0.15] }
  ]

  attBoxes.forEach((b, idx) => {
    const x = MARGIN_X + idx * (attW + attGap)
    addRect(page, x, page.y - attH, attW, attH, [0.99, 0.99, 1.0], [0.87, 0.90, 0.94], 0.6)
    addRect(page, x, page.y - 3, attW, 3, b.accent)
    addText(page, b.label, x + 8, page.y - 15, { font: 'F2', size: 8, color: [0.40, 0.45, 0.55] })
    addText(page, b.val, x + 8, page.y - 29, { font: 'F2', size: 12, color: [0.09, 0.13, 0.22] })
    addText(page, b.sub, x + 8, page.y - 40, { font: 'F1', size: 7.5, color: [0.46, 0.51, 0.60] })
  })
  page.y -= attH + 10

  // Visual proportional attendance bar
  const barH = 8
  addRect(page, MARGIN_X, page.y - barH, CONTENT_W, barH, [0.91, 0.93, 0.96])
  const pW = (CONTENT_W * (attendanceMetrics.presentesPct || 0)) / 100
  const lW = (CONTENT_W * (attendanceMetrics.retardosPct || 0)) / 100
  const aW = Math.max(0, CONTENT_W - pW - lW)
  if ((attendanceMetrics.total || 0) > 0) {
    if (pW > 0) addRect(page, MARGIN_X, page.y - barH, pW, barH, [0.09, 0.64, 0.29])
    if (lW > 0) addRect(page, MARGIN_X + pW, page.y - barH, lW, barH, [0.95, 0.62, 0.05])
    if (aW > 0) addRect(page, MARGIN_X + pW + lW, page.y - barH, aW, barH, [0.90, 0.22, 0.22])
  }
  page.y -= barH + 12

  drawTable(
    [
      { key: 'nombre', label: 'Taller Cultural', width: 202, maxChars: 34, bold: true },
      { key: 'total', label: 'Clases Reg.', width: 70, align: 'right', maxChars: 10 },
      { key: 'presentCount', label: 'Presentes', width: 65, align: 'right', maxChars: 10 },
      { key: 'lateCount', label: 'Retardos', width: 65, align: 'right', maxChars: 10 },
      { key: 'absentCount', label: 'Faltas', width: 58, align: 'right', maxChars: 10 },
      { key: 'rateText', label: 'Índice Asist.', width: 72, align: 'right', maxChars: 10, bold: true }
    ],
    attendanceByWorkshop.map((w) => ({
      nombre: w.nombre,
      total: String(w.total ?? 0),
      presentCount: String(w.presentCount ?? 0),
      lateCount: String(w.lateCount ?? 0),
      absentCount: String(w.absentCount ?? 0),
      rateText: `${w.rate ?? 0}%`
    })),
    '2. Asistencia y Permanencia por Taller'
  )

  // =========================================================================
  // 4. RESUMEN FINANCIERO / COBROS DEL PERIODO
  // =========================================================================
  drawSectionHeading('3. Resumen Financiero y Cobros del Periodo')
  ensureSpace(64)

  const finCards = [
    {
      label: 'Recaudación Total del Periodo',
      value: `${formatCurrencyMXN(financial.totalPaidRevenue || 0)} MXN`,
      sub: `${paymentDistribution.pagados} pagos liquidados`,
      accent: [0.09, 0.64, 0.29]
    },
    {
      label: 'Estado de Cobros',
      value: `${paymentDistribution.pagadosPct}% Al corriente`,
      sub: `${paymentDistribution.pendientes} pend. · ${paymentDistribution.vencidos} vencidos`,
      accent: [0.39, 0.40, 0.95]
    },
    {
      label: 'Saldo Pendiente / Vencido',
      value: `${formatCurrencyMXN(financial.totalPendingAmount || 0)} MXN`,
      sub: `${paymentDistribution.total} movimientos en periodo`,
      accent: [0.86, 0.15, 0.15]
    }
  ]

  finCards.forEach((card, idx) => {
    const x = MARGIN_X + idx * (kpiW + kpiGap)
    addRect(page, x, page.y - kpiH, kpiW, kpiH, [0.98, 0.99, 1.0], [0.86, 0.89, 0.94], 0.7)
    addRect(page, x, page.y - kpiH, 4, kpiH, card.accent)
    addText(page, card.label, x + 11, page.y - 15, { font: 'F2', size: 8.2, color: [0.38, 0.44, 0.54] })
    addText(page, truncateText(card.value, 22), x + 11, page.y - 31, { font: 'F2', size: 11.2, color: [0.09, 0.13, 0.22] })
    addText(page, truncateText(card.sub, 32), x + 11, page.y - 45, { font: 'F1', size: 7.8, color: [0.45, 0.50, 0.59] })
  })
  page.y -= kpiH + 14

  // 4A. Ingresos por Taller
  drawTable(
    [
      { key: 'nombre', label: 'Ingresos por Taller Cultural', width: 222, maxChars: 38, bold: true },
      { key: 'gruposCount', label: 'Grupos', width: 65, align: 'right', maxChars: 8 },
      { key: 'alumnos', label: 'Inscritos', width: 65, align: 'right', maxChars: 8 },
      { key: 'pagosCount', label: 'Pagos', width: 60, align: 'right', maxChars: 8 },
      { key: 'ingresosText', label: 'Recaudación MXN', width: 120, align: 'right', maxChars: 18, bold: true }
    ],
    [
      ...workshopFinancials.map((w) => ({
        nombre: w.nombre,
        gruposCount: String(w.gruposCount ?? 0),
        alumnos: String(w.alumnos ?? 0),
        pagosCount: String(w.pagosCount ?? 0),
        ingresosText: formatCurrencyMXN(w.ingresos || 0)
      })),
      ...(workshopFinancials.length > 0
        ? [{
            __isTotal: true,
            nombre: 'TOTAL RECAUDADO POR TALLERES',
            gruposCount: String(workshopFinancials.reduce((s, w) => s + (w.gruposCount || 0), 0)),
            alumnos: String(workshopFinancials.reduce((s, w) => s + (w.alumnos || 0), 0)),
            pagosCount: String(workshopFinancials.reduce((s, w) => s + (w.pagosCount || 0), 0)),
            ingresosText: formatCurrencyMXN(workshopFinancials.reduce((s, w) => s + (w.ingresos || 0), 0))
          }]
        : [])
    ],
    '3. Ingresos por Taller'
  )

  // 4B. Recaudación Mensual del Periodo
  drawTable(
    [
      { key: 'fullLabel', label: 'Recaudación Mensual (Mes / Año)', width: 232, maxChars: 34, bold: true },
      { key: 'paidCount', label: 'Pagos Cobrados', width: 95, align: 'right', maxChars: 10 },
      { key: 'count', label: 'Total Mov.', width: 85, align: 'right', maxChars: 10 },
      { key: 'totalText', label: 'Monto Recaudado MXN', width: 120, align: 'right', maxChars: 18, bold: true }
    ],
    [
      ...monthlySeries.map((m) => ({
        fullLabel: m.fullLabel || m.shortName,
        paidCount: String(m.paidCount ?? 0),
        count: String(m.count ?? 0),
        totalText: formatCurrencyMXN(m.total || 0)
      })),
      ...(monthlySeries.length > 0
        ? [{
            __isTotal: true,
            fullLabel: `TOTAL PERIODO (${periodLabel})`,
            paidCount: String(monthlySeries.reduce((s, m) => s + (m.paidCount || 0), 0)),
            count: String(monthlySeries.reduce((s, m) => s + (m.count || 0), 0)),
            totalText: formatCurrencyMXN(monthlySeries.reduce((s, m) => s + (m.total || 0), 0))
          }]
        : [])
    ],
    '3. Recaudación Mensual'
  )

  // =========================================================================
  // 5. PIE DE PÁGINA EN TODAS LAS PÁGINAS CON PAGINACIÓN
  // =========================================================================
  const totalPages = pages.length
  pages.forEach((p, idx) => {
    const pageNum = idx + 1
    addLine(p, MARGIN_X, 42, PAGE_W - MARGIN_X, 42, [0.84, 0.87, 0.92], 0.7)
    addText(p, 'Casa de la Cultura de Tlaxiaco · SIGEC Tlaxiaco — Documento Oficial de Control', MARGIN_X, 28, {
      font: 'F1', size: 7.8, color: [0.46, 0.51, 0.60]
    })
    addText(p, `Página ${pageNum} de ${totalPages}`, PAGE_W - MARGIN_X - 110, 28, {
      font: 'F2', size: 8, color: [0.30, 0.36, 0.46], align: 'right', maxWidth: 110
    })
  })

  // =========================================================================
  // 6. ENSAMBLAJE BINARIO PDF 1.4 CON XREF EXACTO
  // =========================================================================
  // Objects:
  // 1: Catalog
  // 2: Pages
  // 3: Font F1 (Helvetica / WinAnsiEncoding)
  // 4: Font F2 (Helvetica-Bold / WinAnsiEncoding)
  // 5.. : pairs of (Content stream, Page object)
  const objects = []
  const pageObjNums = []

  const firstDynamicObj = 5
  pages.forEach((_, idx) => {
    const pageObjNum = firstDynamicObj + idx * 2 + 1
    pageObjNums.push(pageObjNum)
  })

  objects.push({ num: 1, body: '<< /Type /Catalog /Pages 2 0 R >>' })
  objects.push({
    num: 2,
    body: `<< /Type /Pages /Kids [${pageObjNums.map((n) => `${n} 0 R`).join(' ')}] /Count ${pages.length} >>`
  })
  objects.push({
    num: 3,
    body: '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>'
  })
  objects.push({
    num: 4,
    body: '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>'
  })

  pages.forEach((p, idx) => {
    const contentObjNum = firstDynamicObj + idx * 2
    const pageObjNum = contentObjNum + 1
    const stream = p.ops.join('\n')
    objects.push({
      num: contentObjNum,
      body: `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`
    })
    objects.push({
      num: pageObjNum,
      body: `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${PAGE_W} ${PAGE_H}] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents ${contentObjNum} 0 R >>`
    })
  })

  let pdf = '%PDF-1.4\n'
  const offsets = [0]

  for (const obj of objects) {
    offsets[obj.num] = pdf.length
    pdf += `${obj.num} 0 obj\n${obj.body}\nendobj\n`
  }

  const xrefOffset = pdf.length
  pdf += `xref\n0 ${objects.length + 1}\n`
  pdf += '0000000000 65535 f \n'
  for (let n = 1; n <= objects.length; n += 1) {
    pdf += `${String(offsets[n]).padStart(10, '0')} 00000 n \n`
  }

  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`

  const bytes = new Uint8Array(pdf.length)
  for (let i = 0; i < pdf.length; i += 1) {
    bytes[i] = pdf.charCodeAt(i) & 0xff
  }
  return bytes
}

export function downloadInstitutionalReportPdf(report = {}, filename = '') {
  const bytes = buildInstitutionalReportPdfBytes(report)
  const blob = new Blob([bytes], { type: 'application/pdf' })
  const safeName = filename || `informe_sigec_${String(report.periodSlug || 'ultimos_12_meses').replace(/[^a-zA-Z0-9_-]/g, '_')}.pdf`

  if (typeof window !== 'undefined' && typeof document !== 'undefined' && typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function') {
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = safeName
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  }

  return { blob, bytes, filename: safeName }
}
