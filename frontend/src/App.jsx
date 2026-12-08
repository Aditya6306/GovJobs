import React,{useEffect,useState} from 'react';
import {Link,useLocation,useNavigate} from 'react-router-dom';
import {categories,loadPublic} from './api.js';
import Admin from './Admin.jsx';
const labels={employer:'Recruiting organization',advertisementNumber:'Advertisement number',eligibility:'Educational qualification / eligibility',vacancies:'Vacancies',ageLimit:'Age limit',applicationFee:'Application fee',applicationStart:'Application starts',deadline:'Last date to apply',examDate:'Exam date',salary:'Salary',selectionProcess:'Selection process',location:'Location',instructions:'Instructions'};
export function OfficialLink({href,children}){
 if(typeof href!=='string'||!href.startsWith('https://'))return null;
 return <a href={href} target="_blank" rel="noopener noreferrer">{children}</a>;
}
function Header(){
 return <><header><div className="wrap masthead"><Link to="/" className="brand">GovJobs <span>India</span></Link><div>Recruitment updates from official sources</div></div></header><nav aria-label="Main navigation"><div className="wrap nav"><Link to="/">Home</Link>{categories.map(c=><Link key={c.path} to={c.path}>{c.label}</Link>)}<Link to="/about">About</Link></div></nav></>;
}
function NoticeList({items=[]}){
 return items.length?<ul className="notices">{items.map(n=><li key={n.id}><Link to={'/notice/'+n.id}>{n.title}</Link><small>{n.sourceName}</small></li>)}</ul>:<p className="empty">No published notices found.</p>;
}
function Search({initial='',path='/jobs'}){
 const [q,setQ]=useState(initial);const navigate=useNavigate();
 useEffect(()=>setQ(initial),[initial]);
 return <form className="search" onSubmit={e=>{e.preventDefault();navigate(path+'?'+new URLSearchParams({q:q.trim()}));}}><label htmlFor="search" className="sr-only">Search recruitment notices</label><input id="search" value={q} onChange={e=>setQ(e.target.value)} maxLength={200} placeholder="Search by exam, qualification or organization"/><button>Search</button></form>;
}
function Home({data}){
 return <><h1>Latest recruitment updates</h1><p className="muted">Find government recruitment notices, hall tickets and examination results in one place.</p><Search/><div className="sections">{data.sections.map(c=><section className="panel" key={c.kind}><h2>{c.label}</h2><NoticeList items={c.items}/><Link className="viewall" to={c.path}>View all {c.label.toLowerCase()} →</Link></section>)}</div></>;
}
function Listing({data}){
 const {category,page,q,items,hasMore}=data;
 const link=n=>category.path+'?'+new URLSearchParams({q,page:String(n)});
 return <><h1>{category.label}</h1><Search initial={q} path={category.path}/><section className="panel"><NoticeList items={items}/></section><div className="pagination">{page>0&&<Link to={link(page-1)}>← Previous</Link>}<span>Page {page+1}</span>{hasMore&&<Link to={link(page+1)}>Next →</Link>}</div></>;
}
export function Details({notice:n,review=false}){
 return <article className="panel details"><h1>{n.title}</h1><p className="muted">{n.sourceName} · {n.kind.replaceAll('_',' ')}</p>
 {n.details?.deadlineIso&&<p>Application deadline: {n.details.deadlineIso}</p>}
 {n.details?.partialEvidence&&<p className="muted" role="note">Only part of the official document was processed. Check the complete notification for missing details before acting.</p>}
 {n.kind==='JOB'&&(!n.details?.officialNotificationUrl&&(n.details?.applicationOnly||n.sourceUrl?.startsWith('https://ibpsreg.ibps.in/')))&&<p role="note" className="muted">This source is an application portal, not necessarily the full advertisement. Verify eligibility, vacancies and fees on the recruiting organization's official website before applying or approving.</p>}
 {review&&n.kind==='JOB'&&<p role="note" className="muted">Core information found: {['employer','eligibility','vacancies','ageLimit','applicationFee','deadline','salary','selectionProcess'].filter(k=>Boolean(n.details?.[k])).length} of 8 fields. This measures completeness, not accuracy. Check category-specific and post-specific rules in the official document.</p>}
 <h2>Important information</h2><dl>{Object.entries(labels).filter(([key])=>n.kind==='JOB'||n.details?.[key]).map(([key,label])=><React.Fragment key={key}><dt>{label}</dt><dd>{n.details?.[key]||'See official notification'}</dd></React.Fragment>)}</dl>
 {n.details?.enriched&&<p role="note" className="muted">Matched the recruiting organization’s advertisement to the application page. Application dates are from the original application page; check both sources.</p>}
 <h2>Official links</h2><div className="links">{n.details?.officialNotificationUrl&&<OfficialLink href={n.details.officialNotificationUrl}>Full official notification PDF ↗</OfficialLink>}<OfficialLink href={n.sourceUrl}>{n.details?.applicationOnly||n.sourceUrl?.startsWith("https://ibpsreg.ibps.in/")?"Official application / source ↗":"Official notification / source ↗"}</OfficialLink>{n.details?.applyUrl&&n.details.applyUrl!==n.sourceUrl&&<OfficialLink href={n.details.applyUrl}>{n.kind==='JOB'?'Application / recruitment link':'Official access / download'} ↗</OfficialLink>}</div>
 <p className="muted">Always confirm dates, eligibility and instructions on the official source. {review?'This is an unpublished draft.':''}</p></article>;
}
function PublicContent({data}){
 if(!data)return <p role="status">Loading notices…</p>;
 if(data.error)return <p role="alert">Unable to load notices. Please try again later.</p>;
 if(data.notFound)return <><h1>Page not found</h1><Link to="/">Return home</Link></>;
 if(data.sections)return <Home data={data}/>;
 if(data.category)return <Listing data={data}/>;
 if(data.notice)return <Details notice={data.notice}/>;
 return <><h1>About GovJobs</h1><p>GovJobs is an independent recruitment information portal. It is not affiliated with the Government of India or any recruiting body. We collect official public notices and review them before publishing. We do not accept applications, collect recruitment fees or guarantee accuracy. Always verify information on the official website.</p></>;
}
export default function App({initial}){
 const location=useLocation();const key=location.pathname+location.search;
 const admin=location.pathname==='/admin'||location.pathname.startsWith('/admin/');
 const [state,setState]=useState(initial);
 useEffect(()=>{
  if(admin||state?.key===key)return;
  let alive=true;
  loadPublic(location.pathname,location.search).then(data=>{if(alive)setState({key,data});}).catch(()=>{if(alive)setState({key,data:{error:true,title:'GovJobs unavailable'}});});
  return()=>{alive=false;};
 },[key,admin,state?.key]);
 const data=state?.key===key?state.data:null;
 useEffect(()=>{document.title=(admin?'Admin':data?.title||'Recruitment updates')+' | GovJobs';},[admin,data]);
 return <><Header/><main className="wrap main">{admin?<Admin/>:<PublicContent data={data}/>}</main><footer><div className="wrap">GovJobs is an independent information portal, not a government website. <Link to="/about">About & disclaimer</Link></div></footer></>;
}
