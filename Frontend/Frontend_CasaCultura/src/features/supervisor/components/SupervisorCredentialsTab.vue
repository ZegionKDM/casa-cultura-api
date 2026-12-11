<script setup>
import { ref, computed, watch } from 'vue'
import {
  ShieldCheck,
  Layers,
  Search,
  Filter,
  Info,
  ExternalLink,
  QrCode as QrIcon,
  User,
  Calendar,
  Sparkles,
  CheckCircle2,
  Printer
} from 'lucide-vue-next'
import BatchCredentialsPrintModal from './BatchCredentialsPrintModal.vue'
import StudentCredentialModal from '../../alumnos/components/StudentCredentialModal.vue'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'

const props = defineProps({
  alumnos: {
    type: Array,
    default: () => []
  },
  canManageDesign: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['create-student-user'])

const search = ref('')
const showBatchModal = ref(false)
const batchInitialSelectedIds = ref(null)
const showSingleModal = ref(false)
const selectedCredential = ref(null)
const showGuide = ref(false)

watch(
  () => props.alumnos,
  (list) => {
    if (!showSingleModal.value || !selectedCredential.value?.id || !Array.isArray(list)) return
    const fresh = list.find((a) => Number(a.id) === Number(selectedCredential.value.id))
    if (!fresh) return
    selectedCredential.value = {
      ...selectedCredential.value,
      ...fresh,
      nombreCompleto: `${fresh.nombre} ${fresh.apellidoPaterno || ''} ${fresh.apellidoMaterno || ''}`.trim(),
      qrCredential: fresh.qrCredential || fresh.matricula || `ALU-${fresh.id}`,
      vigencia: selectedCredential.value.vigencia || calculateVigencia()
    }
  }
)

const filteredAlumnos = computed(() => {
  const q = search.value.trim().toLowerCase()
  if (!q) return props.alumnos
  return props.alumnos.filter((a) => {
    const fullName = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    const correo = (a.correo || '').toLowerCase()
    return fullName.includes(q) || mat.includes(q) || correo.includes(q)
  })
})

function calculateVigencia() {
  const now = new Date()
  const year = now.getFullYear()
  const isA = now.getMonth() < 6
  return `Ciclo ${year}-${isA ? 'A' : 'B'}`
}

function openBatchAll() {
  batchInitialSelectedIds.value = null
  showBatchModal.value = true
}

function openBatchSingle(alumno) {
  batchInitialSelectedIds.value = [alumno.id]
  showBatchModal.value = true
}

function closeBatchModal() {
  showBatchModal.value = false
  batchInitialSelectedIds.value = null
}

function openSingleCredential(alumno) {
  selectedCredential.value = {
    ...alumno,
    nombreCompleto: `${alumno.nombre} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim(),
    qrCredential: alumno.qrCredential || alumno.matricula || `ALU-${alumno.id}`,
    vigencia: calculateVigencia()
  }
  showSingleModal.value = true
}
</script>

<template>
  <div class="credentials-tab-container">
    <!-- Header Page -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <QrIcon :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Centro de Credenciales Estudiantiles</h1>
          <p>Generación de código QR único e impresión masiva en plantillas Carta y Oficio</p>
        </div>
      </div>

      <div class="header-actions">
        <button
          v-if="canManageDesign"
          type="button"
          class="guide-btn"
          @click="showGuide = !showGuide"
        >
          <Info :size="16" />
          <span>{{ showGuide ? 'Ocultar Guía de Diseño' : 'Requisitos para Subir Diseños' }}</span>
        </button>

        <button
          type="button"
          class="primary-button"
          @click="openBatchAll"
        >
          <Layers :size="18" />
          <span>Imprimir Credenciales (Carta / Oficio)</span>
        </button>
      </div>
    </div>

    <!-- TECHNICAL DESIGN SPECIFICATIONS CARD (Accordion/Toggle) -->
    <div v-if="canManageDesign && showGuide" class="design-guide-card">
      <div class="guide-header">
        <Info :size="20" class="guide-icon" />
        <div>
          <h4>Requisitos y Especificaciones Técnicas para Diseños de Credenciales</h4>
          <p>Usa estas medidas exactas si deseas diseñar tus propios fondos en programas como Photoshop, Illustrator, Canva o Figma:</p>
        </div>
      </div>

      <div class="specs-grid">
        <div class="spec-item">
          <strong>Tamaño Estándar (CR-80 / ID-1)</strong>
          <span>85.60 mm de ancho × 54.00 mm de alto (3.370" × 2.125"). Formato CR-80 con esquinas redondeadas (radio 3.18 mm).</span>
        </div>

        <div class="spec-item">
          <strong>Resolución Recomendada</strong>
          <span><strong>300 DPI</strong> (calidad de imprenta). Dimensiones en píxeles: <strong>1011 × 638 px</strong>.</span>
        </div>

        <div class="spec-item">
          <strong>Distribución en Hoja Carta</strong>
          <span>Cuadrícula de 2 columnas × 4 filas = <strong>8 credenciales por hoja</strong> (distribución 2 × 4 estandarizada).</span>
        </div>

        <div class="spec-item">
          <strong>Distribución en Hoja Oficio (Legal)</strong>
          <span>Cuadrícula de 2 columnas × 5 filas = <strong>10 credenciales por hoja</strong> (distribución 2 × 5 estandarizada).</span>
        </div>

        <div class="spec-item">
          <strong>Zona Segura de Textos</strong>
          <span>Deja al menos 3 a 4 mm libres de texto hacia el interior del borde para evitar recortes accidentales con guillotina.</span>
        </div>

        <div class="spec-item">
          <strong>Formatos Admitidos</strong>
          <span>Archivos en formato <strong>PNG, JPG o WEBP</strong> (máx. 5 MB) con resolución de <strong>1011 × 638 px (300 DPI)</strong>.</span>
        </div>
      </div>
    </div>

    <!-- Stats summary banner -->
    <div class="stats-overview-row">
      <div class="mini-stat">
        <span class="label">Alumnos en Padrón:</span>
        <strong class="val">{{ alumnos.length }}</strong>
      </div>
      <div class="mini-stat">
        <span class="label">Con QR Oficial Asignado:</span>
        <strong class="val text-success">{{ alumnos.length }} (100%)</strong>
      </div>
      <div class="mini-stat">
        <span class="label">Capacidad Hoja Carta:</span>
        <strong class="val">8 por hoja</strong>
      </div>
      <div class="mini-stat">
        <span class="label">Capacidad Hoja Oficio:</span>
        <strong class="val">10 por hoja</strong>
      </div>
    </div>

    <!-- Table of Students for Credentials -->
    <div class="module-content-wrapper">
      <div class="filter-actions-bar">
        <div class="search-input-wrapper">
          <Search class="search-icon" :size="16" />
          <input
            v-model="search"
            type="text"
            placeholder="Buscar por alumno, matrícula o correo..."
            class="search-input"
          />
        </div>
      </div>

      <div class="table-container">
        <table class="modern-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Matrícula Oficial</th>
              <th>Código QR</th>
              <th>Vigencia</th>
              <th>Estatus</th>
              <th style="text-align: right; padding-right: 20px;">Acción de Credencial</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="alumno in filteredAlumnos" :key="alumno.id">
              <td>
                <div class="user-cell">
                  <div class="avatar">
                    <img
                      v-if="resolveMediaUrl(alumno.fotoUrl)"
                      :src="resolveMediaUrl(alumno.fotoUrl)"
                      alt="Foto"
                      class="avatar-img-table"
                    />
                    <span v-else>{{ alumno.nombre ? alumno.nombre.charAt(0).toUpperCase() : 'A' }}</span>
                  </div>
                  <div>
                    <strong>{{ `${alumno.nombre} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim() }}</strong>
                    <span class="cell-sub">{{ alumno.correo || 'Sin correo' }}</span>
                  </div>
                </div>
              </td>

              <td>
                <span class="matricula-badge">{{ alumno.matricula || 'ALU-2026' }}</span>
              </td>

              <td>
                <span class="qr-status-tag">
                  <Sparkles :size="12" />
                  <span>QR Asignado</span>
                </span>
              </td>

              <td>
                <span class="vigencia-text">{{ calculateVigencia() }}</span>
              </td>

              <td>
                <span
                  class="status-badge"
                  :class="['INACTIVO', 'BAJA'].includes(alumno.estado) ? 'inactive' : 'active'"
                >
                  {{ ['INACTIVO', 'BAJA'].includes(alumno.estado) ? 'INACTIVO / BAJA' : 'ACTIVO' }}
                </span>
              </td>

              <td style="text-align: right;">
                <div class="row-actions-group">
                  <button
                    type="button"
                    class="btn-print-row"
                    title="Imprimir solo la credencial de este alumno a tamaño real CR80"
                    @click="openBatchSingle(alumno)"
                  >
                    <Printer :size="15" />
                    <span>Imprimir</span>
                  </button>
                  <button
                    type="button"
                    class="btn-print-single"
                    title="Ver visor digital de credencial y QR"
                    @click="openSingleCredential(alumno)"
                  >
                    <QrIcon :size="15" />
                    <span>Ver Credencial QR</span>
                  </button>
                </div>
              </td>
            </tr>

            <tr v-if="filteredAlumnos.length === 0">
              <td colspan="6" class="empty-table-cell">
                No se encontraron alumnos con los criterios seleccionados.
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- Modals -->
    <BatchCredentialsPrintModal
      :show="showBatchModal"
      :alumnos="filteredAlumnos"
      :can-manage-design="canManageDesign"
      :initial-selected-ids="batchInitialSelectedIds"
      @close="closeBatchModal"
    />

    <StudentCredentialModal
      :show="showSingleModal"
      :credential-info="selectedCredential"
      @close="showSingleModal = false"
    />
  </div>
</template>

<style scoped>
.credentials-tab-container {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

/* Encabezado estándar (.page-title, .title-with-icon, .title-icon, h1, p) heredado de main.css y themes.css */

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.guide-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 16px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.guide-btn:hover {
  background: #f1f5f9;
  border-color: #94a3b8;
  color: #0f172a;
}

.primary-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 18px;
  background: #4051a3;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(64, 81, 163, 0.2);
  transition: all 0.2s;
}

.primary-button:hover {
  background: #334182;
  transform: translateY(-1px);
}

/* Design Guide Box */
.design-guide-card {
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  border-radius: 12px;
  padding: 20px;
}

.guide-header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.guide-icon {
  color: #16a34a;
  flex-shrink: 0;
  margin-top: 2px;
}

.guide-header h4 {
  font-size: 15px;
  font-weight: 700;
  color: #166534;
  margin: 0 0 4px;
}

.guide-header p {
  font-size: 12.5px;
  color: #15803d;
  margin: 0;
}

.specs-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 14px;
}

