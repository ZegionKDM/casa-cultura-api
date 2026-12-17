import { getMexicoDateParts } from './academicCycle.js'
import { resolvePaymentAmount } from './workshopBilling.js'

export const SHORT_MONTHS_ES = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic']
export const FULL_MONTHS_ES = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
]

/**
 * Parsea fechas ISO (YYYY-MM-DD o YYYY-MM-DDTHH:mm:ss) sin desplazamiento de zona horaria UTC.
 */
export function parseRecordDate(value) {
  if (!value) return null
  const str = String(value).trim()
  const match = str.match(/^(\d{4})-(\d{2})-(\d{2})/)
  if (match) {
    const year = Number(match[1])
    const month = Number(match[2])
    const day = Number(match[3])
    if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
      return {
        year,
        month,
        monthIndex: month - 1,
        day,
        monthKey: `${year}-${String(month).padStart(2, '0')}`,
        isoDate: `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
      }
    }
  }
  const d = new Date(str)
  if (Number.isNaN(d.getTime())) return null
  const parts = getMexicoDateParts(d)
  return {
    year: parts.year,
    month: parts.month,
    monthIndex: parts.monthIndex,
    day: parts.day,
    monthKey: `${parts.year}-${String(parts.month).padStart(2, '0')}`,
    isoDate: parts.isoDate
  }
}

export function getPaymentRecordDate(pago) {
  return parseRecordDate(pago?.fechaPago || pago?.fechaVencimiento || pago?.createdAt)
}

export function getAvailableYears({ pagos = [], asistencias = [], referenceDate = new Date() } = {}) {
  const currentYear = getMexicoDateParts(referenceDate).year
  const years = new Set([currentYear])

  ;(pagos || []).forEach((p) => {
    const parsed = getPaymentRecordDate(p)
    if (parsed?.year >= 2000 && parsed.year <= currentYear + 5) {
      years.add(parsed.year)
    }
  })

  ;(asistencias || []).forEach((a) => {
    const parsed = parseRecordDate(a?.fecha || a?.horaRegistro)
    if (parsed?.year >= 2000 && parsed.year <= currentYear + 5) {
      years.add(parsed.year)
    }
  })

  return Array.from(years).sort((a, b) => b - a)
}

function lastDayOfMonth(year, month) {
  return new Date(year, month, 0).getDate()
}

/**
 * Construye una ventana temporal exacta:
 * - 'LAST_12_MONTHS': últimos 12 meses móviles hasta el mes actual (ej. Feb 2026 – Ene 2027).
 * - 'YEAR': año calendario completo (Ene YYYY – Dic YYYY).
 */
export function buildPeriodWindow({
  mode = 'LAST_12_MONTHS',
  selectedYear = null,
  referenceDate = new Date()
} = {}) {
  const nowParts = getMexicoDateParts(referenceDate)

  if (mode === 'YEAR') {
    const year = Number(selectedYear) || nowParts.year
    const months = Array.from({ length: 12 }, (_, idx) => {
      const m = idx + 1
      return {
        key: `${year}-${String(m).padStart(2, '0')}`,
        year,
        month: m,
        monthIndex: idx,
        shortName: SHORT_MONTHS_ES[idx],
        axisLabel: SHORT_MONTHS_ES[idx],
        yearTag: '',
        fullName: FULL_MONTHS_ES[idx],
        fullLabel: `${FULL_MONTHS_ES[idx]} ${year}`
      }
    })
    return {
      mode: 'YEAR',
      year,
      from: `${year}-01-01`,
      to: `${year}-12-31`,
      startKey: `${year}-01`,
      endKey: `${year}-12`,
      shortLabel: `Año ${year}`,
      label: `Histórico Anual ${year} (Ene – Dic ${year})`,
      subtitle: `Recaudación mensual del año ${year}`,
      months
    }
  }

  // Rolling 12 months ending at nowParts.year / nowParts.month
  const months = []
  for (let offset = 11; offset >= 0; offset -= 1) {
    let mIndex = nowParts.monthIndex - offset
    let yr = nowParts.year
    while (mIndex < 0) {
      mIndex += 12
      yr -= 1
    }
    const m = mIndex + 1
    months.push({
      key: `${yr}-${String(m).padStart(2, '0')}`,
      year: yr,
      month: m,
      monthIndex: mIndex,
      shortName: SHORT_MONTHS_ES[mIndex],
      axisLabel: SHORT_MONTHS_ES[mIndex],
      yearTag: '',
      fullName: FULL_MONTHS_ES[mIndex],
      fullLabel: `${FULL_MONTHS_ES[mIndex]} ${yr}`
    })
  }

  // Mark year transitions subtly on the X-axis when spanning 2 calendar years
  const spansMultipleYears = months[0].year !== months[months.length - 1].year
  if (spansMultipleYears) {
    months.forEach((m, idx) => {
      if (idx === 0 || m.month === 1) {
        m.yearTag = String(m.year).slice(-2)
      }
    })
  }

  const first = months[0]
  const last = months[months.length - 1]
  const endDay = Math.min(nowParts.day, lastDayOfMonth(last.year, last.month))
  const rangeText = `${first.shortName} ${first.year} – ${last.shortName} ${last.year}`

  return {
    mode: 'LAST_12_MONTHS',
    year: nowParts.year,
    from: `${first.year}-${String(first.month).padStart(2, '0')}-01`,
    to: `${last.year}-${String(last.month).padStart(2, '0')}-${String(endDay).padStart(2, '0')}`,
    startKey: first.key,
    endKey: last.key,
    shortLabel: rangeText,
    label: `Últimos 12 meses (${rangeText})`,
    subtitle: `Últimos 12 meses (${rangeText})`,
    months
  }
}

export function filterPaymentsByWindow(pagos = [], windowObj) {
  if (!windowObj) return pagos || []
  const allowedKeys = new Set((windowObj.months || []).map((m) => m.key))
  return (pagos || []).filter((p) => {
    const parsed = getPaymentRecordDate(p)
    if (!parsed) return false
    return allowedKeys.has(parsed.monthKey)
  })
}

export function filterAttendancesByWindow(asistencias = [], { from, to } = {}) {
  if (!from && !to) return asistencias || []
  return (asistencias || []).filter((a) => {
    const parsed = parseRecordDate(a?.fecha || a?.horaRegistro)
    if (!parsed) return false
    if (from && parsed.isoDate < from) return false
    if (to && parsed.isoDate > to) return false
    return true
  })
}

export function formatCurrencyMXN(amount) {
  return new Intl.NumberFormat('es-MX', {
    style: 'currency',
    currency: 'MXN',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  }).format(Number(amount) || 0)
}

export function computeFinancialSnapshot({
  cursos = [],
  ofertas = [],
  grupos = [],
  inscripciones = [],
  pagos = [],
  mode = 'LAST_12_MONTHS',
  selectedYear = null,
  referenceDate = new Date()
} = {}) {
  const windowObj = buildPeriodWindow({ mode, selectedYear, referenceDate })
  const availableYears = getAvailableYears({ pagos, referenceDate })
  const filteredPayments = filterPaymentsByWindow(pagos, windowObj)

  const getAmount = (p) =>
    resolvePaymentAmount(p, ofertas, grupos, inscripciones)

  // 1. Workshop stats (ingresos filtrados al periodo + alumnos inscritos activos)
  const workshopStats = (cursos || []).map((curso) => {
    const ofertaIds = (ofertas || [])
      .filter((o) => o.cursoId === curso.id)
      .map((o) => o.id)

    const matchedGroups = (grupos || []).filter(
      (g) =>
        (g.ofertaId && ofertaIds.includes(g.ofertaId)) ||
        g.cursoId === curso.id ||
        g.nombreCurso === curso.nombre
    )
    const groupIds = matchedGroups.map((g) => g.id)

    const enrollments = (inscripciones || []).filter((ins) => groupIds.includes(ins.grupoId))
    const enrollmentIds = enrollments.map((ins) => ins.id)

    const paidPayments = filteredPayments.filter(
      (p) => enrollmentIds.includes(p.inscripcionId) && p.estado === 'PAGADO'
    )
    const ingresos = paidPayments.reduce((acc, p) => acc + getAmount(p), 0)

    return {
      id: curso.id,
      nombre: curso.nombre,
      shortName: curso.nombre.length > 12 ? `${curso.nombre.slice(0, 10)}...` : curso.nombre,
      gruposCount: matchedGroups.length,
      alumnos: enrollments.length,
      ingresos,
      pagosCount: paidPayments.length
    }
  })

  // 2. Monthly line series aligned to the 12 buckets of the active window
  const bucketMap = new Map()
  windowObj.months.forEach((m) => {
    bucketMap.set(m.key, { ...m, total: 0, count: 0, paidCount: 0 })
  })

  filteredPayments.forEach((p) => {
    const parsed = getPaymentRecordDate(p)
    if (!parsed) return
    const bucket = bucketMap.get(parsed.monthKey)
    if (!bucket) return
    bucket.count += 1
    if (p.estado === 'PAGADO') {
      bucket.total += getAmount(p)
      bucket.paidCount += 1
    }
  })

  const monthlySeries = Array.from(bucketMap.values())

  // 3. Payment status donut distribution for the selected period
  const totalCount = filteredPayments.length
  const pagadosList = filteredPayments.filter((p) => p.estado === 'PAGADO')
  const pendientesList = filteredPayments.filter((p) => p.estado === 'PENDIENTE')
  const vencidosList = filteredPayments.filter((p) => p.estado === 'VENCIDO')

  const totalPaidRevenue = pagadosList.reduce((acc, p) => acc + getAmount(p), 0)
  const totalPendingAmount = [...pendientesList, ...vencidosList].reduce((acc, p) => acc + getAmount(p), 0)

  let paymentDistribution
  if (totalCount === 0) {
    paymentDistribution = {
      total: 0,
      pagados: 0,
      pendientes: 0,
      vencidos: 0,
      pagadosPct: 0,
      pendientesPct: 0,
      vencidosPct: 0,
      conicGradient: 'conic-gradient(var(--border-color, #e2e8f0) 0% 100%)'
    }
  } else {
    const pagadosPct = Math.round((pagadosList.length / totalCount) * 100)
    const pendientesPct = Math.round((pendientesList.length / totalCount) * 100)
    const vencidosPct = Math.max(0, 100 - pagadosPct - pendientesPct)
    const stop1 = pagadosPct
    const stop2 = pagadosPct + pendientesPct
    paymentDistribution = {
      total: totalCount,
      pagados: pagadosList.length,
      pendientes: pendientesList.length,
      vencidos: vencidosList.length,
      pagadosPct,
      pendientesPct,
      vencidosPct,
      conicGradient: `conic-gradient(#16a34a 0% ${stop1}%, #f59e0b ${stop1}% ${stop2}%, #ef4444 ${stop2}% 100%)`
    }
  }

  return {
    window: windowObj,
    availableYears,
    workshopStats,
    monthlySeries,
    paymentDistribution,
    totalPaidRevenue,
    totalPendingAmount,
    filteredPayments
  }
}
