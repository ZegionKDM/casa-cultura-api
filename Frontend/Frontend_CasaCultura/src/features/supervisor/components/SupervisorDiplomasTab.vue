<script setup>
import { ref, computed } from 'vue'
import {
  Award,
  Printer,
  Search,
  BookOpen,
  User,
  Sparkles,
  Info,
  Calendar,
  FileCheck
} from 'lucide-vue-next'
import DiplomaPrintModal from './DiplomaPrintModal.vue'

const props = defineProps({
  alumnos: {
    type: Array,
    default: () => []
  },
  cursos: {
    type: Array,
    default: () => []
  },
  inscripciones: {
    type: Array,
    default: () => []
  },
  grupos: {
    type: Array,
    default: () => []
  },
  canManageDesign: {
    type: Boolean,
    default: false
  }
})

const search = ref('')
const selectedTallerFilter = ref('ALL')
const showDiplomaModal = ref(false)
const diplomaInitialData = ref({})
const showGuide = ref(false)

const enrolledList = computed(() => {
  return props.inscripciones.map((ins) => {
    const alumno = props.alumnos.find((a) => a.id === ins.alumnoId) || {
      nombre: ins.alumno || 'Alumno del Centro',
      matricula: ins.matricula || ''
    }
    const grupo = props.grupos.find((g) => g.id === ins.grupoId) || {}
    const curso = props.cursos.find((c) => c.id === grupo.cursoId) || {
      nombre: ins.curso || ins.taller || grupo.nombre || 'Taller Artístico'
    }

    const fullName = `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim() || ins.alumno || 'Alumno'

    return {
      id: ins.id,
      alumnoId: ins.alumnoId,
      nombreAlumno: fullName,
      matricula: alumno.matricula || ins.matricula,
      cursoId: curso.id,
      nombreCurso: curso.nombre,
      grupo: grupo.nombre || 'Grupo Único',
      estado: ins.estado || 'ACTIVA',
      fechaInscripcion: ins.fechaInscripcion || ins.fechaCreacion
    }
  })
})

const filteredList = computed(() => {
  let list = enrolledList.value
  if (selectedTallerFilter.value !== 'ALL') {
    list = list.filter((item) => item.cursoId === Number(selectedTallerFilter.value))
  }
  const q = search.value.trim().toLowerCase()
  if (q) {
    list = list.filter((item) => {
      return (
        item.nombreAlumno.toLowerCase().includes(q) ||
        item.nombreCurso.toLowerCase().includes(q) ||
        (item.matricula || '').toLowerCase().includes(q)
      )
    })
  }
  return list
})

function openBlankDiploma() {
  diplomaInitialData.value = {
    alumno: '',
    curso: ''
  }
  showDiplomaModal.value = true
}

function openDiplomaForEnrollment(item) {
  diplomaInitialData.value = {
    alumno: item.nombreAlumno,
    taller: item.nombreCurso
  }
  showDiplomaModal.value = true
}
</script>

<template>
  <div class="diplomas-tab-container">
    <!-- Header -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <Award :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Emisión de Diplomas y Reconocimientos</h1>
          <p>Acreditación de talleres formativos y actividades artísticas en formato horizontal Carta (11" × 8.5")</p>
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
          <span>{{ showGuide ? 'Ocultar Requisitos' : 'Requisitos para Subir Diseños' }}</span>
        </button>

        <button
          type="button"
          class="primary-button"
          @click="openBlankDiploma"
        >
          <Award :size="18" />
          <span>Emitir Diploma en Blanco</span>
        </button>
      </div>
    </div>

    <!-- TECHNICAL DESIGN SPECIFICATIONS CARD FOR DIPLOMAS -->
    <div v-if="canManageDesign && showGuide" class="design-guide-card">
      <div class="guide-header">
        <Info :size="20" class="guide-icon" />
        <div>
          <h4>Requisitos y Especificaciones Técnicas para Diseños de Diplomas</h4>
          <p>Usa estos lineamientos para diseñar la plantilla de fondo en Photoshop, Illustrator o Canva:</p>
        </div>
      </div>

      <div class="specs-grid">
        <div class="spec-item">
          <strong>Formato de Papel Obligatorio</strong>
          <span><strong>Tamaño Carta Horizontal</strong> (Letter Landscape): <strong>279.4 mm de ancho × 215.9 mm de alto</strong> (11.0" × 8.5").</span>
        </div>

        <div class="spec-item">
          <strong>Resolución Recomendada</strong>
          <span><strong>300 DPI</strong> (calidad de imprenta profesional). En píxeles: <strong>3300 × 2550 px</strong>.</span>
        </div>

        <div class="spec-item">
          <strong>Margen de Seguridad Perimetral</strong>
          <span>Mantén un marco o margen de seguridad de <strong>15 a 20 mm</strong> alrededor de toda la hoja para que el diseño no quede cortado por impresoras comunes.</span>
        </div>

        <div class="spec-item">
          <strong>Distribución y Zonas Libres</strong>
          <span>Deja el tercio central despejado para el nombre del estudiante y el nombre del taller, y el tercio inferior libre para las 2 firmas institucionales.</span>
        </div>

        <div class="spec-item">
          <strong>Formatos de Archivo Admitidos</strong>
          <span>Imágenes en formato <strong>PNG, JPG o WEBP</strong> (máx. 10 MB) con resolución de <strong>3300 × 2550 px (300 DPI)</strong>.</span>
        </div>
      </div>
    </div>

    <!-- Overview KPIs -->
    <div class="stats-overview-row">
      <div class="mini-stat">
        <span class="label">Inscripciones con Taller:</span>
        <strong class="val">{{ inscripciones.length }}</strong>
      </div>
      <div class="mini-stat">
        <span class="label">Talleres Activos:</span>
        <strong class="val">{{ cursos.length }}</strong>
      </div>
      <div class="mini-stat">
        <span class="label">Formato de Impresión:</span>
        <strong class="val text-amber">Carta Horizontal (11" × 8.5")</strong>
      </div>
    </div>

    <!-- Enrolled Students Table -->
    <div class="module-content-wrapper">
      <div class="filter-actions-bar">
        <div class="search-input-wrapper">
          <Search class="search-icon" :size="16" />
          <input
            v-model="search"
            type="text"
            placeholder="Buscar por alumno, matrícula o taller..."
            class="search-input"
          />
        </div>

        <div class="filter-pill-select">
          <BookOpen :size="15" />
          <select v-model="selectedTallerFilter">
            <option value="ALL">Todos los Talleres</option>
            <option v-for="c in cursos" :key="c.id" :value="c.id">
              {{ c.nombre }}
            </option>
          </select>
        </div>
      </div>

      <div class="table-container">
        <table class="modern-table">
          <thead>
            <tr>
              <th>Alumno Acreditado</th>
              <th>Matrícula</th>
              <th>Taller Concluido</th>
              <th>Grupo</th>
              <th>Estatus</th>
              <th style="text-align: right; padding-right: 20px;">Acción de Diploma</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filteredList" :key="item.id">
              <td>
                <div class="user-cell">
                  <div class="avatar-award">
                    <Award :size="17" />
                  </div>
                  <div>
                    <strong>{{ item.nombreAlumno }}</strong>
                    <span class="cell-sub">Apto para reconocimiento</span>
                  </div>
                </div>
              </td>

              <td>
                <span class="matricula-badge">{{ item.matricula || 'ALU-2026' }}</span>
              </td>

              <td>
                <strong class="text-taller">{{ item.nombreCurso }}</strong>
              </td>

              <td>
                <span class="grupo-pill">{{ item.grupo }}</span>
              </td>

              <td>
                <span class="status-badge active">{{ item.estado }}</span>
              </td>

              <td style="text-align: right;">
                <button
                  type="button"
                  class="btn-emit-diploma"
                  title="Emitir e imprimir diploma de este taller"
                  @click="openDiplomaForEnrollment(item)"
                >
                  <Award :size="15" />
                  <span>Emitir Diploma</span>
                </button>
              </td>
            </tr>

            <tr v-if="filteredList.length === 0">
              <td colspan="6" class="empty-table-cell">
                No se encontraron alumnos para emitir diploma con los criterios actuales.
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- Diploma Modal -->
    <DiplomaPrintModal
      :show="showDiplomaModal"
      :alumnos="alumnos"
      :cursos="cursos"
      :initial-data="diplomaInitialData"
      :can-manage-design="canManageDesign"
      @close="showDiplomaModal = false"
    />
  </div>
</template>

<style scoped>
.diplomas-tab-container {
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
  background: #b45309;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(180, 83, 9, 0.2);
  transition: all 0.2s;
}

.primary-button:hover {
  background: #92400e;
  transform: translateY(-1px);
}

/* Guide Card */
.design-guide-card {
  background: #fffbeb;
  border: 1px solid #fde68a;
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
  color: #b45309;
  flex-shrink: 0;
  margin-top: 2px;
}

.guide-header h4 {
  font-size: 15px;
  font-weight: 700;
  color: #92400e;
  margin: 0 0 4px;
}

.guide-header p {
  font-size: 12.5px;
  color: #b45309;
  margin: 0;
}

.specs-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 14px;
}

.spec-item {
  background: #ffffff;
  border: 1px solid #fef3c7;
  padding: 12px 14px;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.spec-item strong {
  font-size: 12px;
  color: #92400e;
}

.spec-item span {
  font-size: 11.5px;
  color: #334155;
  line-height: 1.35;
}

/* Overview KPIs */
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

.text-amber {
  color: #b45309 !important;
}

/* Module wrapper */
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
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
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

.filter-pill-select {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 0 12px;
  height: 38px;
}

.filter-pill-select select {
  border: none;
  background: transparent;
  outline: none;
  font-size: 13px;
  font-weight: 500;
  color: #334155;
  cursor: pointer;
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

.avatar-award {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  background: #fef3c7;
  color: #b45309;
  display: grid;
  place-items: center;
  flex-shrink: 0;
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

.text-taller {
  color: #78350f;
  font-weight: 700;
}

.grupo-pill {
  font-size: 11.5px;
  background: #f1f5f9;
  color: #475569;
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.status-badge {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 999px;
  background: #dcfce7;
  color: #166534;
}

.btn-emit-diploma {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  background: #fef3c7;
  color: #92400e;
  border: 1px solid #fde68a;
  border-radius: 6px;
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.15s;
}

.btn-emit-diploma:hover {
  background: #fde68a;
  color: #78350f;
  transform: translateY(-1px);
}

.empty-table-cell {
  text-align: center;
  padding: 40px !important;
  color: #94a3b8;
}
</style>
