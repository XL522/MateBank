import samples from "./joke-samples.js";
import { emptyDemo, failOnce, pause } from "./scenario.js";

const categories = new Set(["programming", "misc", "pun"]);
const excludedFlags = ["religious", "racist", "sexist", "explicit", "nsfw"];

export async function getJoke({ category }, trigger, previousId) {
  await pause();
  const mode = trigger === "category" ? "error-category" : trigger === "next" ? "error-next" : "error";
  if (failOnce(mode)) throw new Error("本地演示加载失败");
  if (emptyDemo) return null;

  const candidates = samples.filter((item) => categories.has(item.category) &&
    (category === "all" || item.category === category) &&
    !excludedFlags.some((flag) => item.flags.includes(flag)));
  const alternatives = candidates.filter((item) => item.id !== previousId);
  const pool = alternatives.length ? alternatives : candidates;
  return pool[Math.floor(Math.random() * pool.length)] ?? null;
}
