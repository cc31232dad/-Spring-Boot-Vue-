<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { ChevronLeft, ChevronRight, Pause, Play } from '@lucide/vue'
import orchard from '../assets/orchard-harvest.webp'
import blueberries from '../assets/blueberry-harvest.webp'
import vegetables from '../assets/market-vegetables.webp'
import tea from '../assets/tea-harvest.webp'

const slides = [
  { src: orchard, label: '果园柑橘', alt: '果园里装满刚采摘柑橘的木箱' },
  { src: blueberries, label: '高原蓝莓', alt: '蓝莓田边盛满鲜蓝莓的藤篮' },
  { src: vegetables, label: '时令蔬菜', alt: '菜地旁竹篮里的番茄和绿叶蔬菜' },
  { src: tea, label: '茶园新叶', alt: '茶园旁竹筛里刚采下的嫩茶叶' }
]
const intervalMs = 5000
const carousel = ref<HTMLElement>()
const active = ref(0)
const direction = ref(1)
const playing = ref(false)
const hovering = ref(false)
const focused = ref(false)
const hidden = ref(false)
const announcement = ref('')
const transitionName = computed(() => direction.value > 0 ? 'slide-next' : 'slide-back')
let timer: number | undefined
let motion: MediaQueryList | undefined
let touchStart: { id: number; x: number; y: number } | undefined
let preloaded = false

function select(index: number, delta: number, manual = true) {
  if (index === active.value) return
  direction.value = delta
  active.value = index
  announcement.value = manual ? `第 ${index + 1} 张，共 ${slides.length} 张，${slides[index].label}` : ''
}

function move(step: number, manual = true) {
  select((active.value + step + slides.length) % slides.length, step, manual)
}

function stopTimer() {
  window.clearTimeout(timer)
  timer = undefined
}

function schedule() {
  stopTimer()
  if (playing.value && !hovering.value && !focused.value && !hidden.value) {
    timer = window.setTimeout(() => move(1, false), intervalMs)
  }
}

function updateVisibility() {
  hidden.value = document.hidden
}

function updateMotion() {
  playing.value = !motion?.matches
}

function updateFocus(event: FocusEvent) {
  focused.value = event.relatedTarget instanceof Node && (carousel.value?.contains(event.relatedTarget) ?? false)
}

function onPointerDown(event: PointerEvent) {
  if (event.pointerType !== 'mouse' && event.isPrimary) {
    touchStart = { id: event.pointerId, x: event.clientX, y: event.clientY }
  }
}

function onPointerUp(event: PointerEvent) {
  if (!touchStart || touchStart.id !== event.pointerId) return
  const dx = event.clientX - touchStart.x
  const dy = event.clientY - touchStart.y
  touchStart = undefined
  if (Math.abs(dx) > 36 && Math.abs(dx) > Math.abs(dy) * 1.2) move(dx < 0 ? 1 : -1)
}

function preloadPhotos() {
  if (preloaded) return
  preloaded = true
  for (const slide of slides.slice(1)) {
    const image = new Image()
    image.fetchPriority = 'low'
    image.src = slide.src
  }
}

watch([playing, active, hovering, focused, hidden], schedule)

onMounted(() => {
  motion = window.matchMedia('(prefers-reduced-motion: reduce)')
  updateVisibility()
  updateMotion()
  document.addEventListener('visibilitychange', updateVisibility)
  motion.addEventListener('change', updateMotion)
})

onUnmounted(() => {
  stopTimer()
  document.removeEventListener('visibilitychange', updateVisibility)
  motion?.removeEventListener('change', updateMotion)
})
</script>

