<script setup>
import { onMounted } from 'vue'
import { CheckCircle2, AlertCircle, X } from 'lucide-vue-next'
import AdminSidebar from '../components/admin/AdminSidebar.vue'
import AdminHeader from '../components/admin/AdminHeader.vue'
import AiAssistantDrawer from '../features/ai/components/AiAssistantDrawer.vue'
import { useAdminData } from '../features/admin/composables/useAdminData.js'

const { toast, loadAllData } = useAdminData()

onMounted(() => {
  loadAllData()
})
</script>

<template>
  <div class="admin-layout">
    <AdminSidebar />

    <main class="main-content">
      <AdminHeader />

      <section class="module-content">
        <!-- Global Toast feedback teleported to body so it always floats on top of any active modal or main window -->
        <Teleport to="body">
          <transition name="toast-slide">
            <div
              v-if="toast.show"
              class="toast-alert"
              :class="toast.type"
            >
              <CheckCircle2
                v-if="toast.type === 'success'"
                :size="20"
                class="toast-icon-svg"
              />
              <AlertCircle
                v-else
                :size="20"
                class="toast-icon-svg"
              />
              <span class="toast-message-text">{{ toast.message }}</span>
              <button
                class="toast-close"
                title="Cerrar notificación"
                @click="toast.show = false"
              >
                <X :size="16" />
              </button>
            </div>
          </transition>
        </Teleport>

        <router-view />
      </section>
    </main>

    <AiAssistantDrawer />
  </div>
</template>

<style src="../assets/styles/admin-module.css"></style>
