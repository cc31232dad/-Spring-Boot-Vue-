import { onUnmounted, ref } from 'vue'

export function createConfirmation() {
  const message = ref<string | null>(null)
  let resolve: ((confirmed: boolean) => void) | undefined

  function request(prompt: string): Promise<boolean> {
    if (resolve) return Promise.resolve(false)
    message.value = prompt
    return new Promise<boolean>(done => { resolve = done })
  }

  function settle(confirmed: boolean) {
    const done = resolve
    resolve = undefined
    message.value = null
    done?.(confirmed)
  }

  return { message, request, settle }
}

export function useConfirmation() {
  const confirmation = createConfirmation()
  onUnmounted(() => confirmation.settle(false))
  return confirmation
}