.spec-item {
  background: #ffffff;
  border: 1px solid #dcfce7;
  padding: 12px 14px;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.spec-item strong {
  font-size: 12px;
  color: #166534;
}

.spec-item span {
  font-size: 11.5px;
  color: #334155;
  line-height: 1.35;
}

/* Overview stats row */
.stats-overview-row {
  display: flex;
  align-items: center;
  gap: 16px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  padding: 12px 20px;
  border-radius: 10px;
  flex-wrap: wrap;
}

.mini-stat {
  display: flex;
  align-items: center;
  gap: 8px;
}

.mini-stat .label {
  font-size: 12.5px;
  color: #64748b;
  font-weight: 500;
}

.mini-stat .val {
  font-size: 13.5px;
  font-weight: 700;
  color: #0f172a;
}

.text-success {
  color: #16a34a !important;
}

/* Table container styling */
.module-content-wrapper {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}

.filter-actions-bar {
  padding: 14px 20px;
  border-bottom: 1px solid #f1f5f9;
}

.search-input-wrapper {
  display: flex;
  align-items: center;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 0 12px;
  width: 320px;
  height: 38px;
}

.search-icon {
  color: #94a3b8;
  margin-right: 8px;
}

.search-input {
  border: none;
  background: transparent;
  width: 100%;
  font-size: 13px;
  color: #1e293b;
  outline: none;
}

.table-container {
  overflow-x: auto;
}

.modern-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  text-align: left;
}

