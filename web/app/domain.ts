export function effectiveDay(epoch:number,rollover:number){
 const d=new Date(epoch);
 if(d.getHours()<rollover)d.setDate(d.getDate()-1);
 return [d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-');
}
export function sameWinningPayload(winner:Record<string,unknown>,requested:Record<string,unknown>){
 return Object.entries(requested).every(([k,v])=>k==='sync'||winner[k]===v);
}
export function boundedElapsed(now:number,start:number,remaining:number|null){
 return Math.max(0,Math.min(now-start,remaining??Number.MAX_SAFE_INTEGER));
}
