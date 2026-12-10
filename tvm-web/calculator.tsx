import {useMemo,useState,type ReactNode} from 'react';
import {defaults,fields,frequencies,returns,schedule,solve,type Config,type Result,type Values,type Variable} from './finance.mjs';
import {Button,FormatResult,Select,emptyValues,errorText,exportCsv,labels,modes,timingOptions,typeOptions,variables,type Exam,type Mode,type Settings} from './shared';

export interface Draft {mode:Mode;config:Config;values:Values;result:Result|null;error?:string}
export const createDraft = (mode:Mode,config:Config):Draft => ({mode,config,values:emptyValues,result:null});
const examples:Record<string,{values:Values;config:Partial<Config>;target:Variable;mode:Mode}> = {
  'Compound growth':{values:{pv:-10000,pmt:0,fv:'',rate:5,n:10},config:{cy:1,py:1},target:'fv',mode:'basic'},
  'Canadian mortgage':{values:{pv:300000,pmt:'',fv:0,rate:5,n:300},config:{cy:2,py:12},target:'pmt',mode:'advanced'},
  'Retirement annuity due':{values:{pv:0,pmt:-400,fv:'',rate:6,n:240},config:{timing:'begin'},target:'fv',mode:'basic'},
  'Zero-interest loan':{values:{pv:1200,pmt:'',fv:0,rate:0,n:12},config:{},target:'pmt',mode:'basic'}
};
const headers=['Period','Opening balance','Payment','Principal','Interest','Closing balance'];
type Formatter=(value:number)=>string;

