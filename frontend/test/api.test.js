import test from 'node:test';
import assert from 'node:assert/strict';
import {loadPublic} from '../src/api.js';
test('homepage requests each notice category',async()=>{
 const requests=[];
 const data=await loadPublic('/','',async path=>{requests.push(path);return {items:[],hasMore:false};});
 assert.equal(data.sections.length,4);assert.equal(requests.length,4);
});
test('invalid pagination defaults to first page',async()=>{
 const data=await loadPublic('/jobs','?page=-1&q=graduate',async path=>{assert.match(path,/page=0/);return {items:[]};});
 assert.equal(data.q,'graduate');
});
