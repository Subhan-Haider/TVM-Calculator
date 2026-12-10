import express from 'express';
import {createServer} from 'node:http';
import {existsSync} from 'node:fs';
import {fileURLToPath} from 'node:url';

const dev = process.argv.includes('--dev');
const port = Number(process.env.PORT ?? 43117);
const host = process.env.HOST ?? '127.0.0.1';
const root = fileURLToPath(new URL('.', import.meta.url));
const dist = fileURLToPath(new URL('./dist/', import.meta.url));
const app = express();
app.disable('x-powered-by');
app.get('/api/health', (_req, res) => res.json({status: 'ok'}));
const server = createServer(app);

if (dev) {
  const {createServer: createViteServer} = await import('vite');
  const vite = await createViteServer({
    root,
    server: {middlewareMode: true, ws: {server}},
    appType: 'spa'
  });
  app.use(vite.middlewares);
} else {
  if (!existsSync(new URL('./dist/index.html', import.meta.url))) {
    throw Error('Build the site first with npm run build.');
  }
  app.use(express.static(dist));
}

server.on('error', (error: NodeJS.ErrnoException) => {
  console.error(error.code === 'EADDRINUSE' ? 'Set PORT to a free port and try again.' : error.message);
  process.exit(1);
});
server.listen(port, host, () => console.log('TVM Pro running at http://' + host + ':' + port));
