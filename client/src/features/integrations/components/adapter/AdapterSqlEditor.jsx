import { useMemo, useRef } from "react";
import styles from "./AdapterSqlWorkbench.module.css";

const SQL_KEYWORDS =
  "select|from|where|join|left|right|inner|outer|full|cross|on|group|by|order|having|union|all|" +
  "distinct|as|and|or|not|in|is|null|case|when|then|else|end|between|like|exists|with|limit|offset|desc|asc";
const SQL_FUNCTIONS =
  "sum|count|avg|min|max|coalesce|nullif|cast|trim|upper|lower|year|month|day|isnull|ifnull|nvl|" +
  "substring|substr|extract|round|abs|to_date|to_char|to_number|concat|length|date_trunc";

const TOKEN_PARTS = [
  String.raw`(--[^\n]*)`,
  String.raw`(/\*[\s\S]*?\*/)`,
  String.raw`('(?:[^']|'')*')`,
  String.raw`\b(${SQL_KEYWORDS})\b`,
  String.raw`\b(${SQL_FUNCTIONS})(?=\s*\()`,
  String.raw`\b(\d+(?:\.\d+)?)\b`,
];

const TOKEN_RE = new RegExp(TOKEN_PARTS.join("|"), "gi");

function highlightSql(sql) {
  const escaped = String(sql || "").replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");
  return escaped.replace(TOKEN_RE, (match, lineComment, blockComment, stringValue, keyword, sqlFunction, number) => {
    if (lineComment || blockComment) return `<span class="${styles.tokComment}">${match}</span>`;
    if (stringValue) return `<span class="${styles.tokString}">${match}</span>`;
    if (keyword) return `<span class="${styles.tokKeyword}">${match}</span>`;
    if (sqlFunction) return `<span class="${styles.tokFunction}">${match}</span>`;
    if (number) return `<span class="${styles.tokNumber}">${match}</span>`;
    return match;
  });
}

export function SqlEditor({ value, onChange, onRun, placeholder }) {
  const taRef = useRef(null);
  const preRef = useRef(null);
  const gutterRef = useRef(null);
  const lineCount = useMemo(() => String(value || "").split("\n").length, [value]);
  const html = useMemo(() => highlightSql(value) + "\n", [value]);

  const syncScroll = () => {
    const ta = taRef.current;
    if (!ta) return;
    if (preRef.current) {
      preRef.current.scrollTop = ta.scrollTop;
      preRef.current.scrollLeft = ta.scrollLeft;
    }
    if (gutterRef.current) gutterRef.current.scrollTop = ta.scrollTop;
  };

  return (
    <div className={styles.editorShell}>
      <div ref={gutterRef} className={styles.editorGutter} aria-hidden>
        {Array.from({ length: lineCount }, (_, index) => (
          <div key={index} className={styles.gutterLine}>{index + 1}</div>
        ))}
      </div>
      <div className={styles.editorArea}>
        <pre ref={preRef} className={styles.editorHighlight} aria-hidden dangerouslySetInnerHTML={{ __html: html }} />
        <textarea
          ref={taRef}
          value={value || ""}
          onChange={(event) => onChange(event.target.value)}
          onScroll={syncScroll}
          onKeyDown={(event) => {
            if ((event.ctrlKey || event.metaKey) && event.key === "Enter") {
              event.preventDefault();
              onRun?.();
            }
          }}
          spellCheck={false}
          wrap="off"
          className={styles.editorTextarea}
          placeholder={placeholder}
        />
      </div>
    </div>
  );
}
