import {useState,type FormEvent} from 'react';
import {fields,frequencies,type Config} from './finance.mjs';
import {calculateModule,modules} from './tools.mjs';
import {ConfigFields} from './calculator';
import {Button,FormatResult,Select,errorText,exportHistory,labels,modes,precisionOptions,variables,type Entry,type Exam,type Mode,type Settings} from './shared';

export function FinancialTools({format}:{format:(value:number)=>string}) {
  const [name,setName]=useState(Object.keys(modules)[0]);
  const [output,setOutput]=useState<Record<string,number>>();
  const [error,setError]=useState('');
  function calculate(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();setError('');
    try {setOutput(calculateModule(name,Object.fromEntries(new FormData(event.currentTarget))));}
    catch(error){setOutput(undefined);setError(errorText(error));}
  }
  return <><h1>Financial Tools</h1><p>Calculate interest, compare scenarios, and value cash flows.</p>
    <div className="workspace"><section className="card">
      <Select name="module" label="Financial tool" options={Object.fromEntries(Object.keys(modules).map(name=>[name,name]))} value={name} onChange={value=>{setName(value);setOutput(undefined);setError('');}}/>
      <form key={name} className="stack tool-form" onSubmit={calculate}>
        {modules[name].fields.map(field=>field.options==='multiline' ? <label key={field.name}>{field.label}<textarea rows={4} name={field.name} defaultValue={field.value}/></label>
          : field.options ? <Select key={field.name} {...field} options={field.options}/> : <label key={field.name}>{field.label}<input type="number" step="any" name={field.name} defaultValue={field.value} required/></label>)}
        <button className="primary">Calculate</button>
      </form>
    </section><section className="card hero" aria-live="polite"><h2>Results</h2>
      {error ? <p role="alert">{error}</p> : output ? <div className="metrics">{Object.entries(output).map(([label,value])=><div key={label}>
        <small>{label}</small><b className="number">{format(value)}</b></div>)}</div> : <p>Enter your values to calculate.</p>}
    </section></div>
  </>;
}
export function History({entries,format,locale,act}:{entries:Entry[];format:(value:number)=>string;locale:string;act:(entry:Entry,action:string)=>void}) {
  const [query,setQuery]=useState('');
  const visible=entries.filter(entry=>(entry.title+' '+format(entry.result.value)+' '+entry.result.value).toLowerCase().includes(query.toLowerCase()));
  return <><h1>History</h1><section className="card"><label>Find a calculation<input type="search" value={query} onChange={event=>setQuery(event.target.value)} placeholder="Search title or result"/></label>
    {visible.length ? visible.map(entry=><article className="entry" key={entry.id}><h3>{entry.title}</h3>
      <p>{fields[entry.result.target]} · <FormatResult result={entry.result} format={format}/> · {new Date(entry.date).toLocaleDateString(locale)}</p>
      <div className="row">{['Open','Rename','Duplicate','Share','CSV','Delete'].map(action=><Button key={action} className={action==='Delete'?'danger':''} onClick={()=>act(entry,action)}>{action}</Button>)}</div>
    </article>) : <p className="entry">No matching saved calculations.</p>}
    <div className="toolbar"><Button disabled={!entries.length} onClick={()=>exportHistory(entries)}>Export all CSV</Button><Button onClick={()=>window.print()}>Print / Save PDF</Button></div>
  </section></>;
}
export function SettingsPage({settings,onSave}:{settings:Settings;onSave:(settings:Settings)=>void}) {
  const [status,setStatus]=useState('');
  function save(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data=new FormData(event.currentTarget);
    try {
      onSave({theme:String(data.get('theme')),locale:String(data.get('locale')),precision:Number(data.get('precision')),mode:data.get('mode') as Mode,
        defaults:{py:Number(data.get('py')),cy:Number(data.get('cy')),quote:Number(data.get('quote')),type:data.get('type') as Config['type'],timing:data.get('timing') as Config['timing']}});
      setStatus('Settings saved. Calculator defaults apply when you reset or reopen the site.');
    } catch(error){setStatus(errorText(error));}
  }
  return <><h1>Settings</h1><section className="card"><form className="stack" onSubmit={save}>
    <h2>Appearance and numbers</h2><div className="settings-grid">
      <Select name="theme" label="Theme" options={{system:'System',light:'Light',dark:'AMOLED dark'}} value={settings.theme}/>
      <Select name="locale" label="Number format" options={{'en-CA':'1,234.56','fr-CA':'1 234,56','de-DE':'1.234,56'}} value={settings.locale}/>
      <Select name="precision" label="Decimal places" options={precisionOptions} value={settings.precision}/>
    </div><h2>Calculator defaults</h2><div className="settings-grid">
      <Select name="mode" label="Starting mode" options={modes} value={settings.mode}/><ConfigFields config={settings.defaults}/>
      <Select name="py" label="Payment frequency" options={frequencies} value={settings.defaults.py}/>
      <Select name="quote" label="Rate quoted per" options={frequencies} value={settings.defaults.quote}/>
    </div><div><button className="primary">Save settings</button></div>{status && <p role="status">{status}</p>}
  </form></section></>;
}
async function hashPin(pin:string,salt:number[]) {
  if(!globalThis.crypto?.subtle) throw Error('Open the site over HTTPS or localhost to use exam mode.');
  const key=await crypto.subtle.importKey('raw',new TextEncoder().encode(pin),'PBKDF2',false,['deriveBits']);
  const bits=await crypto.subtle.deriveBits({name:'PBKDF2',salt:new Uint8Array(salt),iterations:120000,hash:'SHA-256'},key,256);
  return Array.from(new Uint8Array(bits)).join('.');
}
function Rule({name,label,enabled=true}:{name:string;label:string;enabled?:boolean}) {
  return <label className="check"><input name={name} type="checkbox" defaultChecked={enabled}/>{label}</label>;
}
export function ExamPage({exam,precision,onChange}:{exam:Exam|null;precision:number;onChange:(exam:Exam|null,reset:boolean)=>void}) {
  const [error,setError]=useState('');
  const [busy,setBusy]=useState(false);
  async function submit(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();setError('');setBusy(true);
    const data=new FormData(event.currentTarget);
    const pin=String(data.get('pin'));
    try {
      if(exam) {
        if(Date.now()<exam.unlockAt) throw Error('Try again in '+Math.ceil((exam.unlockAt-Date.now())/1000)+' seconds.');
        if(await hashPin(pin,exam.salt)!==exam.hash) {
          const attempts=exam.attempts+1;
          onChange({...exam,attempts,unlockAt:attempts>=3?Date.now()+Math.min(300,5*2**Math.min(6,attempts-3))*1000:0},false);
          throw Error('Incorrect teacher PIN.');
        }
        onChange(null,true);
        return;
      }
      const minutes=Number(data.get('minutes'));
      const allowedModes=(Object.keys(modes) as Mode[]).filter(key=>data.has(key));
      const targets=variables.filter(key=>data.has(key));
      if(!allowedModes.length || !targets.length) throw Error('Allow at least one calculator mode and one solve button.');
      if(!/^[0-9]{6}$/.test(pin) || pin!==data.get('confirm')) throw Error('Enter the same six-digit PIN twice.');
      if(!Number.isInteger(minutes) || minutes<1 || minutes>480) throw Error('Enter a duration between 1 and 480 minutes.');
      if(!globalThis.crypto?.subtle) throw Error('Open the site over HTTPS or localhost to use exam mode.');
      const salt=Array.from(crypto.getRandomValues(new Uint8Array(16)));
      const hash=await hashPin(pin,salt);
      onChange({title:String(data.get('title')).trim() || 'TVM Exam',ends:Date.now()+minutes*60000,hash,salt,modes:allowedModes,targets,
        precision:Number(data.get('precision')),schedule:data.has('schedule'),guide:data.has('guide'),attempts:0,unlockAt:0},true);
    } catch(error){setError(errorText(error));}
    finally {setBusy(false);}
  }
  return <><h1>Teacher Exam Mode</h1><section className="card">
    <p className="notice">Exam rules apply inside this website. The browser can still switch tabs, close, or open other apps.</p>
    <form className="stack" onSubmit={submit} key={exam?'active':'setup'}>
      {exam ? <><h2>{exam.title}</h2><p>A teacher can end the session with the temporary PIN.</p></> :
      <><div className="settings-grid">
        <label>Exam title<input name="title" defaultValue="TVM Exam" maxLength={80} required/></label>
        <label>Duration (minutes)<input name="minutes" type="number" defaultValue={30} min={1} max={480} required/></label>
        <Select name="precision" label="Locked decimal places" options={precisionOptions} value={precision}/>
      </div><div className="settings-grid"><section><h3>Calculator modes</h3><Rule name="basic" label="Basic"/><Rule name="advanced" label="Advanced"/></section>
        <section><h3>Allowed solve buttons</h3>{variables.map(key=><Rule key={key} name={key} label={labels[key]}/>)}</section>
        <section><h3>Additional features</h3><Rule name="schedule" label="Amortization" enabled={false}/><Rule name="guide" label="Instructions and examples" enabled={false}/></section>
      </div></>}
      <div className="settings-grid">
        <label>{exam?'Teacher PIN':'Temporary 6-digit PIN'}<input name="pin" type="password" inputMode="numeric" pattern="[0-9]{6}" autoComplete="off" required/></label>
        {!exam && <label>Confirm PIN<input name="confirm" type="password" inputMode="numeric" pattern="[0-9]{6}" autoComplete="off" required/></label>}
      </div>
      <div><button className="primary" disabled={busy}>{exam?'End exam':'Start exam'}</button></div>
      {error && <p role="alert" className="error">{error}</p>}
    </form>
  </section></>;
}
