export const byId = (id) => document.getElementById(id);

export function node(tag, attributes = {}, label) {
  const element = document.createElement(tag);
  for (const [name, value] of Object.entries(attributes)) {
    element.setAttribute(name, value);
  }
  if (label !== undefined) element.textContent = label;
  return element;
}

export function status(element, message = "", tone = "") {
  element.textContent = message;
  element.dataset.tone = tone;
}

export function saveFile(url, filename) {
  const link = node("a", { href: url, download: filename, hidden: "" });
  document.body.append(link);
  link.click();
  link.remove();
}
