/**
 * Fuente única de verdad con la configuración original de fábrica para las
 * plantillas oficiales de Credencial y Diploma de SIGEC Tlaxiaco.
 *
 * Al ejecutar "Restaurar diseño original", cada editor restablece sus parámetros
 * exactamente a estas constantes inmutables sin afectar la otra plantilla.
 */

export function getDefaultVigencia(referenceDate = new Date()) {
  const year = referenceDate.getFullYear()
  const isA = referenceDate.getMonth() < 6
  return `Ciclo ${year}-${isA ? 'A' : 'B'}`
}

export function getDefaultDiplomaCycle(referenceDate = new Date()) {
  const year = referenceDate.getFullYear()
  const isA = referenceDate.getMonth() < 6
  return `Ciclo Escolar ${year}-${isA ? 'A' : 'B'}`
}

export function getDefaultDiplomaLocationDate(referenceDate = new Date()) {
  const formatted = referenceDate.toLocaleDateString('es-MX', {
    day: 'numeric',
    month: 'long',
    year: 'numeric'
  })
  return `Heroica Ciudad de Tlaxiaco, Oax., a ${formatted}`
}

export const FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS = Object.freeze({
  paperSize: 'letter',
  customBgUrl: null,
  institutionName: 'CASA DE LA CULTURA',
  institutionSub: 'Heroica Ciudad de Tlaxiaco',
  badgeTag: 'CREDENCIAL OFICIAL',
  statusLabel: 'ESTUDIANTE ACTIVO',
  footerStrip: 'Válida para talleres formativos y actividades culturales oficiales'
})

export const FACTORY_DIPLOMA_TEMPLATE_DEFAULTS = Object.freeze({
  tipoDocumento: 'DIPLOMA',
  horasLectivas: '60 horas de formación artística y cultural',
  textoReconocimiento:
    'Por haber concluido y acreditado satisfactoriamente los módulos de formación artística y desarrollo cultural correspondientes al taller de:',
  firmante1Nombre: 'Lic. Dirección General',
  firmante1Cargo: 'Director(a) de la Casa de la Cultura',
  firmante2Nombre: 'Mtro. Instructor Titular',
  firmante2Cargo: 'Tallerista Responsable',
  customBgUrl: null
})

export function createFactoryCredentialSettings(referenceDate = new Date()) {
  return {
    paperSize: FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS.paperSize,
    selectedVigencia: getDefaultVigencia(referenceDate)
  }
}

export function createFactoryDiplomaTemplateFields(referenceDate = new Date()) {
  return {
    tipoDocumento: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.tipoDocumento,
    horasLectivas: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.horasLectivas,
    ciclo: getDefaultDiplomaCycle(referenceDate),
    lugarFecha: getDefaultDiplomaLocationDate(referenceDate),
    textoReconocimiento: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.textoReconocimiento,
    firmante1Nombre: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante1Nombre,
    firmante1Cargo: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante1Cargo,
    firmante2Nombre: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante2Nombre,
    firmante2Cargo: FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante2Cargo
  }
}
