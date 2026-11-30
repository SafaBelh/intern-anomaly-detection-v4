export const applyVars = (node, vars) => {
  if (!node) return;
  Object.entries(vars).forEach(([key, value]) => node.style.setProperty(key, value));
};

export function stringifyDetail(value) {
  if (value === null || value === undefined) return "-";
  if (["string", "number", "boolean"].includes(typeof value)) return String(value);
  return JSON.stringify(
    value,
    (key, item) => (typeof item === "function" ? `[Function ${item.name || "anonymous"}]` : item),
    2,
  );
}
