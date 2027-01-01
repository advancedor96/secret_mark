<script setup>
import { computed, onMounted, ref } from 'vue'

const today = new Date()
const selectedMonth = ref(new Date(today.getFullYear(), today.getMonth(), 1))
const markedDates = ref(new Set())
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

function dateKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const todayKey = dateKey(today)
const monthLabel = computed(() => monthFormatter.format(selectedMonth.value))
const monthKey = computed(() => dateKey(selectedMonth.value).slice(0, 7))
const cells = computed(() => {
  const year = selectedMonth.value.getFullYear()
  const month = selectedMonth.value.getMonth()
  const leadingDays = (new Date(year, month, 1).getDay() + 6) % 7
  const daysInMonth = new Date(year, month + 1, 0).getDate()
  const totalCells = Math.ceil((leadingDays + daysInMonth) / 7) * 7

  return Array.from({ length: totalCells }, (_, index) => {
    const date = new Date(year, month, index - leadingDays + 1)
    return {
      key: dateKey(date),
      day: date.getDate(),
      label: dateFormatter.format(date),
      inMonth: date.getMonth() === month && date.getFullYear() === year,
    }
  })
})
const weekCount = computed(() => cells.value.length / 7)

async function responseData(response) {
  const data = await response.json().catch(() => ({}))
  if (!response.ok) throw new Error(data.detail || `Request failed (${response.status})`)
  return data
}

async function loadMarks() {
  const version = ++requestVersion
  const month = monthKey.value
  loading.value = true
  markedDates.value = new Set()
  error.value = ''
  try {
    const data = await responseData(await fetch(`/api/marks?month=${month}`, { cache: 'no-store' }))
    if (version === requestVersion) markedDates.value = new Set(data.dates)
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
    const data = await responseData(await fetch('/api/health', { cache: 'no-store' }))
    marksEnabled.value = data.marksEnabled === true
    if (marksEnabled.value) await loadMarks()
    else loading.value = false
  } catch (cause) {
    loading.value = false
    error.value = `Could not load calendar. ${cause.message}`
  }
}

function changeMonth(offset) {
  if (savingDate.value !== null) return
  const current = selectedMonth.value
  selectedMonth.value = new Date(current.getFullYear(), current.getMonth() + offset, 1)
  if (marksEnabled.value) loadMarks()
}

async function toggleDay(cell) {
  if (!cell.inMonth || !marksEnabled.value || loading.value || savingDate.value !== null) return
  const date = cell.key
  const marked = !markedDates.value.has(date)
  const next = new Set(markedDates.value)
  if (marked) next.add(date)
  else next.delete(date)
  markedDates.value = next
  savingDate.value = date
  error.value = ''

  try {
    await responseData(await fetch(`/api/marks/${date}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ marked }),
    }))
  } catch (cause) {
    const rollback = new Set(markedDates.value)
    if (marked) rollback.delete(date)
    else rollback.add(date)
    markedDates.value = rollback
    error.value = `Could not save date. ${cause.message}`
  } finally {
    savingDate.value = null
  }
}

onMounted(initialize)
</script>

<template>
  <main class="calendar-page">
    <header class="month-header">
      <button type="button" class="month-nav" aria-label="Previous month" :disabled="savingDate !== null" @click="changeMonth(-1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m14.5 5-7 7 7 7" /></svg>
      </button>
      <h1 aria-live="polite">{{ monthLabel }}</h1>
      <button type="button" class="month-nav" aria-label="Next month" :disabled="savingDate !== null" @click="changeMonth(1)">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m9.5 5 7 7-7 7" /></svg>
      </button>
    </header>

    <div class="weekday-row" aria-hidden="true">
      <span v-for="weekday in weekdays" :key="weekday">{{ weekday }}</span>
    </div>

    <div class="calendar-grid" :style="{ '--week-count': weekCount }" role="grid" :aria-label="`${monthLabel} calendar`">
      <div v-for="cell in cells" :key="cell.key" class="grid-cell" role="gridcell">
        <button
          v-if="cell.inMonth"
          type="button"
          class="day-button"
          :class="{ marked: markedDates.has(cell.key), today: cell.key === todayKey }"
          :aria-label="`${cell.label}, ${markedDates.has(cell.key) ? 'marked' : 'unmarked'}`"
          :aria-pressed="markedDates.has(cell.key)"
          :disabled="!marksEnabled || loading || savingDate !== null"
          @click="toggleDay(cell)"
        >
          <span class="day-number">{{ cell.day }}</span>
          <svg v-if="markedDates.has(cell.key)" class="leaf" viewBox="0 0 64 68" aria-hidden="true">
            <path d="M52 7C31 8 15 17 11 34c-3 13 4 25 17 27 17 3 31-19 24-54Z" fill="#d53d35" />
            <path d="M44 13C31 19 24 28 19 39c-3 8-2 14 2 18-10-4-13-15-8-27C19 18 33 10 44 13Z" fill="#ef6554" opacity=".72" />
            <path d="M7 66C21 50 33 34 47 16" fill="none" stroke="#922921" stroke-width="3" stroke-linecap="round" />
            <path d="M25 42 21 27M33 33l14-3M18 51l-2-10" fill="none" stroke="#a52b26" stroke-width="2" stroke-linecap="round" />
          </svg>
        </button>
        <div v-else class="outside-day" aria-hidden="true">{{ cell.day }}</div>
      </div>
    </div>

    <p v-if="error" class="error" role="alert">
      {{ error }} <button type="button" @click="initialize">Retry</button>
    </p>
    <p v-else-if="!loading && !marksEnabled" class="notice">Marking is temporarily unavailable.</p>
    <span class="sr-only" role="status">{{ loading ? 'Loading calendar' : savingDate ? 'Saving date' : '' }}</span>
  </main>
</template>
