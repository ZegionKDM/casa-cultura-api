import { reactive } from 'vue'

const toast = reactive({
  show: false,
  message: '',
  type: 'success'
})

let toastTimeout = null

export function showToast(message, type = 'success') {
  if (toastTimeout) clearTimeout(toastTimeout)
  toast.message = message
  toast.type = type
  toast.show = true
  const timeoutDuration = type === 'error' ? 5500 : 3500
  toastTimeout = setTimeout(() => {
    toast.show = false
  }, timeoutDuration)
}

export function hideToast() {
  if (toastTimeout) clearTimeout(toastTimeout)
  toast.show = false
}

export function useToast() {
  return {
    toast,
    showToast,
    hideToast
  }
}
