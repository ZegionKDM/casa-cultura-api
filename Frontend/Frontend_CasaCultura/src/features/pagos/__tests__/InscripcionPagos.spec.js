import { describe, it, expect } from 'vitest'

describe('Reglas de Clasificación de Pagos e Inscripciones', () => {
  function classifyEnrollment({
    isVerano = false,
    hasPaidInscripcion = false,
    paidMonthsCount = 0,
    totalMonths = 6,
    elapsedTotalMonths = 1,
    daysToNextDue = 15,
    hasPaidVerano = false,
    startDateStr = '2026-11-01'
  }) {
    const startDate = new Date(startDateStr + 'T00:00:00')
    const totalMensualidades = Math.max(1, totalMonths - 1)
    const elapsedMensualidades = Math.max(0, elapsedTotalMonths - 1)

    if (isVerano) {
      if (hasPaidVerano) {
        return {
          apartado: 'AL_CORRIENTE',
          statusCode: 'PAGADO_COMPLETO',
          isHighlightedYellow: false
        }
      } else {
        return {
          apartado: 'PENDIENTES',
          statusCode: 'PENDIENTE_VERANO',
          esMontoLibre: true,
          isHighlightedYellow: false
        }
      }
    }

    // Regular Workshop
    if (!hasPaidInscripcion) {
      const overdueMensualidades = Math.max(0, elapsedMensualidades - paidMonthsCount)
      return {
        apartado: 'PENDIENTES',
        statusCode: 'INSCRIPCION_PENDIENTE',
        monto: 500 + (overdueMensualidades * 400),
        esCuotaFija: true,
        isHighlightedYellow: false,
        nextDueDate: startDate.toISOString().slice(0, 10)
      }
    }

    // Inscription is paid (Month 1 covered). Check monthly fees (totalMensualidades = totalMonths - 1):
    if (paidMonthsCount < elapsedMensualidades) {
      const overdueMonths = elapsedMensualidades - paidMonthsCount
      const unpaidMonthIndex = 1 + paidMonthsCount
      const nextDue = new Date(startDate.getFullYear(), startDate.getMonth() + unpaidMonthIndex, 1)
      return {
        apartado: 'PENDIENTES',
        statusCode: 'MENSUALIDAD_ATRASADA',
        monto: overdueMonths * 400,
        esCuotaFija: true,
        isHighlightedYellow: false,
        nextDueDate: nextDue.toISOString().slice(0, 10)
      }
    }

    if (paidMonthsCount >= totalMensualidades) {
      return {
        apartado: 'AL_CORRIENTE',
        statusCode: 'PAGADO_COMPLETO',
        isHighlightedYellow: false,
        totalMensualidades
      }
    }

    // Up to date with past months: next monthly fee due
    const nextMonthIndex = 1 + paidMonthsCount
    const nextDue = new Date(startDate.getFullYear(), startDate.getMonth() + nextMonthIndex, 1)

    if (daysToNextDue <= 7) {
      return {
        apartado: 'AL_CORRIENTE',
        statusCode: 'PROXIMO_A_VENCER',
        isHighlightedYellow: true,
        monto: 400,
        nextDueDate: nextDue.toISOString().slice(0, 10),
        totalMensualidades
      }
    }

    return {
      apartado: 'AL_CORRIENTE',
      statusCode: 'AL_CORRIENTE',
      isHighlightedYellow: false,
      monto: 400,
      nextDueDate: nextDue.toISOString().slice(0, 10),
      totalMensualidades
    }
  }

  function canNotify(item) {
    return (
      item.statusCode === 'PROXIMO_A_VENCER' ||
      item.statusCode === 'MENSUALIDAD_ATRASADA' ||
      item.statusCode === 'INSCRIPCION_PENDIENTE' ||
      item.statusCode === 'PENDIENTE_VERANO'
    )
  }

  it('asigna a Pendientes y Adeudos cuando falta pagar inscripción ($500 fijo)', () => {
    const res = classifyEnrollment({ hasPaidInscripcion: false, elapsedTotalMonths: 1 })
    expect(res.apartado).toBe('PENDIENTES')
    expect(res.statusCode).toBe('INSCRIPCION_PENDIENTE')
    expect(res.monto).toBe(500)
    expect(res.esCuotaFija).toBe(true)
    expect(res.nextDueDate).toBe('2026-11-01')
  })

  it('calcula correctamente 5 mensualidades para un taller de 6 meses (Mes 1 es Inscripción)', () => {
    const res = classifyEnrollment({ hasPaidInscripcion: true, paidMonthsCount: 0, totalMonths: 6, elapsedTotalMonths: 1 })
    expect(res.totalMensualidades).toBe(5)
  })

  it('cuando se paga la inscripción de noviembre, el siguiente vencimiento es 1 de diciembre (no enero)', () => {
    const res = classifyEnrollment({
      hasPaidInscripcion: true,
      paidMonthsCount: 0, // 0 mensualidades pagadas, solo inscripción
      totalMonths: 6,
      elapsedTotalMonths: 1, // Noviembre
      daysToNextDue: 20,
      startDateStr: '2026-11-01'
    })
    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('AL_CORRIENTE')
    expect(res.nextDueDate).toBe('2026-12-01') // 1 de diciembre!
  })

  it('asigna a Pendientes y Adeudos cuando la mensualidad está retrasada ($400 fijo)', () => {
    // Mes 3 del taller (Enero). Inscription pagada. elapsedTotalMonths = 3 => elapsedMensualidades = 2.
    // paidMonthsCount = 0 => 2 mensualidades retrasadas = $800
    const res = classifyEnrollment({ hasPaidInscripcion: true, paidMonthsCount: 0, elapsedTotalMonths: 3, totalMonths: 6 })
    expect(res.apartado).toBe('PENDIENTES')
    expect(res.statusCode).toBe('MENSUALIDAD_ATRASADA')
    expect(res.monto).toBe(800)
  })

  it('asigna a Pendientes con monto libre para curso de verano pendiente', () => {
    const res = classifyEnrollment({ isVerano: true, hasPaidVerano: false })
    expect(res.apartado).toBe('PENDIENTES')
    expect(res.statusCode).toBe('PENDIENTE_VERANO')
    expect(res.esMontoLibre).toBe(true)
  })

  it('asigna a Al Día con resaltado AMARILLO cuando faltan 7 días o menos para el próximo corte', () => {
    const res = classifyEnrollment({ hasPaidInscripcion: true, paidMonthsCount: 0, elapsedTotalMonths: 1, daysToNextDue: 5 })
    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('PROXIMO_A_VENCER')
    expect(res.isHighlightedYellow).toBe(true)
    expect(res.monto).toBe(400)
  })

  it('asigna a Al Día verde cuando faltan más de 7 días para el próximo corte', () => {
    const res = classifyEnrollment({ hasPaidInscripcion: true, paidMonthsCount: 0, elapsedTotalMonths: 1, daysToNextDue: 20 })
    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('AL_CORRIENTE')
    expect(res.isHighlightedYellow).toBe(false)
  })

  it('asigna a Al Día como Pagado Completo cuando cubre las 5 mensualidades (total 6 meses - 1)', () => {
    const res = classifyEnrollment({ hasPaidInscripcion: true, paidMonthsCount: 5, totalMonths: 6, elapsedTotalMonths: 6 })
    expect(res.apartado).toBe('AL_CORRIENTE')
    expect(res.statusCode).toBe('PAGADO_COMPLETO')
    expect(res.isHighlightedYellow).toBe(false)
  })

  describe('Reglas de Notificación Manual Individual por Correo', () => {
    it('permite notificar a los alumnos que aún no han pagado la inscripción', () => {
      expect(canNotify({ statusCode: 'INSCRIPCION_PENDIENTE' })).toBe(true)
    })

    it('permite notificar a los alumnos con pagos de mensualidades que ya vencieron', () => {
      expect(canNotify({ statusCode: 'MENSUALIDAD_ATRASADA' })).toBe(true)
    })

    it('permite notificar a los alumnos con cuotas próximas a vencer (≤ 7 días)', () => {
      expect(canNotify({ statusCode: 'PROXIMO_A_VENCER' })).toBe(true)
    })

    it('permite notificar cuotas pendientes de curso de verano', () => {
      expect(canNotify({ statusCode: 'PENDIENTE_VERANO' })).toBe(true)
    })

    it('NO permite notificar a alumnos al corriente con más de 7 días antes del corte', () => {
      expect(canNotify({ statusCode: 'AL_CORRIENTE' })).toBe(false)
    })

    it('NO permite notificar a alumnos con ciclo pagado completo', () => {
      expect(canNotify({ statusCode: 'PAGADO_COMPLETO' })).toBe(false)
    })
  })
})
