import { Database, FileText, FolderOpen, Globe } from "lucide-react";

export const STANDALONE_RECORD_TYPES = [
  { value: "INVOICE", label: "Facture" },
  { value: "COMMANDE", label: "Commande" },
  { value: "OTHER", label: "Autre document" },
];

export const CONNS = [
  { id: "jdbc", label: "JDBC", sub: "Base SQL", LucideComp: Database },
  { id: "api", label: "API REST", sub: "HTTP / Bearer", LucideComp: Globe },
  { id: "sftp", label: "SFTP", sub: "Fichiers", LucideComp: FolderOpen },
  { id: "csv", label: "CSV", sub: "Import", LucideComp: FileText },
];

export function unique(items) {
  return Array.from(new Set(items.filter(Boolean)));
}

export function safeAlias(name) {
  return (
    String(name || "source")
      .trim()
      .replace(/\W/g, "_")
      .replace(/_+/g, "_")
      .replace(/^_+|_+$/g, "")
      .toLowerCase() || "source"
  );
}

export function sourceNameFromFile(fileName = "") {
  return safeAlias(fileName.replace(/\.[^.]+$/, "") || "csv_source");
}

export function apiAuthHeader(authType) {
  if (authType === "API Key") return "X-API-Key";
  if (authType === "Basic Auth") return "Authorization";
  if (authType === "OAuth 2.0") return "Authorization";
  return "Authorization";
}

export function apiAuthToken(authType, token) {
  const trimmed = String(token || "").trim();
  if (!trimmed) return null;
  if ((authType === "Bearer token" || authType === "OAuth 2.0") && !/^Bearer\s+/i.test(trimmed)) {
    return `Bearer ${trimmed}`;
  }
  if (authType === "Basic Auth" && !/^Basic\s+/i.test(trimmed)) {
    return `Basic ${trimmed}`;
  }
  return trimmed;
}

export function cleanSourceError(message) {
  return String(message || "")
    .replaceAll("�chou�e", "échouée")
    .replaceAll("�chec", "échec")
    .replaceAll("�", "'");
}

export function parseSavedConfig(pipeline) {
  const raw = pipeline?.configJson ?? pipeline?.config ?? {};
  if (typeof raw === "string") {
    try {
      return JSON.parse(raw);
    } catch {
      return {};
    }
  }
  return raw && typeof raw === "object" ? raw : {};
}

export function driverClassNameFor(jdbcDriver) {
  return (
    {
      PostgreSQL: "org.postgresql.Driver",
      MySQL: "com.mysql.cj.jdbc.Driver",
      MSSQL: "com.microsoft.sqlserver.jdbc.SQLServerDriver",
      Oracle: "oracle.jdbc.OracleDriver",
    }[jdbcDriver] || "org.postgresql.Driver"
  );
}

export function standaloneKindFor(recordType) {
  if (recordType === "COMMANDE") return "COMMANDE";
  if (recordType === "INVOICE") return "FACTURE";
  return "CUSTOM";
}
