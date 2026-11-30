import test from 'node:test';
import assert from 'node:assert/strict';
import {measureWorkoutSet} from '../app/workout-set.ts';

test('weighted repetitions and isometric exposure retain their units',()=>{
  assert.deepEqual(measureWorkoutSet({repetitions:8,addedLoadGrams:12500,repsInReserve:2}),
    {addedLoadVolumeGramReps:100000,addedLoadExposureGramSeconds:null});
  assert.deepEqual(measureWorkoutSet({holdSeconds:30,addedLoadGrams:5000}),
    {addedLoadVolumeGramReps:null,addedLoadExposureGramSeconds:150000});
  for(const invalid of [{},{repetitions:8,holdSeconds:30},{repetitions:1.2},{holdSeconds:1,rpeTenths:101}])
    assert.throws(()=>measureWorkoutSet(invalid));
});
