import { Navigate, Route, Routes } from "react-router-dom";
import { AppShell } from "@/app/layout/AppShell";
import { LoginRoute } from "./LoginRoute";
import { WidgetStudioRoute } from "./WidgetStudioRoute";

export function AppRouter() {
  return (
    <Routes>
      <Route path="/login" element={<LoginRoute />} />
      <Route path="/widgets" element={<WidgetStudioRoute />} />
      <Route path="/" element={<Navigate to="/dashboard" replace />} />
      <Route path="*" element={<AppShell />} />
    </Routes>
  );
}
