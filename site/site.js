"use strict";
const $ = (id) => document.getElementById(id);
const fmt = (n) => n.toLocaleString("en-US");

// Same numbers as the app: CalorieCalculator, GoalPlanner, GoalSafety and ProfileLimits in domain/.
const LIMITS = { age: [10, 100, "years"], height: [100, 250, "cm"], weight: [30, 250, "kg"] };
function planGoal({ gender, age, height, weight, activity, goal, pace }) {
  const bmr = 10 * weight + 6.25 * height - 5 * age + (gender === "Male" ? 5 : -161);
  const maintenance = bmr * activity;
  const floor = gender === "Male" ? 1500 : 1200;
  const change = goal === "lose" ? -pace * 1100 : goal === "gain" ? pace * 1100 : 0;
  const target = Math.round(maintenance + change);
  const lose = goal === "lose";
  return {
    target, floor,
    maintenance: Math.round(maintenance),
    block: lose && age < 18 ? "age" : lose && target < 800 ? "low" : null,
    belowFloor: lose && target < floor,
    safePace: Math.max(0, Math.floor(((maintenance - floor) / 1100) * 100 + 1e-9) / 100),
  };
}

// The app's own offline list (LocalFoods.kt): name, serving, kcal, drawing.
const FOODS = [
  ["Tapsilog", "1 plate", 650, "silog"], ["Chicken Adobo", "1 serving", 330, "stew"], ["Pork Adobo", "1 serving", 420, "stew"],
  ["Sinigang na Baboy", "1 bowl", 260, "soup"], ["Sinigang na Hipon", "1 bowl", 180, "soup"], ["Tinola", "1 bowl", 200, "soup"],
  ["Kare-Kare", "1 serving", 450, "stew"], ["Lechon Kawali", "1 serving", 500, "stew"], ["Tocilog", "1 plate", 700, "silog"],
  ["Longsilog", "1 plate", 720, "silog"], ["Pancit Canton", "1 cup", 300, "noodles"], ["Lumpiang Shanghai", "3 pcs", 210, "roll"],
  ["Fried Galunggong", "1 pc", 160, "fish"], ["Steamed Rice", "1 cup", 205, "rice"], ["Garlic Fried Rice", "1 cup", 290, "rice"],
  ["Pandesal", "1 pc", 90, "bread"], ["Fried Egg", "1 pc", 90, "egg"], ["Boiled Egg", "1 pc", 78, "egg"], ["Banana", "1 medium", 105, "fruit"],
  ["Apple", "1 medium", 95, "fruit"], ["Mango", "1 cup sliced", 100, "fruit"], ["Chicken Salad", "1 bowl", 250, "greens"],
  ["Vegetable Bowl", "1 bowl", 180, "greens"], ["Grilled Chicken Breast", "100 g", 165, "stew"], ["Oatmeal", "1 cup cooked", 160, "rice"],
  ["Whole Wheat Bread", "1 slice", 80, "bread"], ["Greek Yogurt", "1 cup", 130, "rice"], ["Milk", "1 glass", 150, "glass"],
  ["Halo-Halo", "1 glass", 350, "glass"], ["Turon", "1 pc", 230, "roll"],
].map(([name, serving, kcal, art]) => ({ name, serving, kcal, art }));
const food = (name) => FOODS.find((f) => f.name === name);
const drawing = (f) => `<svg class="food" viewBox="0 0 160 120" aria-hidden="true"><use href="#d-${f.art}"/></svg>`;
const icon = (name) => `<svg class="i" aria-hidden="true"><use href="#i-${name}"/></svg>`;

let goal = 1759;
const sampleDay = () => ["Tapsilog", "Sinigang na Baboy", "Steamed Rice", "Turon"].map((name, i) => ({ food: food(name), consumed: i === 0 }));
let meals = sampleDay();

// Daily goal
const calc = $("calc");
function updateGoal() {
  const data = new FormData(calc);
  const goalType = data.get("goal");
  $("paceRow").hidden = goalType === "maintain";
  let error = "";
  for (const [id, [min, max, unit]] of Object.entries(LIMITS)) {
    const value = $(id).valueAsNumber;
    const bad = !(value >= min && value <= max) || (id === "age" && !Number.isInteger(value));
    $(id).setAttribute("aria-invalid", bad);
    if (bad && !error) error = `${id[0].toUpperCase() + id.slice(1)} should be ${id === "age" ? "a whole number " : ""}from ${min} to ${max} ${unit}.`;
  }
  $("calcError").textContent = error;
  $("result").hidden = Boolean(error);
  if (error) return;
  const p = planGoal({
    gender: data.get("gender"), age: $("age").valueAsNumber, height: $("height").valueAsNumber, weight: $("weight").valueAsNumber,
    activity: Number(data.get("activity")), goal: goalType, pace: Number(data.get("pace")),
  });
  $("result").classList.toggle("warn", Boolean(p.block) || p.belowFloor);
  $("result").querySelector(".big").hidden = Boolean(p.block);
  $("kcal").textContent = fmt(p.target);
  $("note").textContent =
    p.block === "age" ? "Weight-loss goals are only available from age 18. You can maintain or gain weight, or talk to a doctor or registered nutritionist-dietitian."
    : p.block === "low" ? "This pace would put you under 800 kcal a day, which isn't safe without medical supervision. Please choose a slower pace or another goal."
    : p.belowFloor ? `That's below the ${fmt(p.floor)} kcal minimum Mealzy recommends. ${p.safePace >= 0.1 ? `Up to ${p.safePace} kg a week stays above it.` : "Maintaining your weight may suit you better."} Please talk to a doctor or registered nutritionist-dietitian.`
    : goalType === "maintain" ? "This keeps your weight about the same."
    : `Your body uses about ${fmt(p.maintenance)} kcal a day. This is ${fmt(Math.abs(p.target - p.maintenance))} ${goalType === "lose" ? "less" : "more"}.`;
  if (!p.block) { goal = p.target; updateDay(); }
}
calc.addEventListener("input", updateGoal);
calc.addEventListener("submit", (e) => e.preventDefault());

