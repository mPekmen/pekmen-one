'use client';
import {BarChart,Bar,CartesianGrid,XAxis,YAxis,Tooltip,ResponsiveContainer,Cell} from 'recharts';
import {useReducedMotion} from 'motion/react';
type Day={key:string;label:string;seconds:number};
export function WeeklyChart({days,today,duration}:{days:Day[];today:string;duration:(seconds:number)=>string}){
 const reduced=useReducedMotion();
 const data=days.map(d=>({...d,hours:d.seconds/3600}));
 const ceiling=Math.max(1,Math.ceil(Math.max(...data.map(d=>d.hours))));
 return <div className="professional-chart" aria-label="Haftalık odak süreleri"><ResponsiveContainer width="100%" height={190}><BarChart data={data} margin={{top:8,right:8,bottom:0,left:-15}} accessibilityLayer><CartesianGrid vertical={false} stroke="var(--line)" strokeDasharray="3 4"/><XAxis dataKey="label" tickLine={false} axisLine={false} tick={{fill:'var(--muted)',fontSize:11}}/><YAxis domain={[0,ceiling]} allowDecimals={false} tickFormatter={v=>v+' sa'} tickLine={false} axisLine={false} tick={{fill:'var(--muted)',fontSize:11}}/><Tooltip cursor={{fill:'#9683f510'}} content={({active,payload})=>{const day=payload?.[0]?.payload as Day|undefined;return active&&day?<div className="rechart-tooltip"><span>{day.label}</span><strong>{duration(day.seconds)}</strong></div>:null;}}/><Bar dataKey="hours" radius={[5,5,0,0]} maxBarSize={32} isAnimationActive={!reduced}>{data.map(d=><Cell key={d.key} fill={d.key===today?'#9683f5':'#7565bb'}/>)}</Bar></BarChart></ResponsiveContainer>{days.every(d=>d.seconds===0)&&<p className="chart-empty">Bu hafta henüz odak kaydı yok.</p>}</div>;
}