.modern-table th {
  background: #f8fafc;
  color: #475569;
  font-weight: 700;
  padding: 12px 18px;
  border-bottom: 1px solid #e2e8f0;
  font-size: 12px;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.modern-table td {
  padding: 14px 18px;
  border-bottom: 1px solid #f1f5f9;
  color: #1e293b;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: #e0e7ff;
  color: #3730a3;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 13px;
  overflow: hidden;
  flex-shrink: 0;
}

.avatar-img-table {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cell-sub {
  display: block;
  font-size: 11px;
  color: #64748b;
}

.matricula-badge {
  font-family: monospace;
  font-size: 12px;
  font-weight: 700;
  color: #4051a3;
  background: #eef2ff;
  padding: 3px 8px;
  border-radius: 6px;
}

.qr-status-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11.5px;
  font-weight: 600;
  color: #047857;
  background: #ecfdf5;
  padding: 2px 8px;
  border-radius: 6px;
}

.vigencia-text {
  font-size: 12.5px;
  font-weight: 600;
  color: #334155;
}

.status-badge {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 999px;
  background: #dcfce7;
  color: #166534;
}

.status-badge.inactive {
  background: #fee2e2;
  color: #b91c1c;
  border: 1px solid #fecaca;
}

.row-actions-group {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}

.btn-print-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  background: #4051a3;
  color: #ffffff;
  border: 1px solid #4051a3;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}

.btn-print-row:hover {
  background: #334182;
  border-color: #334182;
}

.btn-print-single {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  background: #f8fafc;
  color: #4051a3;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}

.btn-print-single:hover {
  background: #eef2ff;
  border-color: #818cf8;
}

.empty-table-cell {
  text-align: center;
  padding: 40px !important;
  color: #94a3b8;
}
</style>