export function ConfigFields({config,update}:{config:Config;update?:(changes:Partial<Config>)=>void}) {
  return <>
    <Select name="cy" label="Compounding" options={frequencies} value={config.cy} onChange={update && (value=>update({cy:Number(value)}))}/>
    <Select name="type" label="Rate type" options={typeOptions} value={config.type} onChange={update && (value=>update({type:value as Config['type']}))}/>
    <Select name="timing" label="Payment timing" options={timingOptions} value={config.timing} onChange={update && (value=>update({timing:value as Config['timing']}))}/>
  </>;
}
function BalanceChart({rows,format}:{rows:number[][];format:Formatter}) {
  const [period,setPeriod]=useState<number|null>(null);
  if(rows.length<2) return null;
  const selected=Math.min(period ?? rows.length,rows.length);
  const stride=Math.max(1,Math.ceil(rows.length/160));
  const points=[[0,rows[0][1]],...rows.filter((_,index)=>index%stride===0 || index===rows.length-1).map(row=>[row[0],row[5]])];
  const low=Math.min(...points.map(point=>point[1])), high=Math.max(...points.map(point=>point[1]));
  const path=points.map(([period,value],index)=>(index?'L':'M')+(4+period/rows.length*342).toFixed(2)+' '+(90-80*(high===low ? .5 : (value-low)/(high-low))).toFixed(2)).join(' ');
  return <><svg className="chart" viewBox="0 0 350 100" preserveAspectRatio="none" role="img" aria-label="Balance across payment periods">
    <line x1="0" y1="95" x2="350" y2="95"/><path d={path}/></svg><label className="chart-scrubber">Period {selected} · Balance {format(selected ? rows[selected-1][5] : rows[0][1])}<input type="range" min={0} max={rows.length} value={selected} onChange={event=>setPeriod(Number(event.target.value))}/></label></>;
}
function Amortization({result,format,exam}:{result:Result;format:Formatter;exam:Exam|null}) {
  let rows:number[][];
  try {rows=schedule(result);} catch(error){return <p role="alert">{errorText(error)}</p>;}
  if(!rows.length) return <p>The calculation has no payment periods.</p>;
  const totals=[2,3,4].map(index=>rows.reduce((sum,row)=>sum+row[index],0));
  return <><h2>Amortization</h2><p>Payment total {format(totals[0])} · Principal {format(totals[1])} · Interest {format(totals[2])}</p>
    <div className="table-wrap"><table><thead><tr>{headers.map(label=><th key={label} scope="col">{label}</th>)}</tr></thead>
    <tbody>{rows.map(row=><tr key={row[0]}>{row.map((value,index)=><td key={index}>{index?format(value):value}</td>)}</tr>)}</tbody></table></div>
    {!exam && <div className="toolbar"><Button onClick={()=>exportCsv([headers,...rows],'amortization.csv')}>Export CSV</Button><Button onClick={()=>window.print()}>Print / Save PDF</Button></div>}</>;
}
function Metric({label,children}:{label:string;children:ReactNode}) {
  return <div><small>{label}</small><b className="number">{children}</b></div>;
}
function Outcome({draft,format,money,exam,show,onSave,onShare}:{
  draft:Draft;format:Formatter;money:Formatter;exam:Exam|null;show:(content:ReactNode)=>void;onSave:(r:Result)=>void;onShare:(r:Result)=>void;
}) {
  const result=draft.result;
  const annual=useMemo(()=>result && (!exam || exam.returnsAllowed)?returns(result):null,[result,exam]);
  if(!result) return <section className="card hero"><h2>Result</h2>
    <p role={draft.error?'alert':undefined}>{draft.error || 'Choose PV, PMT, FV, RATE, or PERIOD to calculate a value.'}</p></section>;
  let rows:number[][]=[];
  if(!exam || exam.schedule) {
    try { rows=schedule(result); } catch { /* Oversized schedules can still be diagnosed in the schedule dialog. */ }
  }
  const percent=(amount:number|null)=>amount===null?'Unavailable':format(amount)+'%';
  return <>
  <section className="card hero"><h2>{fields[result.target]}</h2><output><FormatResult result={result} format={['pv','pmt','fv'].includes(result.target)?money:format}/></output>
    <div className="metrics"><Metric label="Years">{format(result.years)}</Metric><Metric label="Per payment">{percent(result.r*100)}</Metric>
    <Metric label="Effective annual">{percent(result.ear*100)}</Metric></div>
    {!!result.alternatives.length && <p>Other possible rates: {result.alternatives.map(percent).join(', ')}</p>}
    <BalanceChart rows={rows} format={format}/>
  </section>
  {(!exam || exam.schedule || exam.guide || exam.returnsAllowed) && <section className="card"><h2>Analysis</h2>
    {annual && <><h3>Rate of return</h3>{annual.net===null ? <p>Enter investment cash flows to see a return. Ordinary loans belong in amortization.</p> : <p>Net gain or loss <b>{format(annual.net)}</b> · Total return <b>{percent(annual.total)}</b> · Annualized return {annual.method && '('+annual.method+')'} <b>{percent(annual.annual)}</b></p>}</>}
    {(!exam || exam.guide) && <details><summary>Formula and inputs</summary>
      <p className="number">PV × (1 + i)ⁿ + PMT × A + FV = 0</p>
      <p>A = [(1 + i)ⁿ − 1] ÷ i at the end of each period. Multiply A by (1 + i) for beginning-of-period payments. At zero interest, A = n.</p>
      <ol>
        <li>Convert the entered rate to a rate per payment period. Here i = {percent(result.r*100)}.</li>
        <li>Substitute the payment count and known cash flows. {variables.filter(key=>key!==result.target).map(key=>labels[key]+' = '+format(result.input[key])+(key==='rate'?'%':'')).join(' · ')}.</li>
        <li>Solve for {labels[result.target]} to get <FormatResult result={result} format={format}/>.</li>
      </ol>
    </details>}
    <div className="toolbar">{(!exam || exam.schedule) && <Button onClick={()=>show(<Amortization result={result} format={format} exam={exam}/>)}>Amortization</Button>}
    {!exam && <><Button primary onClick={()=>onSave(result)}>Save</Button><Button onClick={()=>onShare(result)}>Share</Button></>}</div>
  </section>}
  </>;
}
export function Calculator({draft,setDraft,settings,exam,expired,setPrecision,format,money,show,close,onSave,onShare,onSolve}:{
  draft:Draft;setDraft:(draft:Draft)=>void;settings:Settings;exam:Exam|null;expired:boolean;setPrecision:(value:number)=>void;
  format:Formatter;money:Formatter;onSolve:(r:Result,mode:Mode)=>void;show:(content:ReactNode)=>void;close:()=>void;onSave:(r:Result)=>void;onShare:(r:Result)=>void;
}) {
  if(expired) return <><h1>Time is up</h1><p>Ask your teacher to end the exam session.</p></>;
  const {config,values,mode}=draft;
  const advanced=mode==='advanced';
  const displayedModes=exam?.modes ?? (Object.keys(modes) as Mode[]);
  const change=(updates:Partial<Draft>)=>setDraft({...draft,...updates,result:null,error:undefined});
  const updateConfig=(changes:Partial<Config>)=>change({config:{...config,...changes}});
  const updateValue=(key:Variable,value:string|number)=>change({values:{...values,[key]:value}});
  function calculate(target:Variable,next:Draft=draft) {
    if(exam && (Date.now()>=exam.ends || !exam.targets.includes(target))) {setDraft(next);return;}
    try {
      const result=solve(target,next.values,next.mode==='advanced'?next.config:{...next.config,py:next.config.cy,quote:1});
      setDraft({...next,values:{...next.values,[target]:result.value},result,error:undefined});
      if(!exam) onSolve(result,next.mode);
    } catch(error){setDraft({...next,result:null,error:errorText(error)});}
  }
  return <>
    <h1>TVM Calculator</h1><p>Enter four values, then select the variable to solve or press Enter in its field.</p>
    <div className="workspace"><section className="card"><div className="row">
      {displayedModes.map(item=><Button key={item} pressed={mode===item} onClick={()=>change({mode:item})}>{modes[item]}</Button>)}
    </div>
    <div className="toolbar">{advanced && (!exam || exam.settingsAllowed) && <Button onClick={()=>updateConfig({quote:1,py:12,cy:2,type:'nominal',timing:'end'})}>Canadian mortgage preset</Button>}</div>
    {variables.map(key=>{
      const special=advanced && (!exam || exam.settingsAllowed) && (key==='rate' || key==='n');
      const label=key==='rate' && !advanced?'Annual interest rate (%)':fields[key];
      return <div key={key} className={'field-row'+(special?' advanced':'')}>
        <label>{label}<input type="number" name={key} step="any" placeholder="0" value={values[key]} onKeyDown={event=>{if(event.key==='Enter') calculate(key);}} onChange={event=>updateValue(key,event.target.value)}/></label>
        {special ? (key==='rate' ? <Select name="quote" label="Rate quoted per" options={frequencies} value={config.quote} onChange={value=>updateConfig({quote:Number(value)})}/>
          : <Select name="py" label="Payment frequency" options={frequencies} value={config.py} onChange={value=>updateConfig({py:Number(value)})}/>)
          : key!=='n' ? <button type="button" aria-label={'Change sign of '+label} onClick={()=>{if(values[key]!=='') updateValue(key,-Number(values[key]));}}>±</button> : <span/>}
        <Button primary disabled={!!exam && !exam.targets.includes(key)} onClick={()=>calculate(key)}>{labels[key]}</Button>
      </div>;
    })}
    {(!exam || exam.settingsAllowed) && <div className="settings-grid"><ConfigFields config={config} update={updateConfig}/></div>}
    {!exam && <div className="toolbar"><small>Decimal places</small>{[2,3,4,5].map(value=><Button key={value} pressed={settings.precision===value} onClick={()=>setPrecision(value)}>{value}</Button>)}</div>}
    <div className="toolbar"><Button onClick={()=>setDraft(createDraft(mode,exam?defaults:settings.defaults))}>Reset</Button>
      {(!exam || exam.guide) && <><Button onClick={()=>show(<><h2>Instructions</h2>
        <p>Enter four values and tap the button beside the fifth. Enter negative amounts for money you pay and positive amounts for money you receive. Enter zero when there is no payment or balance.</p>
        <p>Basic mode uses the same frequency for payments and compounding. Advanced mode lets you set them independently and choose how often the rate is quoted. Enter a count of payment periods.</p>
        <p>A nominal rate uses the compounding frequency. An effective rate includes compounding. Select beginning-of-period payments for an annuity due.</p></>)}>Instructions</Button>
      <Button onClick={()=>show(<><h2>Examples</h2><div className="stack">{Object.entries(examples).filter(([,example])=>displayedModes.includes(example.mode)).map(([title,example])=>
        <Button key={title} onClick={()=>{close();calculate(example.target,{...createDraft(example.mode,{...defaults,...example.config}),values:example.values});}}>{title}</Button>)}</div></>)}>Examples</Button></>}
    </div>
    </section><div className="stack" aria-live="polite"><Outcome draft={draft} format={format} money={money} exam={exam} show={show} onSave={onSave} onShare={onShare}/></div></div>
  </>;
}

