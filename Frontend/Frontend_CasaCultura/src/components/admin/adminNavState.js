import { ref } from 'vue'

export const isMobileSidebarOpen = ref(false)
export const isSidebarCollapsed = ref(false)

export function toggleAdminSidebar() {
  if (typeof window !== 'undefined' && window.innerWidth <= 1024) {
    isMobileSidebarOpen.value = !isMobileSidebarOpen.value
  } else {
    isSidebarCollapsed.value = !isSidebarCollapsed.value
  }
}

export function closeAdminSidebar() {
  isMobileSidebarOpen.value = false
}
