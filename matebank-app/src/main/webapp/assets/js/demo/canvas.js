function wrapText(context, text, width) {
  return text.split(/\r?\n/).flatMap((paragraph) => {
    const lines = [];
    let line = "";
    for (const word of paragraph.match(/\s+|\S+/gu) ?? []) {
      if (context.measureText(line + word).width <= width) {
        line += word;
        continue;
      }
      if (line.trim()) lines.push(line.trimEnd());
      line = "";
      for (const char of Array.from(word.trimStart())) {
        if (context.measureText(line + char).width > width && line) {
          lines.push(line);
          line = "";
        }
        line += char;
      }
    }
    return [...lines, line.trimEnd()];
  });
}

export async function drawMeme(previewUrl, top, bottom) {
  const image = new Image();
  image.src = previewUrl;
  await image.decode();
  const canvas = document.createElement("canvas");
  const scale = 800 / Math.max(image.naturalWidth, image.naturalHeight);
  canvas.width = Math.round(image.naturalWidth * scale);
  canvas.height = Math.round(image.naturalHeight * scale);
  const context = canvas.getContext("2d");
  const { width, height } = canvas;
  context.drawImage(image, 0, 0, width, height);
  const inset = Math.min(width, height) * .05;
  const limit = width - inset * 2;
  const area = top && bottom ? height * .42 : height * .84;
  const fontSize = Math.floor(Math.min(width * .10, height * .18));

  function draw(text, atBottom) {
    if (!text) return;
    let size = fontSize;
    let lines;
    let step;
    do {
      context.font = `bold ${size}px "Microsoft YaHei", sans-serif`;
      lines = wrapText(context, text, limit);
      step = size * 1.18;
      size -= 1;
    } while (lines.length * step > area && size >= 8);

    context.textAlign = "center";
    context.textBaseline = "top";
    context.lineJoin = "round";
    context.strokeStyle = "#111";
    context.fillStyle = "#fff";
    context.lineWidth = Math.max(2, (size + 1) / 12);
    const start = atBottom ? height - inset - step * lines.length : inset;
    lines.forEach((line, index) => {
      const y = start + step * index;
      context.strokeText(line, width / 2, y, limit);
      context.fillText(line, width / 2, y, limit);
    });
  }

  draw(top, false);
  draw(bottom, true);
  return canvas.toDataURL("image/png");
}