// Food list
function showFoods() {
  const q = $("food").value.trim().toLowerCase();
  const found = FOODS.filter((f) => f.name.toLowerCase().includes(q));
  $("foods").hidden = !found.length;
  $("noFood").hidden = found.length > 0;
  $("foods").innerHTML = found.map((f) => `<li>${drawing(f)}<span><b>${f.name}</b><small>${f.kcal} kcal · ${f.serving}<span data-count="${f.name}"></span></small></span><button class="add" type="button" data-food="${f.name}" aria-label="Plan ${f.name}">${icon("plus")}</button></li>`).join("");
  $("foods").scrollTop = 0;
  showCounts();
}
function showCounts() {
  for (const el of $("foods").querySelectorAll("[data-count]")) {
    const n = meals.filter((m) => m.food.name === el.dataset.count).length;
    el.textContent = n ? ` · ${n} planned` : "";
  }
}
$("food").addEventListener("input", showFoods);
$("foods").addEventListener("click", (e) => {
  const b = e.target.closest(".add");
  if (!b) return;
  meals.push({ food: food(b.dataset.food), consumed: false });
  showMeals();
  $("meals").scrollTop = $("meals").scrollHeight;
  $("dayStatus").textContent = `${b.dataset.food} planned. ${meals.length} meals in the day.`;
});

// The day
function showMeals() {
  $("meals").innerHTML = meals.map((m, i) => `<li><button type="button" data-meal="${i}">${drawing(m.food)}<span><b>${m.food.name}</b><small>${m.food.kcal} kcal</small></span><span class="state"></span></button></li>`).join("");
  showCounts();
  updateDay();
}
$("reset").addEventListener("click", () => {
  meals = sampleDay();
  showMeals();
  $("meals").scrollTop = 0;
  $("dayStatus").textContent = "Back to the first four meals.";
});
function updateDay() {
  const eaten = meals.reduce((sum, m) => sum + (m.consumed ? m.food.kcal : 0), 0);
  const left = goal - eaten;
  $("meals").querySelectorAll("button").forEach((b, i) => {
    if (b.getAttribute("aria-pressed") === String(meals[i].consumed)) return;
    b.setAttribute("aria-pressed", meals[i].consumed);
    b.querySelector(".state").innerHTML = meals[i].consumed ? `Consumed${icon("check")}` : "Consume";
  });
  const part = Math.min(100, (eaten / goal) * 100);
  $("arc").style.strokeDasharray = `${part} 100`;
  $("arc").style.opacity = part ? 1 : 0;
  $("eaten").textContent = fmt(eaten);
  $("left").textContent = fmt(Math.abs(left));
  $("leftWord").textContent = left < 0 ? "kcal over" : "kcal left";
  $("ofGoal").textContent = `${fmt(goal)} kcal`;
}
$("meals").addEventListener("click", (e) => {
  const b = e.target.closest("button");
  if (!b) return;
  const m = meals[b.dataset.meal];
  m.consumed = !m.consumed;
  updateDay();
  $("dayStatus").textContent = `${$("eaten").textContent} kcal eaten, ${$("left").textContent} ${$("leftWord").textContent}.`;
});

// Offline and theme
$("net").addEventListener("change", (e) => {
  $("signal").dataset.on = e.target.checked;
  $("netText").textContent = e.target.checked ? "On: the meal is sent to your account." : "Off: the meal is saved on the phone.";
});
const themes = $("themes");
themes.addEventListener("click", (e) => {
  const b = e.target.closest("[data-set]");
  if (!b) return;
  themes.dataset.theme = b.dataset.set;
  for (const x of themes.querySelectorAll("[data-set]")) x.setAttribute("aria-pressed", x === b);
  const [light, dark] = themes.querySelectorAll(".phone img");
  light.ariaHidden = String(b.dataset.set === "night");
  dark.ariaHidden = String(b.dataset.set === "day");
});

const header = document.querySelector(".top");
const stick = () => header.classList.toggle("stuck", scrollY > 24);
addEventListener("scroll", stick, { passive: true });
stick();
showFoods();
showMeals();
updateGoal();
