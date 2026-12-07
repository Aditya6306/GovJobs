import React from 'react';
import {renderToString} from 'react-dom/server';
import {StaticRouter} from 'react-router-dom/server.js';
import App from './App.jsx';
import {loadPublic} from './api.js';
export async function render(url,api){
 const parsed=new URL(url,'http://localhost');
 const key=parsed.pathname+parsed.search;
 let data;
 try{data=await loadPublic(parsed.pathname,parsed.search,api);}
 catch{data={error:true,title:'GovJobs temporarily unavailable'};}
 const initial={key,data};
 return {html:renderToString(<StaticRouter location={url}><App initial={initial}/></StaticRouter>),initial,status:data.error?503:data.notFound?404:200,title:data.title};
}
