export type Variable = 'pv'|'pmt'|'fv'|'rate'|'n';
export type Values = Record<Variable,string|number>;
export interface Config {py:number;cy:number;quote:number;type:'nominal'|'effective';timing:'end'|'begin'}
export interface Result {
  target:Variable;value:number;input:Record<Variable,number>;config:Config;
  r:number;alternatives:number[];ear:number;years:number;
}
export const defaults: Config;
export const fields: Record<Variable,string>;
export const frequencies: Record<number,string>;
export function solve(target:Variable,values:Values,config:Config): Result;
export function schedule(result:Result,limit?:number): number[][];
export function returns(result:Result): {net:number|null;total:number|null;annual:number|null;method:string|null};
