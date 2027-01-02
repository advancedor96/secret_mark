const CACHE = 'secret-mark-v1'

// Cache the page and the hashed assets it references, so the first visit is enough to open offline.
async function cacheShell() {
  const cache = await caches.open(CACHE)
  const response = await fetch('/', { cache: 'no-store' })
  if (!response.ok) throw new Error(`Could not cache page (${response.status})`)
  const html = await response.clone().text()
  const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((match) => match[1])
  await cache.addAll(assets)
  await cache.put('/', response)
}

async function loadPage(request) {
  const cache = await caches.open(CACHE)
  try {
    // Skip the browser's HTTP cache, so a new deployment shows up on the next visit.
    const response = await fetch(request, { cache: 'reload' })
    if (response.ok) await cache.put('/', response.clone())
    return response
  } catch (error) {
    const cached = await cache.match('/')
    if (cached) return cached
    throw error
  }
}

async function loadAsset(request) {
  const cache = await caches.open(CACHE)
  const cached = await cache.match(request)
  if (cached) return cached
  const response = await fetch(request)
  if (response.ok) await cache.put(request, response.clone())
  return response
}

self.addEventListener('install', (event) => {
  self.skipWaiting()
  event.waitUntil(cacheShell())
})

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const names = await caches.keys()
    await Promise.all(names.filter((name) => name !== CACHE).map((name) => caches.delete(name)))
    await self.clients.claim()
  })())
})

self.addEventListener('fetch', (event) => {
  const { request } = event
  const url = new URL(request.url)
  // Everything else, including /api, always goes to the network.
  if (request.method !== 'GET' || url.origin !== self.location.origin) return
  if (request.mode === 'navigate' && url.pathname === '/') event.respondWith(loadPage(request))
  else if (url.pathname.startsWith('/assets/')) event.respondWith(loadAsset(request))
})
