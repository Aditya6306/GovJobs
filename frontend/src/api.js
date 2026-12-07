export async function request(path,options={}){
 const res=await fetch(path,{credentials:'same-origin',...options});
 if(!res.ok){const error=new Error('Request failed ('+res.status+')');error.status=res.status;throw error;}
 if(res.status===204||res.status===202)return null;
 return res.json();
}
export async function mutate(path,body){
 const csrf=await request('/api/auth/csrf');
 return request(path,{method:'POST',headers:{[csrf.headerName]:csrf.token,...(body?{'Content-Type':'application/x-www-form-urlencoded'}:{})},body});
}
export const categories=[
 {path:'/jobs',kind:'JOB',label:'Latest Jobs'},
 {path:'/admit-cards',kind:'ADMIT_CARD',label:'Admit Cards'},
 {path:'/results',kind:'RESULT',label:'Results'},
 {path:'/answer-keys',kind:'ANSWER_KEY',label:'Answer Keys'}
];
export async function loadPublic(pathname,search,api=request){
 if(pathname==='/'){
  const sections=await Promise.all(categories.map(async c=>({...c,...await api('/api/public/notices?kind='+c.kind+'&size=10')})));
  return {sections,title:'Latest government jobs, admit cards and results'};
 }
 const category=categories.find(c=>c.path===pathname);
 if(category){
  const p=new URLSearchParams(search);let page=Number(p.get('page')||0);
  if(!Number.isInteger(page)||page<0||page>10000)page=0;
  const q=(p.get('q')||'').slice(0,200);
  const data=await api('/api/public/notices?'+new URLSearchParams({kind:category.kind,q,page:String(page),size:'30'}));
  return {...data,category,page,q,title:category.label};
 }
 const match=pathname.match(/^\/notice\/([0-9a-f-]{36})$/i);
 if(match){
  try{const notice=await api('/api/public/notices/'+match[1]);return {notice,title:notice.title};}
  catch(e){if(e.status===404)return {notFound:true,title:'Notice not found'};throw e;}
 }
 if(pathname==='/about')return {title:'About GovJobs'};
 if(pathname.startsWith('/admin'))return {title:'Admin'};
 return {notFound:true,title:'Page not found'};
}
