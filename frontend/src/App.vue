<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import leafUrl from './assets/leaf.png?inline' // 直接包進程式，點下去立刻顯示

const today = new Date()
const selectedMonth = ref(new Date(today.getFullYear(), today.getMonth(), 1))
const markedDates = ref(new Set())
const loadedMonths = ref(new Set())
const marksEnabled = ref(false)
const loading = ref(true)
const savingDate = ref(null)
const error = ref('')
const weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const monthFormatter = new Intl.DateTimeFormat('en-US', { month: 'long', year: 'numeric' })
const dateFormatter = new Intl.DateTimeFormat('en-US', {
  weekday: 'long', month: 'long', day: 'numeric', year: 'numeric',
})
let requestVersion = 0
let reloadAfterSave = false
let loadController = null
let loadTimer = null
const SLIDE_DURATION = 260 // 與 style.css 的 .animating 一致
const pendingRequests = ref(0)

function dateKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const todayKey = dateKey(today)
const monthLabel = computed(() => monthFormatter.format(selectedMonth.value))
// 前一個月、目前月份、下一個月；滑動時旁邊的月份才看得到
const panels = computed(() => [-1, 0, 1].map((offset) => {
  const year = selectedMonth.value.getFullYear()
  const month = selectedMonth.value.getMonth() + offset
  const first = new Date(year, month, 1)
  const cells = monthCells(first)
  return { key: dateKey(first), offset, label: monthFormatter.format(first), cells, weekCount: cells.length / 7 }
}))

function monthCells(first) {
  const year = first.getFullYear()
  const month = first.getMonth()
  const leadingDays = (first.getDay() + 6) % 7
  const daysInMonth = new Date(year, month + 1, 0).getDate()
  const totalCells = Math.ceil((leadingDays + daysInMonth) / 7) * 7

  return Array.from({ length: totalCells }, (_, index) => {
    const date = new Date(year, month, index - leadingDays + 1)
    const key = dateKey(date)
    return {
      key,
      monthKey: key.slice(0, 7),
      day: date.getDate(),
      label: dateFormatter.format(date),
      inMonth: date.getMonth() === month,
    }
  })
}

// 所有 API 都經過這裡，進行中就會顯示轉圈圈
async function callApi(url, options = {}) {
  pendingRequests.value++
  try {
    const response = await fetch(url, { cache: 'no-store', ...options })
    const data = await response.json().catch(() => ({}))
    if (!response.ok) throw new Error(data.detail || `Request failed (${response.status})`)
    return data
  } finally {
    pendingRequests.value--
  }
}

// 放棄還沒完成的讀取，它的結果不會再被使用
function cancelLoad() {
  clearTimeout(loadTimer)
  requestVersion++
  loadController?.abort()
  loading.value = false
}

async function loadMarks() {
  // 儲存中讀到的可能是舊資料，等儲存完再讀
  if (savingDate.value !== null) {
    reloadAfterSave = true
    return
  }
  cancelLoad()
  const version = requestVersion
  loadController = new AbortController()
  // 只讀目前畫面：當月，加上月初月底露出的鄰月日期
  const months = [...new Set(panels.value[1].cells.map((cell) => cell.monthKey))]
  loading.value = true
  try {
    const data = await callApi(`/api/marks?month=${months.join(',')}`, { signal: loadController.signal })
    if (version !== requestVersion) return
    const otherMonths = [...markedDates.value].filter((date) => !months.includes(date.slice(0, 7)))
    markedDates.value = new Set([...otherMonths, ...data.dates])
    loadedMonths.value = new Set([...loadedMonths.value, ...months])
  } catch (cause) {
    if (version === requestVersion) error.value = `Could not load calendar. ${cause.message}`
  } finally {
    if (version === requestVersion) loading.value = false
  }
}

async function initialize() {
  loading.value = true
  error.value = ''
  try {
    const data = await callApi('/api/health')
    marksEnabled.value = data.marksEnabled === true
    if (marksEnabled.value) await loadMarks()
    else loading.value = false
  } catch (cause) {
    loading.value = false
    error.value = `Could not load calendar. ${cause.message}`
  }
}

const track = ref(null)
const DIRECTION_DISTANCE = 8
const FLICK_DISTANCE = 30
const FLICK_SPEED = 0.3
let gesture = null

function moveTrack(x, animate = false) {
  track.value.classList.toggle('animating', animate)
  track.value.style.transform = `translateX(${x}px)`
}

function trackPosition() {
  return new DOMMatrixReadOnly(getComputedStyle(track.value).transform).m41
}

// 先換月份並把畫面補回原位，再滑到定位，所以看起來是連續的
async function changeMonth(offset) {
  const width = track.value.clientWidth
  const position = trackPosition() + offset * width
  const current = selectedMonth.value
  selectedMonth.value = new Date(current.getFullYear(), current.getMonth() + offset, 1)
  error.value = ''
  cancelLoad()
  // 滑動停下來才讀取；連續滑動時只讀最後停下的月份
  if (marksEnabled.value) loadTimer = setTimeout(loadMarks, SLIDE_DURATION)
  await nextTick()
  moveTrack(Math.max(-width, Math.min(width, position)))
  track.value.getBoundingClientRect() // 套用起點，transition 才會從這裡開始
  moveTrack(0, true)
}

