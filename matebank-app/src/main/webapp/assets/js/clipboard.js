import { node } from "./ui.js";

export async function copyText(text) {
  if (navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return;
    } catch {
      // 部分浏览器会限制 Clipboard API，尝试兼容路径。
    }
  }
  const focus = document.activeElement;
  const input = node("textarea", { readonly: "", style: "position:fixed;left:-9999px;top:0" });
  input.value = text;
  document.body.append(input);
  input.select();
  try {
    if (!document.execCommand("copy")) throw new Error("Clipboard unavailable");
  } finally {
    input.remove();
    focus?.focus();
  }
}
