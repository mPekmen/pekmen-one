'use client';
import {Children,isValidElement,useState,type ReactNode} from 'react';
import * as Select from '@radix-ui/react-select';
import {Check,ChevronDown,ChevronUp} from 'lucide-react';

type Props={children:ReactNode;label:string;name?:string;value?:string|number;defaultValue?:string|number;disabled?:boolean;onChange?:(event:{target:{value:string}})=>void};
type OptionProps={value:string|number;children:ReactNode;disabled?:boolean};
// Encode every option, including an empty selection, so no value collides with Radix's placeholder.
const encode=(value:string)=>'v:'+value;
export function OneSelect({children,label,name,value,defaultValue,disabled,onChange}:Props){
 const options=Children.toArray(children).filter((node):node is React.ReactElement<OptionProps>=>isValidElement<OptionProps>(node)&&node.type==='option').map(node=>({value:String(node.props.value),label:node.props.children,disabled:node.props.disabled}));
 const [internal,setInternal]=useState(()=>String(defaultValue??options[0]?.value??''));
 const selected=value===undefined?internal:String(value);
 const available=options.find(o=>o.value===selected);
 return <>
 {name&&<input type="hidden" name={name} value={selected} disabled={disabled}/>}
 <Select.Root value={available?encode(selected):''} disabled={disabled} onValueChange={next=>{
  if(!next.startsWith('v:'))return;
  const decoded=next.slice(2);if(!options.some(o=>o.value===decoded&&!o.disabled))return;
  if(value===undefined)setInternal(decoded);onChange?.({target:{value:decoded}});
 }}>
 <Select.Trigger type="button" className="one-select" aria-label={label}><Select.Value placeholder="Seçim yap"/><Select.Icon asChild><ChevronDown size={16}/></Select.Icon></Select.Trigger>
 <Select.Portal><Select.Content position="popper" sideOffset={6} collisionPadding={12} className="one-select-menu"><Select.ScrollUpButton className="one-select-scroll"><ChevronUp size={16}/></Select.ScrollUpButton><Select.Viewport className="one-select-viewport">{options.map(o=><Select.Item key={o.value} value={encode(o.value)} disabled={o.disabled} className="one-select-option"><Select.ItemText>{o.label}</Select.ItemText><Select.ItemIndicator><Check size={15}/></Select.ItemIndicator></Select.Item>)}</Select.Viewport><Select.ScrollDownButton className="one-select-scroll"><ChevronDown size={16}/></Select.ScrollDownButton></Select.Content></Select.Portal>
 </Select.Root></>;
}
