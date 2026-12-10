import {checkExamCredential} from './exam';
import {useEffect,useRef,useState,type FormEvent,type ReactNode} from 'react';
import {createRoot} from 'react-dom/client';
import {defaults,type Result} from './finance.mjs';
import {Calculator,createDraft} from './calculator';
import {ExamPage,FinancialTools,History,SettingsPage} from './pages';
import {Button,ShareText,TitleForm,errorText,exportHistory,initialSettings,labels,read,titleId,variables,write,type Entry,type Exam,type Mode,type Settings} from './shared';
import './style.css';

const pages=['Calculator','Financial Tools','History','Settings','Teacher Mode'] as const;
type Page=typeof pages[number];
const loadSettings=()=>({...initialSettings,...read<Partial<Settings>>('settings',{})});

function App() {
  const [page,setPage]=useState<Page>('Calculator');
  const [settings,setSettings]=useState(loadSettings);
  const [history,setHistory]=useState(()=>read<Entry[]>('history',[]));
  const [exam,setExam]=useState(()=>read<Exam|null>('exam',null));
  const [interrupted,setInterrupted]=useState(!!exam);
  const [fullscreenMessage,setFullscreenMessage]=useState('');
  const [checkingPin,setCheckingPin]=useState(false);
  const [approved,setApproved]=useState(false);
  const interruptionVersion=useRef(0);
  const [draft,setDraft]=useState(()=>exam ? createDraft(exam.modes[0],defaults) : read('draft',createDraft(settings.mode,settings.defaults)));
  const [dialogContent,setDialogContent]=useState<ReactNode>(null);
  const [now,setNow]=useState(Date.now);
  const dialog=useRef<HTMLDialogElement>(null);
  const seconds=exam?Math.max(0,Math.ceil((exam.ends-now)/1000)):0;
  const expired=!!exam && seconds===0;
  const digits=exam?.precision ?? settings.precision;
  const formatter=new Intl.NumberFormat(settings.locale,{minimumFractionDigits:digits,maximumFractionDigits:digits});
  const format=(value:number)=>formatter.format(value);
  const money=(value:number)=>exam || !settings.currency ? format(value) : new Intl.NumberFormat(settings.locale,{style:'currency',currency:settings.currency,minimumFractionDigits:digits,maximumFractionDigits:digits}).format(value);
  const close=()=>{dialog.current?.close();setDialogContent(null);};

  useEffect(()=>{
    const query=matchMedia('(prefers-color-scheme: dark)');
    const apply=()=>{document.documentElement.dataset.theme=settings.theme==='system'?(query.matches?'dark':'light'):settings.theme;};
    apply();query.addEventListener('change',apply);
    return ()=>query.removeEventListener('change',apply);
  },[settings.theme]);
  useEffect(()=>{
    if(!exam) return;
    const timer=setInterval(()=>setNow(Date.now()),1000);
    return ()=>clearInterval(timer);
  },[exam]);
  useEffect(()=>{
    if(dialogContent && !dialog.current?.open) dialog.current?.showModal();
  },[dialogContent]);
  useEffect(()=>{
    if(expired) {dialog.current?.close();setDialogContent(null);}
  },[expired]);
  useEffect(()=>{
    const sync=(event:StorageEvent)=>{
      if(event.key==='tvm.history') setHistory(read<Entry[]>('history',[]));
      if(event.key==='tvm.settings') setSettings(loadSettings());
      if(event.key==='tvm.exam' || event.key===null) {
        const next=read<Exam|null>('exam',null);
        const previous=event.oldValue && event.key==='tvm.exam' ? JSON.parse(event.oldValue) as Exam|null : null;
        setExam(next);setNow(Date.now());
        if(next && previous?.ends===next.ends) {
          if(next.started && !previous.started) setInterrupted(true);
          return;
        }
        setApproved(false);
        setInterrupted(!!next);
        setFullscreenMessage('');
        dialog.current?.close();setDialogContent(null);
        setDraft(next?createDraft(next.modes[0],defaults):read('draft',createDraft(settings.mode,settings.defaults)));
        setPage('Calculator');
      }
    };
    addEventListener('storage',sync);
    return ()=>removeEventListener('storage',sync);
  },[settings]);

  useEffect(()=>{
    if(!exam && !read('exam',null)) {
      try {write('draft',draft);} catch { /* Calculations still work without persistence. */ }
    }
  },[draft,exam]);

  const examKey=exam ? exam.id ?? exam.ends : null;
  useEffect(()=>{
    if(examKey===null || expired) return;
    const interrupt=(event:string)=>{
      interruptionVersion.current++;
      setApproved(false);
      setInterrupted(true);
      setFullscreenMessage('');
      setDialogContent(null);
      dialog.current?.close();
      const key='interruptions.'+examKey;
      try {write(key,[...read<{event:string;at:number}[]>(key,[]).slice(-199),{event,at:Date.now()}]);}
      catch { /* Storage may be unavailable. */ }
    };
    const visibility=()=>{if(document.hidden) interrupt('Page hidden');};
    const fullscreen=()=>{if(!document.fullscreenElement) interrupt('Exited fullscreen');};
    const blur=()=>interrupt('Window lost focus');
    const beforeUnload=(event:BeforeUnloadEvent)=>{
      event.preventDefault();
      event.returnValue='';
    };
    const pageHide=()=>interrupt('Page left or reloaded');
    const pageShow=(event:PageTransitionEvent)=>{if(event.persisted) interrupt('Page restored');};
    document.addEventListener('visibilitychange',visibility);
    document.addEventListener('fullscreenchange',fullscreen);
    window.addEventListener('blur',blur);
    window.addEventListener('beforeunload',beforeUnload);
    window.addEventListener('pagehide',pageHide);
    window.addEventListener('pageshow',pageShow);
    return ()=>{
      document.removeEventListener('visibilitychange',visibility);
      document.removeEventListener('fullscreenchange',fullscreen);
      window.removeEventListener('blur',blur);
      window.removeEventListener('beforeunload',beforeUnload);
      window.removeEventListener('pagehide',pageHide);
      window.removeEventListener('pageshow',pageShow);
    };
  },[examKey,expired]);

  async function approveResume(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if(!exam || checkingPin) return;
    const pin=String(new FormData(event.currentTarget).get('pin'));
    const version=interruptionVersion.current;
    setCheckingPin(true);
    setFullscreenMessage('');
    try {
      await checkExamCredential(exam,pin,next=>updateExam(next,false));
      if(version===interruptionVersion.current && Date.now()<exam.ends) setApproved(true);
    } catch(error) {setFullscreenMessage(errorText(error));}
    finally {setCheckingPin(false);}
  }

  async function enterExam() {
    if(!exam || (exam.started && !approved) || Date.now()>=exam.ends || document.hidden) return;
    const version=interruptionVersion.current;
    if(document.fullscreenEnabled && !document.fullscreenElement) {
      try {await document.documentElement.requestFullscreen();}
      catch {
        setFullscreenMessage('The browser declined fullscreen. Try again, or ask your teacher to end the session.');
        return;
      }
    }
    if(version!==interruptionVersion.current || document.hidden || !document.hasFocus() || Date.now()>=exam.ends) return;
    try {
      updateExam({...exam,started:true,attempts:0,unlockAt:0},false);
    } catch(error) {
      setFullscreenMessage(errorText(error));
      return;
    }
    setApproved(false);
    setInterrupted(false);
    setFullscreenMessage('');
  }

  function updateSettings(next:Settings) {
    write('settings',next);setSettings(next);
  }
  function updateHistory(transform:(entries:Entry[])=>Entry[]) {
    const next=transform(read<Entry[]>('history',history));
    write('history',next);setHistory(next);
  }
  function updateExam(next:Exam|null,reset:boolean) {
    write('exam',next);setExam(next);setNow(Date.now());
    if(reset) {
      interruptionVersion.current++;
      setApproved(false);
      setInterrupted(!!next);
      setFullscreenMessage('');
      close();
      setDraft(next?createDraft(next.modes[0],defaults):read('draft',createDraft(settings.mode,settings.defaults)));
      setPage('Teacher Mode');
    }
  }
  function share(result:Result,title='TVM calculation') {
    const {config}=result;
    const text=[title,...variables.map(key=>labels[key]+' = '+format(result.input[key])+(key==='rate'?'%':'')),
      'Payments/year: '+config.py,'Compounds/year: '+config.cy,'Rate quoted per year: '+config.quote,config.type+' · '+config.timing].join('\n');
    if(navigator.share) void navigator.share({title,text}).catch((error:Error)=>{
      if(error.name!=='AbortError' && !read('exam',null)) setDialogContent(<ShareText text={text}/>);
    });
    else setDialogContent(<ShareText text={text}/>);
  }
  function recordResult(result:Result,mode:Mode) {
    if(read('exam',null)) return;
    try {
      updateHistory(entries=>[{id:titleId(),title:'TVM '+labels[result.target],date:Date.now(),mode,result,automatic:true},...entries.filter((entry,index)=>!entry.automatic || index<199)]);
    } catch { /* Storage availability must not block a successful result. */ }
  }
  function saveResult(result:Result) {
    setDialogContent(<TitleForm title="Save" initial={'TVM '+labels[result.target]+' calculation'} onSave={title=>{
      updateHistory(entries=>[{id:titleId(),title,date:Date.now(),mode:draft.mode,result},...entries]);
      setDialogContent(<p role="status">Calculation saved to History.</p>);
    }}/>);
  }
  function historyAction(entry:Entry,action:string) {
    try {
      if(action==='Open') {
        setDraft({mode:entry.mode,config:entry.result.config,values:entry.result.input,result:entry.result});
        setPage('Calculator');
      }
      if(action==='Rename') setDialogContent(<TitleForm title="Rename" initial={entry.title} onSave={title=>{
        updateHistory(entries=>entries.map(item=>item.id===entry.id?{...item,title}:item));close();
      }}/>);
      if(action==='Duplicate') updateHistory(entries=>[{...entry,id:titleId(),title:entry.title+' (copy)',date:Date.now()},...entries]);
      if(action==='Share') share(entry.result,entry.title);
      if(action==='CSV') exportHistory([entry]);
      if(action==='Delete' && confirm('Delete '+entry.title+'?')) updateHistory(entries=>entries.filter(item=>item.id!==entry.id));
    } catch(error){setDialogContent(<p role="alert" className="error">{errorText(error)}</p>);}
  }
  const visiblePages=exam ? (['Calculator','Teacher Mode'] as const) : pages;
  return <>
    <header><div className="shell brand"><span className="mark" aria-hidden="true">%</span><strong>TVM Pro</strong>
      {exam && <span id="exam-clock" role="timer">Exam · {Math.floor(seconds/60)}:{String(seconds%60).padStart(2,'0')}</span>}</div></header>
    <div className="shell"><nav aria-label="Main">{visiblePages.map(item=><Button key={item} current={page===item} onClick={()=>setPage(item)}>{item}</Button>)}</nav>
    <main>
      {page==='Calculator' && exam && interrupted && !expired && <section className="card">
        <h1>Continue the exam</h1>
        <p>The calculator is paused. The exam timer keeps running.</p>
        {!document.fullscreenEnabled && <p>This browser does not support fullscreen. The exam can continue in this window.</p>}
        {exam.started && !approved ? <form className="stack" onSubmit={approveResume}>
          <label>Teacher PIN or recovery code<input name="pin" type="password" autoComplete="off" required/></label>
          <div><button className="primary" disabled={checkingPin}>Authorize resume</button></div>
        </form> : <Button primary onClick={()=>void enterExam()}>{document.fullscreenEnabled?'Continue in fullscreen':'Continue exam'}</Button>}
        {fullscreenMessage && <p role="alert" className="error">{fullscreenMessage}</p>}
      </section>}
      {page==='Calculator' && (!exam || !interrupted || expired) && <Calculator {...{draft,setDraft,settings,exam,expired,format,money,close}} show={setDialogContent}
        setPrecision={precision=>{try{updateSettings({...settings,precision});}catch(error){setDialogContent(<p role="alert">{errorText(error)}</p>);}}} onSave={saveResult} onShare={share} onSolve={recordResult}/>}
      {!exam && page==='Financial Tools' && <FinancialTools format={format}/>}
      {!exam && page==='History' && <History entries={history} format={format} locale={settings.locale} act={historyAction}/>}
      {!exam && page==='Settings' && <SettingsPage settings={settings} onSave={updateSettings}/>}
      {page==='Teacher Mode' && <ExamPage exam={exam} precision={settings.precision} onChange={updateExam}/>}
    </main></div>
    <dialog ref={dialog} onClose={()=>setDialogContent(null)}><section>{dialogContent}</section>
      <form method="dialog"><button>Close</button></form></dialog>
  </>;
}

createRoot(document.getElementById('root')!).render(<App/>);
if ('serviceWorker' in navigator) {
  if (import.meta.env.PROD) void navigator.serviceWorker.register('/sw.js').catch(()=>{});
  else void navigator.serviceWorker.getRegistration('/').then(registration=>{
    if(registration?.active?.scriptURL===location.origin+'/sw.js') return registration.unregister();
  }).catch(()=>{});
}
