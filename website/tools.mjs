import {finite, defaults, solve} from './finance.mjs';

const field = (name, label, value, options) => ({name,label,value,options});
const pv = field('pv','Present value',1000);
const fv = field('fv','Future value',1500);
const rate = field('rate','Interest rate (%)',5);
const time = field('time','Years',5);
const frequency = field('frequency','Compounding periods per year',12);
const payment = field('payment','Payment amount',100);
const growth = field('growth','Growth rate (%)',2);
const due = field('due','Payment timing','end',{end:'End of period',begin:'Beginning of period'});
const requireValue = (condition,message) => { if (!condition) throw Error(message); };
const annualLog = (rate, frequency) => {
  requireValue(frequency > 0 && rate / frequency > -1,'Use a positive frequency and a compounding rate above −100%.');
  return frequency * Math.log1p(rate/frequency);
};
const growthTools = continuous => ({
  fields:[field('target','Solve for','fv',{fv:'Future value',pv:'Present value',rate:'Rate',time:'Time'}),pv,fv,rate,time],
  calculate:({target,pv,fv,rate,time}) => {
    const factor = continuous ? Math.exp(rate*time/100) : 1 + rate*time/100;
    const ratio = fv/pv;
    const change = continuous ? Math.log(ratio) : ratio-1;
    const value = {fv:()=>pv*factor,pv:()=>fv/factor,rate:()=>100*change/time,time:()=>100*change/rate}[target]();
    requireValue((target === 'time' ? value : time) >= 0,'Years must be zero or greater.');
    return {[{fv:'Future value',pv:'Present value',rate:'Interest rate (%)',time:'Years'}[target]]:value};
  }
});
export const modules = {
  'Simple Interest': growthTools(false),
  'Compound Interest': {fields:[pv,rate,time,frequency],calculate:({pv,rate,time,frequency})=>{
    requireValue(time >= 0,'Years must be zero or greater.');
    const log = annualLog(rate/100,frequency);
    return {'Future value':pv*Math.exp(log*time),'Interest earned':pv*Math.expm1(log*time),'Effective annual rate (%)':100*Math.expm1(log)};
  }},
  'Continuous Compounding': growthTools(true),
  'Annuities': {fields:[field('variant','Annuity type','ordinary',{ordinary:'Ordinary',due:'Due',deferred:'Deferred',growing:'Growing'}),payment,rate,field('periods','Periods',12),field('defer','Deferred periods',2),growth,due],calculate:({variant,payment,rate,periods,defer,growth,due})=>{
    const i=rate/100, g=variant==='growing' ? growth/100 : 0;
    const delay=variant==='deferred' ? defer : 0;
    requireValue(Number.isInteger(periods) && periods>0 && Number.isInteger(delay) && delay>=0 && i>-1 && g>-1,'Use whole periods and rates above −100%.');
    const ratioLog=Math.log1p(g)-Math.log1p(i);
    const sum=ratioLog===0 ? periods : Math.expm1(periods*ratioLog)/Math.expm1(ratioLog);
    const start=variant==='due' || (['deferred','growing'].includes(variant) && due==='begin');
    const present=payment*sum*Math.exp(-(delay+(start?0:1))*Math.log1p(i));
    return {'Present value':present,'Future value':present*Math.exp((periods+delay)*Math.log1p(i))};
  }},
  'Perpetuities': {fields:[payment,rate,growth,due],calculate:({payment,rate,growth,due})=>{
    requireValue(rate>growth && growth>-100,'The discount rate must exceed the growth rate, and growth must exceed −100%.');
    return {'Present value':payment / ((rate-growth)/100) * (due==='begin'?1+rate/100:1)};
  }},
  'Rate Conversion': {fields:[rate,frequency,field('type','Rate entered','nominal',{nominal:'Nominal',effective:'Effective annual',continuous:'Continuous'})],calculate:({rate,frequency,type})=>{
    requireValue(frequency>0,'Frequency must be positive.');
    const log=type==='nominal'?annualLog(rate/100,frequency):type==='effective'?Math.log1p(rate/100):rate/100;
    return {'Effective annual rate (%)':100*Math.expm1(log),'Nominal rate (%)':100*frequency*Math.expm1(log/frequency),'Continuous rate (%)':100*log};
  }},
  'Variable Rates': {fields:[pv,field('phases','One phase per line: rate %, years, frequency','5, 2, 12\n6, 3, 4','multiline')],calculate:({pv,phases})=>{
    let balance=pv, years=0;
    const result={};
    for (const [index,line] of lines(phases).entries()) {
      const [rate,time,frequency]=numbers(line,3);
      requireValue(time>=0,'Phase years must be zero or greater.');
      balance*=Math.exp(time*annualLog(rate/100,frequency));
      years+=time;
      result['Phase '+(index+1)+' ending balance']=balance;
    }
    return {'Future value':balance,'Years':years,...result};
  }},
  'Inflation-Adjusted TVM': {fields:[pv,rate,field('inflation','Annual inflation (%)',2),time],calculate:({pv,rate,inflation,time})=>{
    requireValue(time>=0 && rate>-100 && inflation>-100,'Use nonnegative years and rates above −100%.');
    const realLog=Math.log1p(rate/100)-Math.log1p(inflation/100);
    return {'Real annual rate (%)':100*Math.expm1(realLog),'Real future value':pv*Math.exp(realLog*time),'Nominal future value':pv*Math.exp(Math.log1p(rate/100)*time)};
  }},
  'Uneven Cash Flows': {fields:[rate,field('cash','Cash flows in period order, starting at time 0','-1000, 200, 500, 600','multiline')],calculate:({rate,cash})=>{
    requireValue(rate>-100,'Periodic rate must exceed −100%.');
    const flows=lines(cash).flatMap(line=>numbers(line));
    const log=Math.log1p(rate/100);
    const present=flows.reduce((sum,amount,t)=>sum+amount*Math.exp(-log*t),0);
    return {'Present value':present,'Future value':present*Math.exp(log*(flows.length-1))};
  }},
  'Scenario Comparison': {fields:[field('scenarios','One scenario per line: PV, PMT, rate %, periods, payments/year, compounds/year','-10000, 0, 5, 10, 1, 1\n-10000, 0, 7, 10, 1, 1','multiline'),due],calculate:({scenarios,due})=>{
    const result={};
    for (const [index,line] of lines(scenarios).entries()) {
      const [pv,pmt,rate,n,py,cy]=numbers(line,6);
      requireValue(py>0 && cy>0,'Frequencies must be positive.');
      const outcome=solve('fv',{pv,pmt,rate,n},{...defaults,py,cy,timing:due});
      result['Scenario '+(index+1)+' future value']=outcome.value;
    }
    return result;
  }}
};

function lines(value) {
  const rows=value.trim().split(/\r?\n/).filter(row=>row.trim());
  requireValue(rows.length>0,'Enter at least one row.');
  return rows;
}
function numbers(line,count) {
  const parts=line.split(',').map(part=>part.trim());
  requireValue((count==null || parts.length===count) && parts.every(part=>part && Number.isFinite(Number(part))),'Check the numbers and commas on each line.');
  return parts.map(Number);
}
export function calculateModule(name,values) {
  const module=modules[name];
  const data=Object.fromEntries(module.fields.map(({name,options})=>{
    const value=values[name];
    if (options) return [name,value];
    requireValue(value!=='' && Number.isFinite(Number(value)),'Fill in the required numeric fields.');
    return [name,Number(value)];
  }));
  const result=module.calculate(data);
  Object.values(result).forEach(finite);
  return result;
}

