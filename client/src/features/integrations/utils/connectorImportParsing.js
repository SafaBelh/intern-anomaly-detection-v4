const BACKSLASH_CODE = 92;

function consumeLineComment(state, c) {
  if (c === "\n") {
    state.inLine = false;
    state.out += c;
  }
  return 1;
}

function consumeBlockComment(state, c, next) {
  if (c === "*" && next === "/") {
    state.inBlock = false;
    return 2;
  }
  return 1;
}

function consumeString(state, c, next) {
  state.out += c;
  if (c.codePointAt(0) === BACKSLASH_CODE) {
    state.out += next ?? "";
    return 2;
  }
  if (c === state.quote) {
    state.inString = false;
    state.quote = "";
  }
  return 1;
}

function consumeCode(state, c, next) {
  if (c === '"' || c === "'") {
    state.inString = true;
    state.quote = c;
    state.out += c;
    return 1;
  }
  if (c === "/" && next === "/") {
    state.inLine = true;
    return 2;
  }
  if (c === "/" && next === "*") {
    state.inBlock = true;
    return 2;
  }
  state.out += c;
  return 1;
}

function stripJsonc(text = "") {
  const state = { out: "", inString: false, quote: "", inLine: false, inBlock: false };
  let index = 0;
  while (index < text.length) {
    const c = text[index];
    const next = text[index + 1];
    let consumed = 1;
    if (state.inLine) consumed = consumeLineComment(state, c);
    else if (state.inBlock) consumed = consumeBlockComment(state, c, next);
    else if (state.inString) consumed = consumeString(state, c, next);
    else consumed = consumeCode(state, c, next);
    index += consumed;
  }
  return state.out.replace(/,(\s*[}\]])/g, "$1");
}

export function parseConnectorConfig(raw = "") {
  if (!raw || !String(raw).trim()) {
    return { ok: false, error: "Le contenu est vide. Collez ou chargez une configuration JSON.", value: null };
  }
  try {
    return { ok: true, value: JSON.parse(raw), jsonc: false };
  } catch (strictErr) {
    try {
      const cleaned = stripJsonc(raw);
      return { ok: true, value: JSON.parse(cleaned), jsonc: true };
    } catch (jsoncErr) {
      const msg = jsoncErr?.message || strictErr?.message || "JSON invalide";
      return { ok: false, error: "JSON invalide : " + msg, value: null };
    }
  }
}
