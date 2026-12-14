import test from 'node:test';
import assert from 'node:assert/strict';
import { PNG } from 'pngjs';
import { compare } from './compare.mjs';
function frame(w=20,h=20) { const p=new PNG({width:w,height:h}); p.data.fill(255); return p; }
test('identical images report zero',()=>{const a=frame();assert.equal(compare(a,frame()).result.mismatched,0);});
test('one changed pixel is detected',()=>{const a=frame(),b=frame();b.data.fill(0,0,3);const r=compare(a,b,{threshold:0});assert.equal(r.result.mismatched,1);assert.equal(r.result.passed,false);});
test('different dimensions are rejected',()=>assert.throws(()=>compare(frame(),frame(21,20)),/dimensions/));
test('invalid tolerance rejected',()=>assert.throws(()=>compare(frame(),frame(),{maxPercent:NaN}),/thresholds/));
