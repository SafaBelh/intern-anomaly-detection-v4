import { lazy, Suspense } from "react";
import { Navigate, useNavigate } from "react-router-dom";
import { CmdPaletteProvider } from "@/contexts/CmdPaletteContext";
import { useAuth } from "@/contexts/authContextValue";
import { ErrorBoundary } from "@/shared/ui/ErrorBoundary";
import { RouteLoadingFallback } from "@/shared/ui/RouteLoadingFallback";

const WidgetsView = lazy(() => import("@/features/widgets/WidgetsView").then((module) => ({ default: module.WidgetsView })));

export function WidgetStudioRoute() {
  const navigate = useNavigate();
  const { user, isEngineAdmin } = useAuth();

  if (!user) return <Navigate to="/login" replace />;
  if (!isEngineAdmin) return <Navigate to="/dashboard" replace />;

  return (
    <CmdPaletteProvider onNavigate={(page) => navigate(`/${page}`)}>
      <ErrorBoundary resetKey="widget-studio">
        <Suspense fallback={<RouteLoadingFallback />}>
          <WidgetsView />
        </Suspense>
      </ErrorBoundary>
    </CmdPaletteProvider>
  );
}
