import React from 'react';
import {createRoot,hydrateRoot} from 'react-dom/client';
import {BrowserRouter} from 'react-router-dom';
import App from './App.jsx';
import './style.css';
const root=document.getElementById('root');
const initial=JSON.parse(document.getElementById('initial-data')?.textContent||'null');
const app=<BrowserRouter><App initial={initial}/></BrowserRouter>;
if(initial)hydrateRoot(root,app);else createRoot(root).render(app);
