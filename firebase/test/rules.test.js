import { after, before, beforeEach, test } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  assertFails, assertSucceeds, initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, getDoc, getDocs, limit, orderBy, query, setDoc, updateDoc, where,
} from 'firebase/firestore';

const profile = {
  fullName: 'Ana Cruz', email: 'ana@example.com', username: 'ana', profileCompleted: false,
};
const measurements = {
  gender: 'Female', age: 25, activityLevel: 'Sedentary', weight: 60.5, height: 160,
  goalType: 'Lose Weight', weeklySpeed: 0.25, dailyCalorieGoal: 1302, profileCompleted: true,
};
const meal = {
  date: '2026-12-27', mealType: 'Lunch', name: 'Chicken Adobo (1 serving)', kcal: 330,
  createdAt: new Date(), status: 'planned',
};

let env;
const dbOf = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const anaMeal = (db) => doc(db, 'users/ana/meals/m1');

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mealzy',
    firestore: { rules: readFileSync('firestore.rules', 'utf8') },
  });
});
after(() => env.cleanup());
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'users/ana'), profile);
    await setDoc(anaMeal(ctx.firestore()), meal);
  });
});

test('a user can register, finish onboarding and read their profile', async () => {
  const db = dbOf('ben');
  await assertSucceeds(setDoc(doc(db, 'users/ben'), profile));
  await assertSucceeds(setDoc(doc(db, 'users/ben'), measurements, { merge: true }));
  await assertSucceeds(getDoc(doc(db, 'users/ben')));
});

test('a user can plan, query, edit, consume and delete their meals', async () => {
  const db = dbOf('ana');
  await assertSucceeds(setDoc(doc(db, 'users/ana/meals/m2'), meal));
  await assertSucceeds(getDocs(query(collection(db, 'users/ana/meals'), where('date', '==', meal.date))));
  await assertSucceeds(updateDoc(anaMeal(db), { name: 'Sinigang', kcal: 260, mealType: 'Dinner' }));
  await assertSucceeds(updateDoc(anaMeal(db), { protein: 12.5, carbs: 30, fat: 0 }));
  await assertSucceeds(updateDoc(anaMeal(db), { status: 'consumed' }));
  await assertSucceeds(deleteDoc(anaMeal(db)));
});

for (const [who, uid] of [['another user', 'ben'], ['a signed-out visitor', null]]) {
  test(`${who} cannot read or change someone's data`, async () => {
    const db = dbOf(uid);
    await assertFails(getDoc(doc(db, 'users/ana')));
    await assertFails(getDocs(collection(db, 'users')));
    await assertFails(setDoc(doc(db, 'users/ana'), profile));
    await assertFails(deleteDoc(doc(db, 'users/ana')));
    await assertFails(getDoc(anaMeal(db)));
    await assertFails(getDocs(collection(db, 'users/ana/meals')));
    await assertFails(setDoc(doc(db, 'users/ana/meals/m2'), meal));
    await assertFails(updateDoc(anaMeal(db), { kcal: 1 }));
    await assertFails(deleteDoc(anaMeal(db)));
  });
}

test('invalid profiles are rejected', async () => {
  const ref = doc(dbOf('ana'), 'users/ana');
  for (const bad of [{ age: 9 }, { weight: 29 }, { height: '160' }, { gender: 'x' }, { goalType: 'x' }, { weeklySpeed: 2 }, { activityLevel: 5 }]) {
    await assertFails(setDoc(ref, bad, { merge: true }));
  }
});

test('weight-loss goals need an adult and at least 800 kcal', async () => {
  const ref = doc(dbOf('ana'), 'users/ana');
  await assertFails(setDoc(ref, { ...measurements, age: 17 }, { merge: true }));
  await assertFails(setDoc(ref, { ...measurements, dailyCalorieGoal: 799 }, { merge: true }));
  await assertSucceeds(setDoc(ref, { ...measurements, age: 18, dailyCalorieGoal: 800 }, { merge: true }));
  await assertFails(setDoc(ref, { age: 17 }, { merge: true })); // checked against the merged profile
  await assertSucceeds(setDoc(ref, { ...measurements, goalType: 'Maintain Weight', age: 12 }, { merge: true }));
});

test('invalid meals are rejected', async () => {
  const ref = doc(dbOf('ana'), 'users/ana/meals/m2');
  for (const bad of [{ kcal: 0 }, { kcal: 1.5 }, { name: '' }, { date: 'today' }, { mealType: 'Brunch' }, { status: 'x' },
    { protein: -1, carbs: 1, fat: 1 }, { protein: 1, carbs: '12', fat: 1 }, { protein: 1, carbs: 1, fat: 100001 },
    { protein: 12 }]) {
    await assertFails(setDoc(ref, { ...meal, ...bad }));
  }
});

test('a user can log, list, change and delete their weight', async () => {
  const db = dbOf('ana');
  const ref = doc(db, 'users/ana/weights/2026-12-27');
  await assertSucceeds(setDoc(ref, { date: '2026-12-27', kg: 58.5 }));
  await assertSucceeds(setDoc(ref, { date: '2026-12-27', kg: 58 }));
  await assertSucceeds(getDocs(query(collection(db, 'users/ana/weights'), orderBy('date', 'desc'), limit(90))));
  await assertFails(getDocs(collection(dbOf('ben'), 'users/ana/weights')));
  await assertFails(setDoc(doc(dbOf('ben'), 'users/ana/weights/2026-12-26'), { date: '2026-12-26', kg: 58 }));
  await assertSucceeds(deleteDoc(ref));
});

test('invalid weights are rejected', async () => {
  const db = dbOf('ana');
  for (const [day, data] of [
    ['2026-12-27', { date: '2026-12-26', kg: 58 }], ['today', { date: 'today', kg: 58 }],
    ['2026-12-27', { date: '2026-12-27', kg: 29.9 }], ['2026-12-27', { date: '2026-12-27', kg: '58' }],
    ['2026-12-27', { date: '2026-12-27', kg: 58, note: 'x' }],
  ]) await assertFails(setDoc(doc(db, `users/ana/weights/${day}`), data));
});

test('meals saved before "status" existed can still be edited', async () => {
  const { status, ...old } = meal;
  await env.withSecurityRulesDisabled((ctx) => setDoc(anaMeal(ctx.firestore()), old));
  await assertSucceeds(updateDoc(anaMeal(dbOf('ana')), { kcal: 300 }));
});

test('collections the app does not use are closed', async () => {
  await assertFails(getDoc(doc(dbOf('ana'), 'other/x')));
});
