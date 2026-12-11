import { describe, it, expect } from 'vitest'
import {
  analyzeEnrollmentPayments,
  buildBillingSummary,
  buildMensualidadSchedule,
  calculateDurationMonths,
  resolvePaymentAmount
} from '../../../utils/workshopBilling.js'

describe('Reglas de Clasificación y Tarifas Dinámicas por Taller', () => {
  const baseAlumno = {
    id: 10,
    nombre: 'María',
    apellidoPaterno: 'López',
    apellidoMaterno: 'Cruz',
    matricula: 'ALU-2026-0001'
  }
  const baseCurso = { id: 1, nombre: 'Pintura Infantil' }
  const baseGrupo = { id: 100, ofertaId: 50, nombreGrupo: 'Grupo A' }
  const baseInscripcion = {
    id: 500,
    alumnoId: 10,
    grupoId: 100,
    fechaInscripcion: '2026-01-01',
    estado: 'ACTIVA'
  }

  it('calcula duración inclusiva en meses correctamente (Ene-Jun = 6 meses)', () => {
    expect(calculateDurationMonths('2026-01-01', '2026-06-30')).toBe(6)
    expect(calculateDurationMonths('2026-03-01', '2026-05-31')).toBe(3)
    expect(calculateDurationMonths('2026-01-01', '2026-01-31')).toBe(1)
  })

  it('genera resumen claro cuando SÍ cobra inscripción ($300 + 5 mensualidades de $200)', () => {
    const summary = buildBillingSummary({
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: true,
      costoInscripcion: 300,
      costoMensualidad: 200
    })
    expect(summary.totalMonths).toBe(6)
    expect(summary.totalMensualidades).toBe(5)
    expect(summary.totalCiclo).toBe(1300)
    expect(summary.text).toContain('Duración: 6 meses')
    expect(summary.text).toContain('1 Inscripción ($300.00)')
    expect(summary.text).toContain('5 mensualidades ($200.00)')
  })

  it('genera resumen claro cuando NO cobra inscripción (6 mensualidades de $200)', () => {
    const summary = buildBillingSummary({
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: false,
      costoInscripcion: 0,
      costoMensualidad: 200
    })
    expect(summary.totalMonths).toBe(6)
    expect(summary.totalMensualidades).toBe(6)
    expect(summary.totalCiclo).toBe(1200)
    expect(summary.text).toContain('Duración: 6 meses')
    expect(summary.text).toContain('6 mensualidades de $200.00 MXN')
  })

  it('taller CON inscripción pendiente calcula adeudo dinámico ($300) y 5 mensualidades restantes', () => {
    const oferta = {
      id: 50,
      cursoId: 1,
      tipo: 'SEMESTRAL',
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: true,
      costoInscripcion: 300,
      costoMensualidad: 200
    }
    const res = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta,
      curso: baseCurso,
      pagos: [],
      now: new Date(2026, 0, 10)
    })

    expect(res.apartado).toBe('PENDIENTES')
    expect(res.statusCode).toBe('INSCRIPCION_PENDIENTE')
    expect(res.suggestedTipoPago).toBe('INSCRIPCION')
    expect(res.suggestedMonto).toBe(300)
    expect(res.montoCalculado).toBe(300)
    expect(res.totalMensualidades).toBe(5)
    expect(res.schedule).toHaveLength(5)
    expect(res.nextDueDateString).toBe('2026-01-01')
  })

  it('taller CON inscripción pagada en enero fija el próximo corte al 1 de febrero con cuota de $200', () => {
    const oferta = {
      id: 50,
      cursoId: 1,
      tipo: 'SEMESTRAL',
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: true,
      costoInscripcion: 300,
      costoMensualidad: 200
    }
    const res = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta,
      curso: baseCurso,
      pagos: [
        { id: 1, inscripcionId: 500, tipoPago: 'INSCRIPCION', monto: 300, estado: 'PAGADO', periodo: 'Enero 2026' }
      ],
      now: new Date(2026, 0, 10)
    })

    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('AL_CORRIENTE')
    expect(res.suggestedTipoPago).toBe('MENSUALIDAD')
    expect(res.suggestedMonto).toBe(200)
    expect(res.nextDueDateString).toBe('2026-02-01')
    expect(res.isHighlightedYellow).toBe(false)
  })

  it('taller SIN inscripción NO exige inscripción, genera 6 mensualidades y sugiere MENSUALIDAD de $200 desde el mes 1', () => {
    const oferta = {
      id: 50,
      cursoId: 1,
      tipo: 'SEMESTRAL',
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: false,
      costoInscripcion: 0,
      costoMensualidad: 200
    }
    const res = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta,
      curso: baseCurso,
      pagos: [],
      now: new Date(2026, 0, 10)
    })

    expect(res.cobraInscripcion).toBe(false)
    expect(res.totalMensualidades).toBe(6)
    expect(res.schedule).toHaveLength(6)
    expect(res.statusCode).toBe('MENSUALIDAD_ATRASADA')
    expect(res.suggestedTipoPago).toBe('MENSUALIDAD')
    expect(res.suggestedMonto).toBe(200)
    expect(res.montoCalculado).toBe(200)
    expect(res.nextDueDateString).toBe('2026-01-01')
  })

  it('taller SIN inscripción con 1a mensualidad pagada y 5 días antes del 2o corte muestra alerta amarilla con tarifa personalizada ($250)', () => {
    const oferta = {
      id: 50,
      cursoId: 1,
      tipo: 'SEMESTRAL',
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: false,
      costoInscripcion: 0,
      costoMensualidad: 250
    }
    const res = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta,
      curso: baseCurso,
      pagos: [
        { id: 1, inscripcionId: 500, tipoPago: 'MENSUALIDAD', monto: 250, estado: 'PAGADO', periodo: 'Enero 2026' }
      ],
      now: new Date(2026, 0, 27) // 5 días antes del 1 de febrero
    })

    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('PROXIMO_A_VENCER')
    expect(res.isHighlightedYellow).toBe(true)
    expect(res.suggestedMonto).toBe(250)
    expect(res.nextDueDateString).toBe('2026-02-01')
  })

  it('marca ciclo completo al cubrir las 6 mensualidades en taller sin inscripción y las 5 en taller con inscripción', () => {
    const ofertaSin = {
      id: 50,
      cursoId: 1,
      tipo: 'SEMESTRAL',
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30',
      cobraInscripcion: false,
      costoInscripcion: 0,
      costoMensualidad: 200
    }
    const pagos6 = Array.from({ length: 6 }, (_, idx) => ({
      id: idx + 1,
      inscripcionId: 500,
      tipoPago: 'MENSUALIDAD',
      monto: 200,
      estado: 'PAGADO'
    }))

    const resSin = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta: ofertaSin,
      curso: baseCurso,
      pagos: pagos6,
      now: new Date(2026, 5, 15)
    })
    expect(resSin.statusCode).toBe('PAGADO_COMPLETO')

    const ofertaCon = { ...ofertaSin, cobraInscripcion: true, costoInscripcion: 300 }
    const pagosCon = [
      { id: 1, inscripcionId: 500, tipoPago: 'INSCRIPCION', monto: 300, estado: 'PAGADO' },
      ...Array.from({ length: 5 }, (_, idx) => ({
        id: idx + 2,
        inscripcionId: 500,
        tipoPago: 'MENSUALIDAD',
        monto: 200,
        estado: 'PAGADO'
      }))
    ]
    const resCon = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta: ofertaCon,
      curso: baseCurso,
      pagos: pagosCon,
      now: new Date(2026, 5, 15)
    })
    expect(resCon.statusCode).toBe('PAGADO_COMPLETO')
  })

  it('asigna a Pendientes con monto libre para curso de verano pendiente', () => {
    const ofertaVerano = {
      id: 50,
      cursoId: 1,
      tipo: 'CURSO DE VERANO',
      fechaInicio: '2026-07-01',
      fechaFin: '2026-08-15'
    }
    const res = analyzeEnrollmentPayments({
      inscripcion: baseInscripcion,
      alumno: baseAlumno,
      grupo: baseGrupo,
      oferta: ofertaVerano,
      curso: baseCurso,
      pagos: [],
      now: new Date(2026, 6, 5)
    })
    expect(res.apartado).toBe('PENDIENTES')
    expect(res.statusCode).toBe('PENDIENTE_VERANO')
    expect(res.esCuotaFija).toBe(false)
  })

  it('buildMensualidadSchedule marca correctamente los meses pagados y resolvePaymentAmount usa tarifas del taller', () => {
    const schedule = buildMensualidadSchedule({
      startDate: new Date(2026, 0, 1),
      totalMonths: 6,
      cobraInscripcion: false,
      paidMensualidades: [{ periodo: 'Enero 2026' }]
    })
    expect(schedule).toHaveLength(6)
    expect(schedule[0].isPaid).toBe(true)
    expect(schedule[1].isPaid).toBe(false)

    const resolved = resolvePaymentAmount(
      { inscripcionId: 500, tipoPago: 'MENSUALIDAD', monto: null },
      [{ id: 50, cobraInscripcion: false, costoInscripcion: 0, costoMensualidad: 225 }],
      [baseGrupo],
      [baseInscripcion]
    )
    expect(resolved).toBe(225)
  })
})
