const SQL_ID = /^[A-Za-z_]\w*$/;

export function isSafeSqlIdentifier(name) {
  if (typeof name !== "string") return false;
  const value = name.trim();
  return value.length > 0 && value.length <= 64 && SQL_ID.test(value);
}

export const asArray = (value) => {
  if (Array.isArray(value)) return value;
  if (value == null) return [];
  return [value];
};
const colName = (column) => (typeof column === "string" ? column : column?.name);
export const tableColumns = (table) => asArray(table?.columns || table?.cols).map(colName).filter(Boolean);

export function tableNameSet(config) {
  return new Set(asArray(config?.schema?.tables).map((table) => table?.name).filter(Boolean));
}

export function columnSetFor(config, tableName) {
  const table = asArray(config?.schema?.tables).find((item) => item?.name === tableName);
  return new Set(tableColumns(table));
}
