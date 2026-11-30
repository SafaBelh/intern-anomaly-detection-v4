import { BarChart2, GitBranch, TriangleAlert, Users } from "lucide-react";

export const ADMIN_SECTIONS = [
  { id: "overview", label: "Vue générale", LucideComp: BarChart2 },
  { id: "tenants", label: "Locataires", LucideComp: Users },
  { id: "pipelines", label: "Pipelines", LucideComp: GitBranch },
  { id: "anomalies", label: "Anomalies", LucideComp: TriangleAlert },
];
