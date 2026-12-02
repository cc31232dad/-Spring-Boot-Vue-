<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { errorMessage } from '../../api/auth'
import type { Address } from '../../api/userCenter'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
import { useUserCenterStore } from '../../stores/userCenter'

const store = useUserCenterStore()
const confirmation = useConfirmation()
const visible = ref(false)
const editingId = ref<number>()
const busy = ref(false)
const error = ref('')
const nameInput = ref<HTMLInputElement | null>(null)
const form = ref({ name: '', phone: '', province: '', city: '', district: '', detail: '' })

async function openForm(address?: Address) {
  editingId.value = address?.id
  form.value = {
    name: address?.name ?? '',
    phone: address?.phone ?? '',
    province: address?.province ?? '',
    city: address?.city ?? '',
    district: address?.district ?? '',
    detail: address?.detail ?? '',
  }
  error.value = ''
  visible.value = true
  await nextTick()
  nameInput.value?.focus()
}

async function update(operation: () => Promise<unknown>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try { await operation() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busy.value = false }
}

function save() {
  return update(async () => {
    await store.saveAddress(form.value, editingId.value)
    visible.value = false
  })
}

async function remove(id: number) {
  if (!await confirmation.request('确定删除这个地址吗？')) return
  await update(() => store.removeAddress(id))
  if (!error.value && editingId.value === id) visible.value = false
}

onMounted(() => update(store.loadAddresses))
</script>

<template>
  <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
  <div class="user-heading">
    <h1>收货地址</h1>
    <button type="button" :disabled="busy" @click="openForm()">新增地址</button>
  </div>
  <p v-if="error" class="form-error" role="alert">{{ error }}</p>
  <p v-if="!store.addresses.length && !visible && !busy && !error" class="shop-state">暂无收货地址。</p>
  <div class="address-list">
    <article v-for="address in store.addresses" :key="address.id" class="address-card">
      <div>
        <strong>{{ address.name }}</strong>
        <span>{{ address.phone.slice(0, 3) }}****{{ address.phone.slice(-4) }}</span>
        <em v-if="address.isDefault">默认地址</em>
        <p>{{ address.province }}{{ address.city }}{{ address.district }}{{ address.detail }}</p>
      </div>
      <div class="address-actions">
        <button v-if="!address.isDefault" type="button" :disabled="busy" @click="update(() => store.makeDefault(address.id))">设为默认</button>
        <button type="button" :disabled="busy" @click="openForm(address)">编辑</button>
        <button type="button" :disabled="busy" @click="remove(address.id)">删除</button>
      </div>
    </article>
  </div>
  <form v-if="visible" class="user-panel address-form" @submit.prevent="save">
    <h2>{{ editingId ? '编辑地址' : '新增地址' }}</h2>
    <div class="form-grid">
      <label>收货人姓名<input ref="nameInput" v-model.trim="form.name" maxlength="50" required /></label>
      <label>手机号码<input v-model.trim="form.phone" type="tel" inputmode="tel" maxlength="11" pattern="1[0-9]{10}" required /></label>
      <label>省份<input v-model.trim="form.province" maxlength="50" required /></label>
      <label>城市<input v-model.trim="form.city" maxlength="50" required /></label>
      <label>区／县<input v-model.trim="form.district" maxlength="50" required /></label>
      <label>街道门牌号<input v-model.trim="form.detail" maxlength="255" required /></label>
    </div>
    <button type="submit" :disabled="busy">保存地址</button>
    <button type="button" class="secondary-button" :disabled="busy" @click="visible = false">取消</button>
  </form>
</template>
