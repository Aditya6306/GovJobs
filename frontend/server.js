import express from 'express';
import {createProxyMiddleware} from 'http-proxy-middleware';
import {readFile} from 'node:fs/promises';
import {render} from './dist-server/entry-server.js';
const app=express();
app.disable('x-powered-by');
const backend=(process.env.BACKEND_URL||'http://localhost:8080').replace(/\/$/,'');
const site=(process.env.SITE_URL||'http://localhost:3000').replace(/\/$/,'');
const template=await readFile(new URL('./dist/index.html',import.meta.url),'utf8');
const escape=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
async function api(path){
 const r=await fetch(backend+path,{signal:AbortSignal.timeout(12000)});
 if(!r.ok){const e=new Error('API failed');e.status=r.status;throw e;}
 return r.json();
}
app.use(createProxyMiddleware({pathFilter:path=>path.startsWith('/api/'),target:backend,changeOrigin:true}));
app.use('/assets',express.static(new URL('./dist/assets',import.meta.url).pathname,{immutable:true,maxAge:'1y'}));
app.get('/robots.txt',(req,res)=>res.type('text/plain').send('User-agent: *\nDisallow: /admin\nDisallow: /api/\nSitemap: '+site+'/sitemap.xml\n'));
app.get('/sitemap.xml',async(req,res)=>{
 try{
  const paths=['/','/jobs','/admit-cards','/results','/answer-keys','/about'];
  for(let page=0;page<499;page++){
   const {items,hasMore}=await api('/api/public/notices?size=100&page='+page);
   paths.push(...items.map(n=>'/notice/'+n.id));if(!hasMore)break;
  }
  res.type('application/xml').send('<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">'+paths.map(p=>'<url><loc>'+escape(site+p)+'</loc></url>').join('')+'</urlset>');
 }catch{res.sendStatus(503);}
});
app.get('*',async(req,res)=>{
 try{
  const {html,initial,status,title}=await render(req.originalUrl,api);
  const admin=req.path.startsWith('/admin');
  const meta=admin?'<meta name="robots" content="noindex,nofollow">':'<meta name="description" content="'+escape(title+' — official recruitment notices and updates on GovJobs.')+'"><link rel="canonical" href="'+escape(site+req.path)+'">';
  const data=JSON.stringify(initial).replace(/</g,'\\u003c').replace(/\u2028/g,'\\u2028').replace(/\u2029/g,'\\u2029');
  const output=template.replace(/<title>.*?<\/title>/,'<title>'+escape(title)+' | GovJobs</title>').replace('<!--head-->',()=>meta).replace('<!--app-->',()=>html).replace('<!--data-->',()=>'<script id="initial-data" type="application/json">'+data+'</script>');
  res.set('Cache-Control',admin?'no-store':'public, max-age=0, must-revalidate').status(status).type('html').send(output);
 }catch{res.sendStatus(500);}
});
app.listen(Number(process.env.PORT||3000),'0.0.0.0');
