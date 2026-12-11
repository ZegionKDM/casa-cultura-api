export const DEFAULT_EMAIL_TEMPLATE_CONFIG = {
  templateStyle: 'INSTITUCIONAL',
  institutionName: 'Casa de la Cultura de Tlaxiaco',
  footerLegend:
    'Este correo fue generado automáticamente. Por favor no respondas a esta dirección. Para dudas o aclaraciones, acude o comunícate con nuestras oficinas administrativas.',
  contactInfo:
    'Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oaxaca | Tel. 953 552 0214 | Lun a Vie 8:00 - 18:00 h, Sáb 9:00 - 14:00 h | casacultura@tlaxiaco.gob.mx',
  copyrightText: '© 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca'
}

export const EMAIL_TEMPLATE_STYLES = [
  {
    id: 'INSTITUCIONAL',
    name: 'Institucional',
    subtitle: 'Paleta guinda institucional con acentos cálidos salmón',
    palette: {
      outerBg: '#F7F2F0',
      cardBorder: '#E8D8D4',
      accentBar: '#D96B52',
      headerBg: '#7A1B33',
      headerBottomBorder: '#621428',
      headerEyebrow: '#F7D7CE',
      headerTitle: '#FFFFFF',
      summaryBg: '#FDF7F5',
      summaryBorder: '#F0D9D2',
      highlightBg: '#FCEEE9',
      highlightLabel: '#8F2C43',
      highlightValue: '#7A1B33',
      rowDivider: '#F0DFDA',
      footerBg: '#FAF6F5',
      footerDivider: '#EAE0DC'
    }
  },
  {
    id: 'CLASICO',
    name: 'Clásico',
    subtitle: 'Azul pizarra e índigo formal para comunicados académicos',
    palette: {
      outerBg: '#F1F5F9',
      cardBorder: '#CBD5E1',
      accentBar: '#4F46E5',
      headerBg: '#263B5E',
      headerBottomBorder: '#1E2F4D',
      headerEyebrow: '#C7D2FE',
      headerTitle: '#FFFFFF',
      summaryBg: '#F8FAFC',
      summaryBorder: '#CBD5E1',
      highlightBg: '#EEF2FF',
      highlightLabel: '#3730A3',
      highlightValue: '#1E3A8A',
      rowDivider: '#E2E8F0',
      footerBg: '#F8FAFC',
      footerDivider: '#E2E8F0'
    }
  },
  {
    id: 'MINIMALISTA',
    name: 'Minimalista',
    subtitle: 'Fondo claro limpio, tipografía sobria y bordes definidos',
    palette: {
      outerBg: '#F9FAFB',
      cardBorder: '#E5E7EB',
      accentBar: '#111827',
      headerBg: '#FFFFFF',
      headerBottomBorder: '#E5E7EB',
      headerEyebrow: '#6B7280',
      headerTitle: '#111827',
      summaryBg: '#FFFFFF',
      summaryBorder: '#E5E7EB',
      highlightBg: '#F9FAFB',
      highlightLabel: '#4B5563',
      highlightValue: '#111827',
      rowDivider: '#F3F4F6',
      footerBg: '#F9FAFB',
      footerDivider: '#E5E7EB'
    }
  },
  {
    id: 'MODERNO',
    name: 'Moderno',
    subtitle: 'Encabezado oscuro de alto contraste con acento celeste',
    palette: {
      outerBg: '#EEF2F6',
      cardBorder: '#CBD5E1',
      accentBar: '#0EA5E9',
      headerBg: '#0F172A',
      headerBottomBorder: '#1E293B',
      headerEyebrow: '#7DD3FC',
      headerTitle: '#F8FAFC',
      summaryBg: '#F8FAFC',
      summaryBorder: '#CBD5E1',
      highlightBg: '#F0F9FF',
      highlightLabel: '#0369A1',
      highlightValue: '#0F172A',
      rowDivider: '#E2E8F0',
      footerBg: '#F1F5F9',
      footerDivider: '#CBD5E1'
    }
  }
]

export const EMAIL_TONE_BADGES = {
  SUCCESS: { bg: '#ECFDF5', text: '#047857', border: '#A7F3D0' },
  WARNING: { bg: '#FFFBEB', text: '#B45309', border: '#FDE68A' },
  DANGER: { bg: '#FEF2F2', text: '#B91C1C', border: '#FECACA' },
  INFO: { bg: '#EFF6FF', text: '#1D4ED8', border: '#BFDBFE' }
}

export function getStylePresetById(styleId) {
  return (
    EMAIL_TEMPLATE_STYLES.find((item) => item.id === styleId) ||
    EMAIL_TEMPLATE_STYLES[0]
  )
}

