import {useState,type ReactNode} from 'react';
import {defaults,type Config,type Result,type Variable} from './finance.mjs';

export type Mode = 'basic'|'advanced';
export type Settings = {precision:number;theme:string;locale:string;currency:string;mode:Mode;defaults:Config};
export type Entry = {id:string;title:string;date:number;automatic?:boolean;mode:Mode;result:Result};
export type Exam = {
  title:string;ends:number;hash:string;salt:number[];modes:Mode[];targets:Variable[];
  precision:number;schedule:boolean;guide:boolean;settingsAllowed?:boolean;returnsAllowed?:boolean;recoveryHash?:string;id?:string;started?:boolean;attempts:number;unlockAt:number;
};
export const initialSettings:Settings = {precision:2,theme:'light',locale:'en-CA',currency:'CAD',mode:'basic',defaults};
export const labels:Record<Variable,string> = {pv:'PV',pmt:'PMT',fv:'FV',rate:'RATE',n:'PERIOD'};
export const modes = {basic:'Basic',advanced:'Advanced'};
export const precisionOptions = Object.fromEntries(Array.from({length:13},(_,index)=>[index,String(index)]));
export const typeOptions = {nominal:'Nominal',effective:'Effective'};
export const timingOptions = {end:'End of period',begin:'Beginning of period'};
export const variables = Object.keys(labels) as Variable[];
export const emptyValues = {pv:'',pmt:'',fv:'',rate:'',n:''};
export const errorText = (error:unknown) => error instanceof Error ? error.message : String(error);
export function read<T>(key:string,fallback:T):T {
  try { return JSON.parse(localStorage.getItem('tvm.'+key) ?? 'null') ?? fallback; }
  catch { return fallback; }
}
export function write(key:string,value:unknown) {
  try { localStorage.setItem('tvm.'+key,JSON.stringify(value)); }
  catch { throw Error('Browser storage is unavailable. Check your browser settings.'); }
}
export function Select({name,label,options,value,onChange}:{
  name:string;label:string;options:Record<string,string>;value:string|number;onChange?:(value:string)=>void;
}) {
  const props=onChange ? {value,onChange:(event:React.ChangeEvent<HTMLSelectElement>)=>onChange(event.target.value)} : {defaultValue:value};
  return <label>{label}<select name={name} {...props}>{Object.entries(options).map(([key,title])=><option key={key} value={key}>{title}</option>)}</select></label>;
}
export function Button({children,onClick,primary=false,disabled=false,className='',pressed,current}:{
  children:ReactNode;onClick:()=>void;primary?:boolean;disabled?:boolean;className?:string;pressed?:boolean;current?:boolean;
}) {
  return <button type="button" className={primary?'primary':className} disabled={disabled} onClick={onClick} aria-pressed={pressed} aria-current={current?'page':undefined}>{children}</button>;
}
export function FormatResult({result,format}:{result:Result;format:(value:number)=>string}) {
  return <>{format(result.value)}{result.target==='rate'?'%':''}</>;
}
export function exportCsv(rows:(string|number)[][],filename:string) {
  const csv=rows.map(row=>row.map(value=>{
    const safe=typeof value==='string' && (/^\s*[=+@-]/.test(value) || /^[\t\r\n]/.test(value))?"'"+value:value;
    return '"'+String(safe).replaceAll('"','""')+'"';
  }).join(',')).join('\r\n');
  const url=URL.createObjectURL(new Blob([csv],{type:'text/csv;charset=utf-8'}));
  const anchor=document.createElement('a');
  anchor.href=url;anchor.download=filename;anchor.click();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
}
export function exportHistory(entries:Entry[]) {
  exportCsv([['Title','Date','Solved','Result','PV','PMT','FV','Rate (%)','Periods','Payment frequency','Compounding frequency','Rate frequency','Rate type','Timing'],
    ...entries.map(({title,date,result:r})=>[title,new Date(date).toISOString(),labels[r.target],r.value,...variables.map(key=>r.input[key]),r.config.py,r.config.cy,r.config.quote,r.config.type,r.config.timing])],'tvm-history.csv');
}
export function titleId() { return globalThis.crypto?.randomUUID?.() ?? Date.now()+'-'+Math.random(); }
export function TitleForm({title,initial,onSave}:{title:string;initial:string;onSave:(title:string)=>void}) {
  const [error,setError]=useState('');
  return <><h2>{title} calculation</h2><form className="stack" onSubmit={event=>{
    event.preventDefault();
    const value=String(new FormData(event.currentTarget).get('title')).trim();
    try { if(!value) throw Error('Enter a title.'); onSave(value); }
    catch(error){ setError(errorText(error)); }
  }}><label>Calculation title<input name="title" required maxLength={100} defaultValue={initial}/></label>
  <div><button className="primary">{title}</button></div>{error && <p className="error" role="alert">{error}</p>}</form></>;
}
export function ShareText({text}:{text:string}) {
  const [status,setStatus]=useState('Copy');
  return <><h2>Share calculation</h2><textarea aria-label="Calculation summary" readOnly rows={9} value={text}/>
  <Button onClick={async()=>{
    try {await navigator.clipboard.writeText(text);setStatus('Copied');}
    catch {setStatus('Select and copy the text above');}
  }}>{status}</Button></>;
}