function cancelGesture() {
  if (gesture?.horizontal) moveTrack(0, true)
  gesture = null
}

function onTouchStart(event) {
  cancelGesture()
  // 多指操作或畫面已放大時，不當成切換月份
  if (event.touches.length !== 1 || (window.visualViewport?.scale ?? 1) > 1.01) return
  const touch = event.touches[0]
  gesture = { x: touch.clientX, y: touch.clientY, time: event.timeStamp, base: 0, horizontal: false }
}

function onTouchMove(event) {
  if (!gesture) return
  const touch = event.touches[0]
  const dx = touch.clientX - gesture.x
  if (!gesture.horizontal) {
    const dy = touch.clientY - gesture.y
    if (Math.max(Math.abs(dx), Math.abs(dy)) < DIRECTION_DISTANCE) return
    if (Math.abs(dx) <= Math.abs(dy)) {
      gesture = null
      return
    }
    gesture.horizontal = true
    gesture.base = trackPosition() // 上一次的動畫可能還沒結束
  }
  const width = track.value.clientWidth
  moveTrack(Math.max(-width, Math.min(width, gesture.base + dx)))
}

function onTouchEnd(event) {
  if (!gesture?.horizontal) {
    gesture = null
    return
  }
  const dx = event.changedTouches[0].clientX - gesture.x
  const speed = Math.abs(dx) / Math.max(1, event.timeStamp - gesture.time)
  const farEnough = Math.abs(dx) > track.value.clientWidth / 4
  const flicked = Math.abs(dx) > FLICK_DISTANCE && speed > FLICK_SPEED
  if (!farEnough && !flicked) {
    cancelGesture()
    return
  }
  gesture = null
  changeMonth(dx < 0 ? 1 : -1)
}

function canToggle(cell) {
  return marksEnabled.value && loadedMonths.value.has(cell.monthKey) && savingDate.value === null
}

async function toggleDay(cell) {
  if (!canToggle(cell)) return
  if (loading.value) {
    // 讀取中的結果不含這次修改，捨棄後重讀
    cancelLoad()
    reloadAfterSave = true
  }
  const date = cell.key
  const marked = !markedDates.value.has(date)
  const next = new Set(markedDates.value)
  if (marked) next.add(date)
  else next.delete(date)
  markedDates.value = next
  savingDate.value = date
  error.value = ''

  try {
    await callApi(`/api/marks/${date}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ marked }),
    })
  } catch (cause) {
    const rollback = new Set(markedDates.value)
    if (marked) rollback.delete(date)
    else rollback.add(date)
    markedDates.value = rollback
    error.value = `Could not save date. ${cause.message}`
  } finally {
    savingDate.value = null
    if (reloadAfterSave) {
      reloadAfterSave = false
      loadMarks()
    }
  }
}

onMounted(initialize)
</script>

<template>
  <main
    class="calendar-page"
    @touchstart.passive="onTouchStart"
    @touchmove.passive="onTouchMove"
    @touchend.passive="onTouchEnd"
    @touchcancel.passive="cancelGesture"
  >
    <header class="month-header">
      <button type="button" class="month-nav" aria-label="Previous month" @click="changeMonth(-1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m14.5 5-7 7 7 7" /></svg>
      </button>
      <h1 aria-live="polite">{{ monthLabel }}</h1>
      <button type="button" class="month-nav" aria-label="Next month" @click="changeMonth(1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m9.5 5 7 7-7 7" /></svg>
      </button>
    </header>

    <div class="weekday-row" aria-hidden="true">
      <span v-for="weekday in weekdays" :key="weekday">{{ weekday }}</span>
    </div>

    <div class="calendar-viewport">
      <div ref="track" class="calendar-track">
        <div
          v-for="panel in panels"
          :key="panel.key"
          class="calendar-grid"
          :style="{ '--week-count': panel.weekCount, transform: `translateX(${panel.offset * 100}%)` }"
          :inert="panel.offset !== 0"
          :aria-hidden="panel.offset !== 0"
          role="grid"
          :aria-label="`${panel.label} calendar`"
        >
          <div v-for="cell in panel.cells" :key="cell.key" class="grid-cell" role="gridcell">
            <button
              type="button"
              class="day-button"
              :class="{ outside: !cell.inMonth, marked: markedDates.has(cell.key), today: cell.key === todayKey }"
              :aria-label="`${cell.label}, ${markedDates.has(cell.key) ? 'marked' : 'unmarked'}`"
              :aria-pressed="markedDates.has(cell.key)"
              :disabled="!canToggle(cell)"
              @click="toggleDay(cell)"
            >
              <span class="day-number">{{ cell.day }}</span>
              <img v-if="markedDates.has(cell.key)" class="leaf" :src="leafUrl" alt="" draggable="false" />
            </button>
          </div>
        </div>
      </div>
      <div v-if="pendingRequests > 0" class="spinner" aria-hidden="true"></div>
    </div>

    <p v-if="error" class="error" role="alert">
      {{ error }} <button type="button" @click="initialize">Retry</button>
    </p>
    <p v-else-if="!loading && !marksEnabled" class="notice">Marking is temporarily unavailable.</p>
    <span class="sr-only" role="status">{{ loading ? 'Loading calendar' : savingDate ? 'Saving date' : '' }}</span>
  </main>
</template>
