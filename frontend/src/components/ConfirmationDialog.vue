<script setup lang="ts">
import { onMounted, ref, useId, watch } from 'vue'

const props = defineProps<{ message: string | null }>()
const emit = defineEmits<{ decision: [confirmed: boolean] }>()
const dialog = ref<HTMLDialogElement | null>(null)
const id = useId()

function syncDialog() {
  if (!dialog.value) return
  if (props.message !== null && !dialog.value.open) dialog.value.showModal()
  else if (props.message === null && dialog.value.open) dialog.value.close()
}
watch(() => props.message, syncDialog, { flush: 'post' })
onMounted(syncDialog)
</script>

<template>
  <Teleport to="body">
    <dialog ref="dialog" class="confirmation-dialog" :aria-labelledby="`${id}-title`" :aria-describedby="`${id}-message`" @cancel.prevent="emit('decision', false)">
      <h2 :id="`${id}-title`">确认操作</h2>
      <p :id="`${id}-message`">{{ message }}</p>
      <div class="confirmation-actions">
        <button type="button" class="confirmation-cancel" autofocus @click="emit('decision', false)">取消</button>
        <button type="button" @click="emit('decision', true)">确认</button>
      </div>
    </dialog>
  </Teleport>
</template>

<style scoped>
.confirmation-dialog { width: min(420px, calc(100% - 32px)); max-height: calc(100dvh - 32px); overflow: auto; padding: 24px; border: 1px solid var(--input-border); border-radius: 8px; color: var(--soil-ink); background: var(--pure-white); }
.confirmation-dialog::backdrop { background: rgb(0 0 0 / 35%); }
.confirmation-dialog h2 { font-size: 1.2rem; letter-spacing: 0; }
.confirmation-dialog p { margin: 18px 0 24px; line-height: 1.6; overflow-wrap: anywhere; }
.confirmation-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 12px; }
.confirmation-actions button { min-height: 44px; min-width: 80px; }
.confirmation-cancel { color: var(--soil-ink); background: #edf2ed; }
.confirmation-cancel:hover:not(:disabled) { background: #dce8dc; }
</style>
