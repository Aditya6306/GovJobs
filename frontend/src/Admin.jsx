import React,{useEffect,useState} from 'react';
import {request,mutate} from './api.js';
import {Details} from './App.jsx';
export default function Admin(){
 const [auth,setAuth]=useState(null),[error,setError]=useState(''),[data,setData]=useState(null),[busy,setBusy]=useState(false),[selected,setSelected]=useState(null);
 async function refresh(){
  const [queue,counts,logs,discovery]=await Promise.all(['/api/admin/notices','/api/admin/counts','/api/admin/logs','/api/admin/discovery'].map(p=>request(p)));
  setData({queue,counts,logs,discovery});
 }
 async function check(){try{await request('/api/admin/me');setAuth(true);await refresh();}catch(e){if(e.status===401||e.status===403)setAuth(false);else setError('Unable to connect to the admin API.');}}
 useEffect(()=>{check();},[]);
 useEffect(()=>{if(!auth||!data?.discovery.running)return;const timer=setInterval(()=>refresh().catch(()=>{}),10000);return()=>clearInterval(timer);},[auth,data?.discovery.running]);
 async function action(fn){setBusy(true);setError('');try{await fn();}catch(e){setError(e.message);if(e.status===401)setAuth(false);}finally{setBusy(false);}}
 function login(e){e.preventDefault();const form=new FormData(e.currentTarget);action(async()=>{await mutate('/api/admin/login',new URLSearchParams(form));setAuth(true);await refresh();});}
 if(auth===null)return <p role="status">{error||'Checking administrator session…'}</p>;
 if(!auth)return <section className="panel login"><h1>Administrator login</h1><form onSubmit={login}><label>Username<input name="username" autoComplete="username" required/></label><label>Password<input type="password" name="password" autoComplete="current-password" required/></label><button disabled={busy}>Sign in</button></form>{error&&<p role="alert">{error}</p>}</section>;
 const current=data?.queue.find(x=>x.notice.id===selected);
 return <><div className="heading"><h1>Admin dashboard</h1><button onClick={()=>action(async()=>{await mutate('/api/admin/logout');setAuth(false);setData(null);})} disabled={busy}>Sign out</button></div>
 {error&&<p role="alert" className="error">{error}</p>}
 {data&&<><div className="stats">{Object.entries(data.counts).map(([k,v])=><div key={k}><strong>{v}</strong><span>{k}</span></div>)}</div>
 <section className="panel admin-panel"><h2>Automation</h2><p>Crawling: {data.discovery.enabled?'enabled':'disabled'} · AI: {data.discovery.aiConfigured?'configured':'not configured'} · {data.discovery.running?'Scanning':'Idle'}</p><button disabled={busy||!data.discovery.enabled||!data.discovery.aiConfigured||data.discovery.running} onClick={()=>action(async()=>{await mutate('/api/admin/discovery/scan');await refresh();})}>Run discovery scan</button> <button className="secondary" disabled={busy} onClick={()=>action(refresh)}>Refresh</button>
 <h3>Official sources</h3><ul>{data.discovery.sources.map(s=><li key={s.url}><a href={s.url} target="_blank" rel="noreferrer">{s.name}</a></li>)}</ul></section>
 <section className="panel admin-panel"><h2>Pending approval</h2><p>Read the extracted evidence and official notice before publishing.</p>{!data.queue.length&&<p>No drafts awaiting review.</p>}
 {data.queue.map(({notice:n})=><div className="queue" key={n.id}><div><strong>{n.title}</strong><small>{n.kind} · {n.sourceName}{n.details?.publishedRevision?' · Update to published notice':''}</small></div><button className="secondary" onClick={()=>setSelected(selected===n.id?null:n.id)}>Review</button></div>)}</section>
 {current&&<section className="review"><Details notice={current.notice} review/><div className="panel admin-panel"><h2>Source evidence</h2><pre>{current.evidence}</pre><div className="actions"><button disabled={busy} onClick={()=>{if(window.confirm('I have checked the official notice. Publish this draft?'))action(async()=>{await mutate('/api/admin/notices/'+selected+'/approve');setSelected(null);await refresh();});}}>Approve & publish</button><button className="danger" disabled={busy} onClick={()=>{if(window.confirm('Reject this draft?'))action(async()=>{await mutate('/api/admin/notices/'+selected+'/reject');setSelected(null);await refresh();});}}>Reject</button></div></div></section>}
 <section className="panel admin-panel"><h2>Recent scan logs</h2>{data.logs.length?data.logs.map(l=><div key={l.created_at+l.source_name+l.message} className="log"><small>{l.created_at} · {l.source_name}</small>{l.message}</div>):<p>No scans recorded.</p>}</section></>}
 </>;
}
