import {createServer} from 'node:http';
import {readFile} from 'node:fs/promises';
import {extname} from 'node:path';
import {fileURLToPath} from 'node:url';

const dev=process.argv.includes('--dev');
const port=Number(process.env.PORT ?? 5173);
const host=process.env.HOST ?? '127.0.0.1';
const dist=new URL('./dist/',import.meta.url);
const mime:Record<string,string>={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8',
  '.css':'text/css; charset=utf-8','.ttf':'font/ttf','.svg':'image/svg+xml','.json':'application/json'};
if(!dev) {
  try {await readFile(new URL('index.html',dist));}
  catch {console.error('Build the site first with npm run build.');process.exit(1);}
}
const server=createServer((req,res)=>{
  if(vite) {
    vite.middlewares(req,res,()=>res.writeHead(404).end('Not found'));
    return;
  }
  void (async()=>{
    if(req.method!=='GET' && req.method!=='HEAD') {res.writeHead(405,{'Allow':'GET, HEAD'}).end();return;}
    const path=new URL(req.url ?? '/', 'http://localhost').pathname;
    const file=path==='/' ? 'index.html' : path.slice(1);
    if(!/^(index\.html|sw\.js|assets\/[\w.-]+)$/.test(file)) {res.writeHead(404).end('Not found');return;}
    try {
      const data=await readFile(new URL(file,dist));
      res.writeHead(200,{'Content-Type':mime[extname(file)] ?? 'application/octet-stream',
        'Cache-Control':file.startsWith('assets/')?'public, max-age=31536000, immutable':'no-cache',
        'X-Content-Type-Options':'nosniff'});
      res.end(req.method==='HEAD'?undefined:data);
    } catch {res.writeHead(404).end('Not found');}
  })().catch(()=>{if(!res.headersSent)res.writeHead(400);res.end();});
});
const vite=dev ? await (await import('vite')).createServer({
  root:fileURLToPath(new URL('.',import.meta.url)),
  server:{middlewareMode:true,ws:{server}},appType:'spa'
}) : null;
server.on('error',(error:NodeJS.ErrnoException)=>{
  console.error(error.code==='EADDRINUSE' ? 'Port '+port+' is in use. Set PORT to a free port and try again.' : error.message);
  process.exit(1);
});
server.listen(port,host,()=>console.log('TVM Pro running at http://'+host+':'+port));


