import {createHash} from 'node:crypto';
import {readdir,readFile,writeFile} from 'node:fs/promises';

const dist=new URL('./dist/',import.meta.url);
const files=(await readdir(new URL('assets/',dist))).sort().map(file=>'/assets/'+file);
const index=await readFile(new URL('index.html',dist));
const version=createHash('sha256').update(index).update(files.join('\n')).digest('hex').slice(0,16);
const source=`
const cacheName = 'tvm-web-${version}';
const assets = ${JSON.stringify(['/','/index.html','/manifest.webmanifest','/icon.png','/icon192.png',...files])};
self.addEventListener('install', event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll(assets)));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('tvm-web-') && key !== cacheName).map(key => caches.delete(key)))));
});
self.addEventListener('fetch', event => {
  const url = new URL(event.request.url);
  if (event.request.method !== 'GET' || url.origin !== self.location.origin) return;
  if (event.request.mode === 'navigate' && ['/', '/index.html'].includes(url.pathname)) {
    event.respondWith(fetch(event.request).catch(() => caches.open(cacheName).then(cache => cache.match('/'))));
    return;
  }
  if (assets.includes(url.pathname)) {
    event.respondWith(caches.open(cacheName).then(async cache => (await cache.match(url.pathname)) ?? fetch(event.request)));
  }
});
`;
await writeFile(new URL('sw.js',dist),source);
