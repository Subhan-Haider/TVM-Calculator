import type {Exam} from './shared';

export async function hashPin(pin:string,salt:number[]) {
  if(!globalThis.crypto?.subtle) throw Error('Open the site over HTTPS or localhost to use exam mode.');
  const key=await crypto.subtle.importKey('raw',new TextEncoder().encode(pin),'PBKDF2',false,['deriveBits']);
  const bits=await crypto.subtle.deriveBits({name:'PBKDF2',salt:new Uint8Array(salt),iterations:120000,hash:'SHA-256'},key,256);
  return Array.from(new Uint8Array(bits)).join('.');
}
export async function checkExamCredential(exam:Exam,pin:string,onFailure:(next:Exam)=>void) {
  if(Date.now()<exam.unlockAt) {
    throw Error('Try again in '+Math.ceil((exam.unlockAt-Date.now())/1000)+' seconds.');
  }
  const candidate=await hashPin(pin,exam.salt);
  if(candidate===exam.hash || candidate===exam.recoveryHash) return;
  const attempts=exam.attempts+1;
  const delay=attempts>=3?Math.min(300,5*2**Math.min(6,attempts-3))*1000:0;
  onFailure({...exam,attempts,unlockAt:delay?Date.now()+delay:0});
  throw Error('Incorrect teacher PIN or recovery code.');
}
