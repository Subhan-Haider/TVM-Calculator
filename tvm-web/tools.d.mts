interface ToolField {
  name:string;label:string;value:string|number;options?:Record<string,string>|'multiline'|'optional';
}
export const modules: Record<string,{fields:ToolField[]}>;
export function calculateModule(name:string,values:Record<string,FormDataEntryValue>): Record<string,number>;