export function buildPreviewScenario(scenarioId, institutionName) {
  const safeInstitution =
    institutionName?.trim() || DEFAULT_EMAIL_TEMPLATE_CONFIG.institutionName

  if (scenarioId === 'UPCOMING') {
    return {
      id: 'UPCOMING',
      tabLabel: 'Pago Próximo a Vencer',
      subject: `Recordatorio: Tu pago está próximo a vencer (7 días) - ${safeInstitution}`,
      recipientEmail: 'mateo.cruz@ejemplo.com',
      bannerTitle: 'Recordatorio de Pago Próximo a Vencer',
      statusBadge: 'PRÓXIMO A VENCER',
      tone: 'WARNING',
      recipientName: 'Mateo Cruz Ramírez',
      introMessage:
        'Te enviamos un cordial recordatorio de que tu pago correspondiente al taller cultural se encuentra próximo a su fecha límite.',
      highlightLabel: 'Monto a Pagar',
      highlightValue: '$400.00 MXN',
      detailRows: [
        { label: 'Taller / Grupo', value: 'Guitarra Clásica - Nivel Inicial' },
        { label: 'Concepto', value: 'Mensualidad de Taller' },
        { label: 'Periodo', value: '2026-12' },
        { label: 'Fecha límite de pago', value: '13/12/2026' },
        { label: 'Folio / Referencia', value: 'PAG-2026-000152' },
        { label: 'Estado', value: 'PENDIENTE' }
      ],
      closingNote: `Te recomendamos acudir con anticipación a las oficinas administrativas de ${safeInstitution} para realizar tu aportación antes del vencimiento y evitar recargos.`
    }
  }

  if (scenarioId === 'OVERDUE') {
    return {
      id: 'OVERDUE',
      tabLabel: 'Pago Pendiente / Vencido',
      subject: `Aviso Urgente: Pago retrasado - ${safeInstitution}`,
      recipientEmail: 'valeria.morales@ejemplo.com',
      bannerTitle: 'Aviso de Pago Retrasado',
      statusBadge: 'PAGO RETRASADO',
      tone: 'DANGER',
      recipientName: 'Valeria Morales Reyes',
      introMessage:
        'Te informamos que en el Sistema de Gestión Escolar y Cultural se registra un pago con fecha de vencimiento vencida que requiere regularización.',
      highlightLabel: 'Monto a Regularizar',
      highlightValue: '$400.00 MXN',
      detailRows: [
        { label: 'Taller / Grupo', value: 'Danza Folklórica - Juvenil B' },
        { label: 'Concepto', value: 'Mensualidad de Taller' },
        { label: 'Periodo', value: '2026-11' },
        { label: 'Fecha límite de pago', value: '30/11/2026 (Vencido)' },
        { label: 'Folio / Referencia', value: 'PAG-2026-000119' },
        { label: 'Estado actual', value: 'RETRASADO / ADEUDO' }
      ],
      closingNote: `Te solicitamos acudir a las oficinas administrativas de ${safeInstitution} para realizar tu pago a la brevedad y mantener regular tu inscripción.`
    }
  }

  return {
    id: 'PAID',
    tabLabel: 'Pago Registrado (Confirmación)',
    subject: `Confirmación de Pago - ${safeInstitution}`,
    recipientEmail: 'sofia.hernandez@ejemplo.com',
    bannerTitle: 'Comprobante y Confirmación de Pago',
    statusBadge: 'PAGO CONFIRMADO',
    tone: 'SUCCESS',
    recipientName: 'Sofía Hernández López',
    introMessage: `Gracias por tu pago. Confirmamos que hemos registrado satisfactoriamente tu aportación en el sistema administrativo de ${safeInstitution}.`,
    highlightLabel: 'Monto Pagado',
    highlightValue: '$500.00 MXN',
    detailRows: [
      { label: 'Concepto', value: 'Cuota de Inscripción' },
      { label: 'Taller / Grupo', value: 'Pintura y Artes Plásticas - Grupo A' },
      { label: 'Periodo', value: '2026-A' },
      { label: 'Fecha y hora de registro', value: '06/12/2026 10:35 hrs' },
      { label: 'Fecha de pago', value: '06/12/2026' },
      { label: 'Folio / Referencia', value: 'PAG-2026-000148' },
      { label: 'Método de pago', value: 'Efectivo / Ventanilla' },
      { label: 'Matrícula del alumno', value: 'CC-2026-0148' }
    ],
    closingNote:
      'Puedes consultar el historial de tus pagos y el estado de tus inscripciones en cualquier momento desde tu Portal del Alumno. Si requieres alguna aclaración o recibo sellado adicional, acude directamente al área administrativa.'
  }
}
