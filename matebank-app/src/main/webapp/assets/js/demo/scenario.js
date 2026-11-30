const scenario = new URLSearchParams(location.search).get("demo");
const failed = new Set();

export const batchSize = 12;
export const emptyDemo = scenario === "empty";
export const blockedDownloadDemo = scenario === "download-blocked";
export const pause = () => new Promise((resolve) => setTimeout(resolve, 350));

export function failOnce(mode, key = mode) {
  if (scenario !== mode || failed.has(key)) return false;
  failed.add(key);
  return true;
}

export async function waitForList(trigger, simulateAuth = false) {
  await pause();
  const mode = trigger === "more" ? "error-more" : trigger === "search" ? "error-search" : "error";
  if (failOnce(mode) || (simulateAuth && mode === "error" && failOnce("auth-error"))) {
    throw new Error("本地演示加载失败");
  }
}
