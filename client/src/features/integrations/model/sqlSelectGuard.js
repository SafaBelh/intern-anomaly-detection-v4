// Client-side mirror of the server SqlSelectGuard (common/util/SqlSelectGuard.java).
// The server remains authoritative — this is a first line of defense so the adapter workbench
// blocks non read-only SQL before it ever leaves the browser, with an inline message.

const FORBIDDEN_KEYWORDS = new Set([
  "insert", "update", "delete", "drop", "alter", "create", "truncate", "grant",
  "revoke", "merge", "call", "exec", "execute", "commit", "rollback", "savepoint",
  "into", "copy", "vacuum", "analyze", "lock", "attach", "pragma",
]);

function stripComments(sql) {
  return sql.replace(/\/\*[\s\S]*?\*\//g, " ").replace(/--.*$/gm, " ");
}

/**
 * @returns {{ ok: true, cleaned: string } | { ok: false, error: string }}
 * Read-only SELECT/WITH only, single statement, no forbidden (write/DDL) keyword.
 */
export function validateReadOnlySelect(sql) {
  if (!sql?.trim()) {
    return { ok: false, error: "La requête SQL de l'adaptateur est vide." };
  }
  let cleaned = stripComments(sql).trim();
  if (cleaned.endsWith(";")) cleaned = cleaned.slice(0, -1).trim();
  if (cleaned.includes(";")) {
    return { ok: false, error: "Une seule instruction est autorisée (pas de « ; » séparant plusieurs requêtes)." };
  }
  const lower = cleaned.toLowerCase();
  if (!lower.startsWith("select") && !lower.startsWith("with")) {
    return { ok: false, error: "La requête doit commencer par SELECT ou WITH." };
  }
  const forbidden = (lower.match(/[a-z]+/g) || []).find((word) => FORBIDDEN_KEYWORDS.has(word));
  if (forbidden) {
    return {
      ok: false,
      error: `Mot-clé interdit « ${forbidden} » : seules les requêtes SELECT en lecture seule sont autorisées (INSERT/UPDATE/DELETE/DROP/… sont bloqués).`,
    };
  }
  return { ok: true, cleaned };
}
