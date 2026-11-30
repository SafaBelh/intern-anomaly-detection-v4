const IDENTITY_COLOR_PALETTE = [
  "#D94F3D",
  "#3B82F6",
  "#10B981",
  "#F59E0B",
  "#8B5CF6",
  "#06B6D4",
  "#F97316",
  "#EC4899",
  "#84CC16",
  "#14B8A6",
];

const HEX_COLOR_RE = /^#?[0-9a-f]{6}$/i;
const SIGNED_INT_BUFFER = new Int32Array(1);

function toSignedInt32(value) {
  SIGNED_INT_BUFFER[0] = value;
  return SIGNED_INT_BUFFER[0];
}

function normalizeHexColor(value) {
  const raw = String(value || "").trim();
  if (!HEX_COLOR_RE.test(raw)) return null;
  return raw.startsWith("#") ? raw.toUpperCase() : `#${raw.toUpperCase()}`;
}

function stringHash(value) {
  const raw = String(value || "");
  let hash = 0;
  for (const char of raw) {
    hash = toSignedInt32(Math.imul(31, hash) + char.codePointAt(0));
  }
  return Math.abs(hash);
}

export function resolveIdentityColor(color, ...seeds) {
  const savedColor = normalizeHexColor(color);
  if (savedColor) return savedColor;

  const seed = seeds.map((value) => String(value || "").trim()).find(Boolean) || "default";
  return IDENTITY_COLOR_PALETTE[stringHash(seed) % IDENTITY_COLOR_PALETTE.length];
}

export function identityColorStyle(color, ...seeds) {
  const resolved = resolveIdentityColor(color, ...seeds);
  return {
    "--palette": resolved,
    "--palette-soft": `${resolved}38`,
  };
}
