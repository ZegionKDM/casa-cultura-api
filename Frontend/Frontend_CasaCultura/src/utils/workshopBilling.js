export const DEFAULT_COBRA_INSCRIPCION = true
export const DEFAULT_COSTO_INSCRIPCION = 300
export const DEFAULT_COSTO_MENSUALIDAD = 200
export const DEFAULT_COSTO_RECARGO = 150

export function formatCurrency(amount) {
  const num = Number(amount)
  const safe = Number.isFinite(num) ? num : 0
  return `$${safe.toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

export function formatMxn(amount) {
  return `${formatCurrency(amount)} MXN`
}

export function parseLocalDate(dateStr) {
  if (!dateStr) return null
  if (dateStr instanceof Date && !Number.isNaN(dateStr.getTime())) {
    return new Date(dateStr.getFullYear(), dateStr.getMonth(), dateStr.getDate())
  }
  const str = String(dateStr).slice(0, 10)
  const parts = str.split('-').map(Number)
  if (parts.length !== 3 || parts.some(Number.isNaN)) return null
  return new Date(parts[0], parts[1] - 1, parts[2])
}

export function formatIsoDate(date) {
  if (!date || Number.isNaN(date.getTime())) return ''
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export function getMonthName(baseDate, offsetMonths = 0) {
  const safeBase = baseDate instanceof Date && !Number.isNaN(baseDate.getTime())
    ? baseDate
    : new Date()
  const d = new Date(safeBase.getFullYear(), safeBase.getMonth() + offsetMonths, 1)
  const monthName = d.toLocaleDateString('es-MX', { month: 'long', year: 'numeric' })
  return monthName.charAt(0).toUpperCase() + monthName.slice(1)
}

/**
 * Calcula meses inclusivos entre fechaInicio y fechaFin.
 * Ej.: 2026-01-01 a 2026-06-30 => 6 meses.
 */
export function calculateDurationMonths(fechaInicio, fechaFin) {
  const start = parseLocalDate(fechaInicio)
  const end = parseLocalDate(fechaFin)
  if (!start || !end) return 6
  const diff = (end.getFullYear() - start.getFullYear()) * 12 + (end.getMonth() - start.getMonth()) + 1
  return Math.max(1, diff)
}

export function getOfferBillingConfig(oferta) {
  const cobraInscripcion =
    oferta?.cobraInscripcion !== undefined && oferta?.cobraInscripcion !== null
      ? Boolean(oferta.cobraInscripcion)
      : DEFAULT_COBRA_INSCRIPCION

  const rawInsc = oferta?.costoInscripcion
  const costoInscripcion = !cobraInscripcion
    ? 0
    : (rawInsc !== undefined && rawInsc !== null && rawInsc !== '' && Number.isFinite(Number(rawInsc)))
        ? Math.max(0, Number(rawInsc))
        : DEFAULT_COSTO_INSCRIPCION

  const rawMens = oferta?.costoMensualidad
  const costoMensualidad =
    rawMens !== undefined && rawMens !== null && rawMens !== '' && Number.isFinite(Number(rawMens))
      ? Math.max(0, Number(rawMens))
      : DEFAULT_COSTO_MENSUALIDAD

  const totalMonths = calculateDurationMonths(oferta?.fechaInicio, oferta?.fechaFin)
  const totalMensualidades = cobraInscripcion ? Math.max(0, totalMonths - 1) : totalMonths

  return {
    cobraInscripcion,
    costoInscripcion,
    costoMensualidad,
    totalMonths,
    totalMensualidades
  }
}

export function buildBillingSummary({
  fechaInicio,
  fechaFin,
  cobraInscripcion = DEFAULT_COBRA_INSCRIPCION,
  costoInscripcion = DEFAULT_COSTO_INSCRIPCION,
  costoMensualidad = DEFAULT_COSTO_MENSUALIDAD
}) {
  const totalMonths = calculateDurationMonths(fechaInicio, fechaFin)
  const mesLabel = totalMonths === 1 ? 'mes' : 'meses'
  const safeInsc = Math.max(0, Number(costoInscripcion) || 0)
  const safeMens = Math.max(0, Number(costoMensualidad) || 0)

  if (!cobraInscripcion) {
    const totalMensualidades = totalMonths
    const mensLabel = totalMensualidades === 1 ? 'mensualidad' : 'mensualidades'
    const verb = totalMensualidades === 1 ? 'cobrará' : 'cobrarán'
    const totalCiclo = totalMensualidades * safeMens
    return {
      totalMonths,
      totalMensualidades,
      totalCiclo,
      text: `Duración: ${totalMonths} ${mesLabel} → Se ${verb} ${totalMensualidades} ${mensLabel} de ${formatMxn(safeMens)}`
    }
  }

  const totalMensualidades = Math.max(0, totalMonths - 1)
  const mensLabel = totalMensualidades === 1 ? 'mensualidad' : 'mensualidades'
  const totalCiclo = safeInsc + totalMensualidades * safeMens
  const text = totalMensualidades === 0
    ? `Duración: 1 mes → Se cobrará 1 Inscripción (${formatMxn(safeInsc)})`
    : `Duración: ${totalMonths} ${mesLabel} → Se cobrará 1 Inscripción (${formatCurrency(safeInsc)}) + ${totalMensualidades} ${mensLabel} (${formatCurrency(safeMens)})`

  return {
    totalMonths,
    totalMensualidades,
    totalCiclo,
    text
  }
}

export function buildMensualidadSchedule({
  startDate,
  totalMonths,
  cobraInscripcion = DEFAULT_COBRA_INSCRIPCION,
  paidMensualidades = []
}) {
  const totalMensualidades = cobraInscripcion ? Math.max(0, totalMonths - 1) : Math.max(1, totalMonths)
  const startOffset = cobraInscripcion ? 1 : 0
  const paidPeriods = new Set(
    (paidMensualidades || [])
      .map(p => String(p?.periodo || '').trim().toLowerCase())
      .filter(Boolean)
  )

  const items = []
  let matchedByPeriod = 0

  for (let i = 0; i < totalMensualidades; i++) {
    const monthOffset = startOffset + i
    const periodo = getMonthName(startDate, monthOffset)
    const dueDate = new Date(startDate.getFullYear(), startDate.getMonth() + monthOffset, 1)
    const fechaVencimiento = formatIsoDate(dueDate)
    const isPaid = paidPeriods.has(periodo.toLowerCase())
    if (isPaid) matchedByPeriod++
    items.push({
      index: i,
      numero: i + 1,
      total: totalMensualidades,
      monthOffset,
      periodo,
      fechaVencimiento,
      dueDate,
      isPaid
    })
  }

  // Fallback si hubo pagos históricos con texto de periodo diferente al generado (p. ej. "2026-05")
  let remainingUnmatchedPaid = Math.max(0, (paidMensualidades || []).length - matchedByPeriod)
  if (remainingUnmatchedPaid > 0) {
    for (const item of items) {
      if (!item.isPaid && remainingUnmatchedPaid > 0) {
        item.isPaid = true
        remainingUnmatchedPaid--
      }
    }
  }

  return items
}

export function resolvePaymentAmount(pago, ofertas = [], grupos = [], inscripciones = []) {
  if (pago?.monto !== undefined && pago?.monto !== null && Number(pago.monto) > 0) {
    return Number(pago.monto)
  }
  const insc = (inscripciones || []).find(i => i.id === pago?.inscripcionId)
  const grp = insc ? (grupos || []).find(g => g.id === insc.grupoId) : null
  const ofr = grp ? (ofertas || []).find(o => o.id === grp.ofertaId) : null
  const billing = getOfferBillingConfig(ofr)

  if (pago?.tipoPago === 'INSCRIPCION') return billing.costoInscripcion
  if (pago?.tipoPago === 'MENSUALIDAD') return billing.costoMensualidad
  if (pago?.tipoPago === 'RECARGO') return DEFAULT_COSTO_RECARGO
  if (pago?.tipoPago === 'CURSO_VERANO') return 0
  return billing.costoMensualidad
}

export function analyzeEnrollmentPayments({
  inscripcion,
  alumno = null,
  grupo = null,
  oferta = null,
  curso = null,
  pagos = [],
  now = new Date()
}) {
  const currentYear = now.getFullYear()
  const currentMonth = now.getMonth()

  const alumnoNombre = inscripcion.alumno || (alumno
    ? `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim()
    : 'Alumno')
  const matricula = inscripcion.matricula || alumno?.matricula || ''
  const fotoUrl = alumno?.fotoUrl || inscripcion.fotoUrl || ''
  const nombreGrupo = grupo?.nombreGrupo || inscripcion.grupo || 'Grupo'
  const taller = curso?.nombre || grupo?.curso || 'Taller Cultural'
  const cursoId = curso?.id || oferta?.cursoId || ''

  const isVerano = Boolean(
    /verano/i.test(oferta?.tipo || '') ||
    /verano/i.test(curso?.nombre || '') ||
    /verano/i.test(grupo?.nombreGrupo || '') ||
    /verano/i.test(inscripcion.grupo || '')
  )

  const billing = getOfferBillingConfig(oferta)
  const { cobraInscripcion, costoInscripcion, costoMensualidad, totalMonths, totalMensualidades } = billing

  const enrollmentPagos = (pagos || []).filter(p => p.inscripcionId === inscripcion.id)
  const paidPagos = enrollmentPagos.filter(p => p.estado === 'PAGADO')
  const hasPaidInscripcion = paidPagos.some(p => p.tipoPago === 'INSCRIPCION')
  const paidMensualidadesList = paidPagos.filter(p => p.tipoPago === 'MENSUALIDAD')
  const paidMonthsCount = paidMensualidadesList.length

  const startDate =
    parseLocalDate(oferta?.fechaInicio) ||
    parseLocalDate(inscripcion.fechaInscripcion) ||
    new Date(currentYear, currentMonth, 1)
  const startDateStr = formatIsoDate(startDate)

  const schedule = buildMensualidadSchedule({
    startDate,
    totalMonths,
    cobraInscripcion,
    paidMensualidades: paidMensualidadesList
  })
  const nextUnpaidMensualidad = schedule.find(m => !m.isPaid) || null

  let elapsedTotalMonths = 0
  if (now >= startDate) {
    elapsedTotalMonths = Math.min(
      totalMonths,
      (now.getFullYear() - startDate.getFullYear()) * 12 + (now.getMonth() - startDate.getMonth()) + 1
    )
  }
  const elapsedMensualidades = cobraInscripcion
    ? Math.min(totalMensualidades, Math.max(0, elapsedTotalMonths - 1))
    : Math.min(totalMensualidades, elapsedTotalMonths)

  const itemResult = {
    id: inscripcion.id,
    alumnoId: inscripcion.alumnoId,
    alumno: alumnoNombre,
    matricula,
    fotoUrl,
    grupoId: inscripcion.grupoId,
    nombreGrupo,
    taller,
    cursoId,
    isVerano,
    cobraInscripcion,
    costoInscripcion,
    costoMensualidad,
    totalMonths,
    totalMensualidades,
    hasPaidInscripcion,
    paidMonthsCount,
    schedule,
    startDate,
    startDateStr,
    fechaInscripcion: inscripcion.fechaInscripcion,
    paidCount: paidPagos.length,
    apartado: 'PENDIENTES',
    statusCode: cobraInscripcion ? 'INSCRIPCION_PENDIENTE' : 'MENSUALIDAD_ATRASADA',
    statusLabel: cobraInscripcion ? 'Inscripción Pendiente' : 'Mensualidad Pendiente',
    conceptoDetalle: '',
    infoSubtexto: '',
    montoCalculado: 0,
    montoTexto: '',
    esCuotaFija: true,
    isHighlightedYellow: false,
    alertNotice: '',
    suggestedTipoPago: cobraInscripcion ? 'INSCRIPCION' : 'MENSUALIDAD',
    suggestedMonto: cobraInscripcion ? costoInscripcion : costoMensualidad,
    suggestedPeriodo: cobraInscripcion
      ? getMonthName(startDate, 0)
      : (nextUnpaidMensualidad?.periodo || getMonthName(startDate, 0)),
    nextDueDateString: cobraInscripcion
      ? startDateStr
      : (nextUnpaidMensualidad?.fechaVencimiento || startDateStr)
  }

  // CASE 1: CURSO DE VERANO (Pago único - monto libre)
  if (isVerano) {
    const hasPaidVerano = paidPagos.some(
      p => p.tipoPago === 'CURSO_VERANO' || p.tipoPago === 'INSCRIPCION' || (p.estado === 'PAGADO' && Number(p.monto) > 0)
    )
    if (hasPaidVerano) {
      const pago = paidPagos.find(p => p.tipoPago === 'CURSO_VERANO' || p.tipoPago === 'INSCRIPCION') || paidPagos[0]
      itemResult.apartado = 'AL_CORRIENTE'
      itemResult.statusCode = 'PAGADO_COMPLETO'
      itemResult.statusLabel = 'Pagado Completo'
      itemResult.conceptoDetalle = 'Curso de Verano (Pago Único)'
      itemResult.infoSubtexto = `Cuota única cubierta (${formatMxn(pago?.monto || 0)})`
      itemResult.montoTexto = 'Cubierto'
      itemResult.esCuotaFija = false
      itemResult.isHighlightedYellow = false
      itemResult.suggestedTipoPago = 'CURSO_VERANO'
      itemResult.suggestedMonto = ''
    } else {
      itemResult.apartado = 'PENDIENTES'
      itemResult.statusCode = 'PENDIENTE_VERANO'
      itemResult.statusLabel = 'Verano Pendiente'
      itemResult.conceptoDetalle = 'Curso de Verano (Pago Único)'
      itemResult.infoSubtexto = 'Cuota libre por acordar con el responsable'
      itemResult.montoTexto = 'Monto Libre'
      itemResult.esCuotaFija = false
      itemResult.montoCalculado = 0
      itemResult.suggestedTipoPago = 'CURSO_VERANO'
      itemResult.suggestedMonto = ''
      itemResult.suggestedPeriodo = oferta?.tipo || `Verano ${currentYear}`
      itemResult.nextDueDateString = startDateStr
    }
    return itemResult
  }

  // CASE 2: TALLER REGULAR CON INSCRIPCIÓN PENDIENTE
  if (cobraInscripcion && !hasPaidInscripcion) {
    const overdueMonths = Math.max(0, elapsedMensualidades - paidMonthsCount)
    itemResult.apartado = 'PENDIENTES'
    itemResult.statusCode = 'INSCRIPCION_PENDIENTE'
    itemResult.suggestedTipoPago = 'INSCRIPCION'
    itemResult.suggestedMonto = costoInscripcion
    itemResult.suggestedPeriodo = getMonthName(startDate, 0)
    itemResult.nextDueDateString = startDateStr

    if (overdueMonths > 0) {
      const totalAdeudo = costoInscripcion + overdueMonths * costoMensualidad
      itemResult.statusLabel = 'Inscripción y Mensualidad'
      itemResult.conceptoDetalle = `Inscripción + ${overdueMonths} ${overdueMonths === 1 ? 'mensualidad' : 'mensualidades'}`
      itemResult.infoSubtexto = `Falta pago de inscripción (${formatCurrency(costoInscripcion)}) y ${overdueMonths} mensualidad(es) de ${formatCurrency(costoMensualidad)}`
      itemResult.montoCalculado = totalAdeudo
      itemResult.montoTexto = formatMxn(totalAdeudo)
    } else {
      itemResult.statusLabel = 'Inscripción Pendiente'
      itemResult.conceptoDetalle = 'Inscripción del Taller'
      itemResult.infoSubtexto = `Cuota de inscripción (${formatMxn(costoInscripcion)}) para ${itemResult.suggestedPeriodo}`
      itemResult.montoCalculado = costoInscripcion
      itemResult.montoTexto = formatMxn(costoInscripcion)
    }
    itemResult.esCuotaFija = true
    return itemResult
  }

  // CASE 3: MENSUALIDADES ATRASADAS (con inscripción cubierta o sin inscripción)
  if (paidMonthsCount < elapsedMensualidades) {
    const overdueMonths = elapsedMensualidades - paidMonthsCount
    const totalAdeudo = overdueMonths * costoMensualidad
    const targetMonth = nextUnpaidMensualidad || {
      periodo: getMonthName(startDate, (cobraInscripcion ? 1 : 0) + paidMonthsCount),
      fechaVencimiento: formatIsoDate(
        new Date(startDate.getFullYear(), startDate.getMonth() + (cobraInscripcion ? 1 : 0) + paidMonthsCount, 1)
      )
    }

    itemResult.apartado = 'PENDIENTES'
    itemResult.statusCode = 'MENSUALIDAD_ATRASADA'
    itemResult.statusLabel = `Mensualidad Retrasada (${overdueMonths} ${overdueMonths === 1 ? 'mes' : 'meses'})`
    itemResult.conceptoDetalle = `Mensualidad de Taller (${overdueMonths} ${overdueMonths === 1 ? 'mes atrasado' : 'meses atrasados'})`
    itemResult.infoSubtexto = `${cobraInscripcion ? 'Inscripción cubierta' : 'Sin cuota de inscripción'}. Pagadas ${paidMonthsCount} de ${totalMensualidades} mensualidades (${formatCurrency(costoMensualidad)} c/u).`
    itemResult.montoCalculado = totalAdeudo
    itemResult.montoTexto = formatMxn(totalAdeudo)
    itemResult.esCuotaFija = true
    itemResult.suggestedTipoPago = 'MENSUALIDAD'
    itemResult.suggestedMonto = costoMensualidad
    itemResult.suggestedPeriodo = targetMonth.periodo
    itemResult.nextDueDateString = targetMonth.fechaVencimiento
    return itemResult
  }

  // CASE 4: CICLO PAGADO COMPLETO
  if (paidMonthsCount >= totalMensualidades) {
    itemResult.apartado = 'AL_CORRIENTE'
    itemResult.statusCode = 'PAGADO_COMPLETO'
    itemResult.statusLabel = 'Ciclo Pagado Completo'
    itemResult.conceptoDetalle = 'Taller Cubierto al 100%'
    itemResult.infoSubtexto = cobraInscripcion
      ? `Inscripción y todas las mensualidades pagadas (${paidMonthsCount}/${totalMensualidades})`
      : `Sin inscripción · Todas las mensualidades pagadas (${paidMonthsCount}/${totalMensualidades})`
    itemResult.montoTexto = 'Todo Cubierto'
    itemResult.esCuotaFija = false
    itemResult.isHighlightedYellow = false
    itemResult.suggestedTipoPago = 'MENSUALIDAD'
    itemResult.suggestedMonto = costoMensualidad
    return itemResult
  }

  // CASE 5: AL CORRIENTE / PRÓXIMO A VENCER (≤ 7 días)
  const targetMonth = nextUnpaidMensualidad || {
    periodo: getMonthName(startDate, (cobraInscripcion ? 1 : 0) + paidMonthsCount),
    dueDate: new Date(startDate.getFullYear(), startDate.getMonth() + (cobraInscripcion ? 1 : 0) + paidMonthsCount, 1),
    fechaVencimiento: formatIsoDate(
      new Date(startDate.getFullYear(), startDate.getMonth() + (cobraInscripcion ? 1 : 0) + paidMonthsCount, 1)
    )
  }
  const nextDueMonth = targetMonth.dueDate || parseLocalDate(targetMonth.fechaVencimiento)

  itemResult.apartado = 'AL_CORRIENTE'
  itemResult.nextDueDateString = targetMonth.fechaVencimiento
  itemResult.suggestedTipoPago = 'MENSUALIDAD'
  itemResult.suggestedMonto = costoMensualidad
  itemResult.suggestedPeriodo = targetMonth.periodo
  itemResult.montoTexto = formatMxn(costoMensualidad)
  itemResult.esCuotaFija = true

  const diffMs = nextDueMonth.getTime() - now.getTime()
  const diffDays = Math.ceil(diffMs / (1000 * 60 * 60 * 24))
  const formattedDue = nextDueMonth.toLocaleDateString('es-MX', { day: '2-digit', month: 'short', year: 'numeric' })

  if (diffDays <= 7) {
    itemResult.statusCode = 'PROXIMO_A_VENCER'
    itemResult.statusLabel = 'Próximo a Vencer'
    itemResult.conceptoDetalle = `Mensualidad de ${itemResult.suggestedPeriodo} (${paidMonthsCount}/${totalMensualidades} pagadas)`
    itemResult.infoSubtexto = `${cobraInscripcion ? 'Inscripción cubierta' : 'Sin inscripción'}. Próxima cuota mensual vence el ${formattedDue}.`
    itemResult.alertNotice = diffDays <= 0
      ? '¡Vence hoy o ya inició el nuevo periodo! Registrar el siguiente pago.'
      : `Faltan ${diffDays} día(s) (1 semana o menos). Requiere registrar el siguiente pago.`
    itemResult.isHighlightedYellow = true
  } else {
    itemResult.statusCode = 'AL_CORRIENTE'
    itemResult.statusLabel = 'Al Corriente'
    itemResult.conceptoDetalle = `Al corriente (${paidMonthsCount}/${totalMensualidades} mensualidades pagadas)`
    itemResult.infoSubtexto = `${cobraInscripcion ? '' : 'Sin inscripción · '}Próximo corte el ${formattedDue} (en ${diffDays} días)`
    itemResult.alertNotice = ''
    itemResult.isHighlightedYellow = false
  }

  return itemResult
}
