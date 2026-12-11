<script setup>
import { useRouter } from 'vue-router'
import {
  LayoutDashboard,
  Users,
  ShieldCheck,
  GraduationCap,
  BookOpen,
  CalendarDays,
  ClipboardList,
  UserCheck,
  CreditCard,
  QrCode,
  Award,
  BarChart3,
  Settings,
  Database
} from 'lucide-vue-next'
import AppSidebar from '../common/AppSidebar.vue'
import { isMobileSidebarOpen, isSidebarCollapsed, closeAdminSidebar } from './adminNavState.js'
import { clearStoredSession } from '../../services/apiService.js'

const router = useRouter()

const menu = [
  {
    title: 'PRINCIPAL',
    items: [
      {
        name: 'Dashboard',
        icon: LayoutDashboard,
        route: '/admin/dashboard'
      }
    ]
  },
  {
    title: 'ADMINISTRACIÓN',
    items: [
      {
        name: 'Usuarios',
        icon: Users,
        route: '/admin/usuarios'
      },
      {
        name: 'Roles',
        icon: ShieldCheck,
        route: '/admin/roles'
      },
      {
        name: 'Alumnos',
        icon: GraduationCap,
        route: '/admin/alumnos'
      },
      {
        name: 'Docentes',
        icon: UserCheck,
        route: '/admin/docentes'
      },
      {
        name: 'Talleres',
        icon: BookOpen,
        route: '/admin/talleres'
      },
      {
        name: 'Horarios',
        icon: CalendarDays,
        route: '/admin/horarios'
      },
      {
        name: 'Inscripciones',
        icon: ClipboardList,
        route: '/admin/inscripciones'
      }
    ]
  },
  {
    title: 'CONTROL',
    items: [
      {
        name: 'Asistencias',
        icon: UserCheck,
        route: '/admin/asistencias'
      },
      {
        name: 'Pagos',
        icon: CreditCard,
        route: '/admin/pagos'
      }
    ]
  },
  {
    title: 'DOCUMENTACIÓN',
    items: [
      {
        name: 'Credenciales QR',
        icon: QrCode,
        route: '/admin/credenciales'
      },
      {
        name: 'Emisión de Diplomas',
        icon: Award,
        route: '/admin/diplomas'
      }
    ]
  },
  {
    title: 'MONETIZACIÓN Y ESTADÍSTICAS',
    items: [
      {
        name: 'Monetización',
        icon: BarChart3,
        route: '/admin/monetizacion'
      },
      {
        name: 'Reportes y Gráficas',
        icon: BarChart3,
        route: '/admin/reportes'
      }
    ]
  },
  {
    title: 'CONFIGURACIÓN',
    items: [
      {
        name: 'Configuración',
        icon: Settings,
        route: '/admin/configuracion'
      },
      {
        name: 'Bitácora de Actividad',
        icon: Database,
        route: '/admin/bitacora'
      }
    ]
  }
]

function handleItemClick() {
  closeAdminSidebar()
}

function handleLogout() {
  clearStoredSession()
  closeAdminSidebar()
  router.push('/')
}
</script>

<template>
  <AppSidebar
    role-label="Super Administrador"
    :sections="menu"
    :collapsed="isSidebarCollapsed"
    :mobile-open="isMobileSidebarOpen"
    aria-label="Navegación de Administración"
    logout-label="Cerrar sesión"
    @select="handleItemClick"
    @close-mobile="closeAdminSidebar"
    @logout="handleLogout"
  />
</template>
