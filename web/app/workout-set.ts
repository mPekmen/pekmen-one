export type WorkoutSet = {
  repetitions?:number|null;
  holdSeconds?:number|null;
  addedLoadGrams?:number;
  rpeTenths?:number|null;
  repsInReserve?:number|null;
};

export function measureWorkoutSet(set:WorkoutSet) {
  function integer(value:number,min:number,max:number) {
    if(!Number.isSafeInteger(value) || value < min || value > max) throw Error('Invalid set measurement');
    return value;
  }
  if((set.repetitions == null) === (set.holdSeconds == null)) throw Error('Expected repetitions or hold time');
  const grams = integer(set.addedLoadGrams === undefined ? 0 : set.addedLoadGrams,0,2_000_000);
  if(set.rpeTenths != null) integer(set.rpeTenths,10,100);
  if(set.repsInReserve != null) integer(set.repsInReserve,0,10);
  return {
    addedLoadVolumeGramReps:set.repetitions == null ? null : integer(set.repetitions,1,10_000)*grams,
    addedLoadExposureGramSeconds:set.holdSeconds == null ? null : integer(set.holdSeconds,1,86_400)*grams,
  };
}