<template>
  <div ref="carousel" class="hero-carousel" role="region" aria-roledescription="轮播"
       aria-label="产地图片"
       @pointerenter="hovering = $event.pointerType === 'mouse'"
       @pointerleave="hovering = false"
       @focusin="focused = true" @focusout="updateFocus">
    <div class="hero-viewport"
         @pointerdown="onPointerDown" @pointerup="onPointerUp" @pointercancel="touchStart = undefined">
      <Transition :name="transitionName" @before-leave="element => element.setAttribute('aria-hidden', 'true')">
        <img :key="active" :src="slides[active].src" :alt="slides[active].alt" class="hero-slide"
             :fetchpriority="active === 0 ? 'high' : 'auto'" draggable="false" @load="preloadPhotos" />
      </Transition>
    </div>
    <button class="hero-arrow hero-prev" type="button" aria-label="上一张图片" @click="move(-1)">
      <ChevronLeft :size="21" aria-hidden="true" />
    </button>
    <button class="hero-arrow hero-next" type="button" aria-label="下一张图片" @click="move(1)">
      <ChevronRight :size="21" aria-hidden="true" />
    </button>
    <div class="hero-controls">
      <div class="hero-indicators" role="group" aria-label="选择图片">
        <button v-for="(slide, index) in slides" :key="slide.src" type="button"
                :aria-label="`第 ${index + 1} 张：${slide.label}`" :aria-pressed="index === active"
                @click="select(index, index - active)" />
      </div>
      <button class="hero-playback" type="button" :aria-label="playing ? '暂停轮播' : '播放轮播'" @click="playing = !playing">
        <Pause v-if="playing" :size="15" aria-hidden="true" />
        <Play v-else :size="15" aria-hidden="true" />
      </button>
    </div>
    <span class="sr-only" role="status">{{ announcement }}</span>
  </div>
</template>

<style scoped>
.hero-carousel { position: relative; min-width: 0; height: 100%; background: #d9d6bd; overflow: hidden; }
.hero-viewport { position: absolute; inset: 0; overflow: hidden; touch-action: pan-y; }
.hero-slide { position: absolute; inset: 0; width: 100%; height: 100%; display: block; object-fit: cover; user-select: none; }
.hero-carousel button { display: grid; place-items: center; padding: 0; border: 0; color: #fff; }
.hero-arrow, .hero-playback, .hero-indicators { background: #221e17d9; }
.hero-arrow { position: absolute; top: 50%; translate: 0 -50%; width: 38px; height: 38px; border-radius: 50%; }
.hero-prev { left: 14px; }
.hero-next { right: 14px; }
.hero-controls { position: absolute; inset: auto 0 14px; display: flex; justify-content: center; align-items: center; gap: 7px; pointer-events: none; }
.hero-controls > * { pointer-events: auto; }
.hero-indicators { display: flex; align-items: center; border-radius: 19px; padding: 2px 5px; }
.hero-indicators button { width: 23px; height: 28px; background: transparent; border-radius: 5px; }
.hero-indicators button:hover { background: #ffffff24; }
.hero-indicators button::before { content: ''; width: 6px; height: 6px; border-radius: 10px; background: #d8d4c9; transition: width 160ms; }
.hero-indicators button[aria-pressed="true"]::before { width: 15px; background: #fff; }
.hero-playback { width: 32px; height: 32px; border-radius: 50%; }
.hero-carousel .hero-arrow:hover, .hero-carousel .hero-playback:hover { background: #221e17; }
.hero-carousel button:focus-visible { outline: 2px solid #fff; outline-offset: 2px; }
.slide-next-enter-active, .slide-next-leave-active, .slide-back-enter-active, .slide-back-leave-active { transition: transform 460ms cubic-bezier(.22, .75, .28, 1); }
.slide-next-enter-from, .slide-back-leave-to { transform: translateX(100%); }
.slide-next-leave-to, .slide-back-enter-from { transform: translateX(-100%); }
@media (max-width: 760px) {
  .hero-carousel .hero-arrow { width: 29px; height: 29px; }
  .hero-arrow svg { width: 17px; height: 17px; }
  .hero-prev { left: 6px; }
  .hero-next { right: 6px; }
  .hero-controls { inset-block-end: 7px; gap: 5px; }
}
@media (max-width: 360px) {
  .hero-controls { gap: 4px; }
  .hero-indicators { padding-inline: 3px; }
  .hero-indicators button { width: 22px; }
  .hero-playback { width: 29px; height: 29px; }
}
@media (prefers-reduced-motion: reduce) {
  .hero-slide, .hero-indicators button::before { transition: none !important; }
}
</style>
