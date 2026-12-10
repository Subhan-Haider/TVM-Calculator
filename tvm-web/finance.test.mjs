import assert from 'node:assert/strict';
import test from 'node:test';
import {defaults, returns, schedule, solve} from './finance.mjs';
import {calculateModule} from './tools.mjs';

const annual = {...defaults, py:1, cy:1};
const near = (actual, expected, tolerance=1e-6) =>
  assert.ok(Math.abs(actual-expected)<tolerance, `${actual} should be within ${tolerance} of ${expected}`);

test('matches Android annual compound growth and solves every variable in reverse', () => {
  const result = solve('fv',{pv:-10000,pmt:0,rate:5,n:10},annual);
  near(result.value,16288.94626777442);
  for (const key of ['pv','pmt','rate','n']) {
    near(solve(key,result.input,annual).value,result.input[key]);
  }
});

test('matches Android monthly and Canadian semiannual mortgage benchmarks', () => {
  const loan = {pv:300000,fv:0,rate:6,n:360};
  const monthly = solve('pmt',loan,defaults);
  near(monthly.value,-1798.6515754582);
  near(schedule(monthly).at(-1)[5],0);
  const canadian = solve('pmt',{...loan,n:300},{...defaults,cy:2});
  near(canadian.value,-1919.419871);
  near(canadian.ear,.0609);
});

test('handles end and beginning payments and reconciles fractional schedules', () => {
  for (const [timing,expected] of [['end',13816.44796],['begin',14783.59932]]) {
    const config = {...annual,timing};
    const input = {pv:0,pmt:-1000,rate:7,n:10};
    near(solve('fv',input,config).value,expected,1e-4);
    const fractional = solve('fv',{...input,n:2.5},config);
    near(schedule(fractional).at(-1)[5],-fractional.value);
  }
});

test('solves zero and negative rates and reports multiple mathematical roots', () => {
  near(solve('rate',{pv:12000,pmt:-500,n:24,fv:0},defaults).value,0);
  near(solve('fv',{pv:-1000,pmt:0,rate:-2,n:5},annual).value,903.9207968);
  const roots=solve('rate',{pv:-1000,pmt:2300,fv:-3620,n:2},annual);
  near(roots.value,10);
  near(roots.alternatives[0],20);
  assert.throws(()=>solve('rate',{pv:100,pmt:5,fv:100,n:2},annual));
  assert.throws(()=>solve('fv',{pv:-100,pmt:0,rate:-100,n:2},annual));
});

test('keeps rate quotation, compounding, and payments independent', () => {
  for (const type of ['nominal','effective']) {
    const config={...defaults,py:26,cy:4,quote:2,type};
    const result=solve('pmt',{pv:150000,fv:0,rate:1.5,n:260},config);
    near(solve('rate',result.input,config).value,1.5);
    near(solve('n',result.input,config).value,260);
  }
});

test('calculates CAGR, money-weighted annual return, and complete loss', () => {
  const lump = returns({input:{pv:-1000,pmt:0,fv:1210,n:2},config:annual});
  near(lump.net,210);
  near(lump.total,21);
  near(lump.annual,10);
  assert.equal(lump.method,'CAGR');
  const contributions=returns({input:{pv:0,pmt:-100,fv:210,n:2},config:annual});
  near(contributions.annual,10);
  assert.equal(contributions.method,'Money-weighted');
  assert.deepEqual(returns({input:{pv:-1000,pmt:0,fv:0,n:2},config:annual}),{net:-1000,total:-100,annual:null,method:null});
  assert.equal(returns({input:{pv:1000,pmt:-50,fv:0,n:30},config:annual}).total,null);
});

test('checks standalone return, savings, and net present value', () => {
  const summary=calculateModule('Rate of Return',{pv:'-1000',pmt:'0',fv:'1500',periods:'',py:'1',due:'end'});
  assert.deepEqual(summary,{'Net gain or loss':500,'Total return (%)':50});
  const savings=calculateModule('Savings Growth',{deposit:'1000',payment:'100',rate:'0',periods:'12',py:'12',frequency:'12',due:'end'});
  near(savings['Future balance'],2200);
  const npv=calculateModule('Uneven Cash Flows',{rate:'10',cash:'-100, 110'});
  near(npv['Net present value'],0);
});

test('finds two plausible rates for uneven cash flows', () => {
  const irr=calculateModule('Internal Rate of Return',{cash:'-100,230,-132'});
  near(irr['Periodic IRR 1 (%)'],10);
  near(irr['Periodic IRR 2 (%)'],20);
});
