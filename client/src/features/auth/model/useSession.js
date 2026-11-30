import { useAppSelector } from "@/store/hooks";
import { selectAuthUser } from "./authSelectors";
import { selectPartnersByTenantId } from "@/features/integrations/model/erpConnectionSelectors";
import { selectActivePartnerId, selectActiveTenant } from "@/features/tenants/model/tenantSelectors";

// Keeps role and tenant session details consistent for components outside auth state
// Exposes the normalized session contract consumed by role-aware UI components

export function useSession() {
  const user = useAppSelector(selectAuthUser);
  const tenant = useAppSelector(selectActiveTenant);
  const activePartnerId = useAppSelector(selectActivePartnerId);
  const partnersByTenantId = useAppSelector(selectPartnersByTenantId);
  const isEngineAdmin = Boolean(user?.isEngineAdmin);
  const isSSO = Boolean(user?.isSSO);
  const partners = tenant?.id
    ? partnersByTenantId[tenant.id] || []
    : Object.values(partnersByTenantId || {}).flat();
  const partner = activePartnerId ? partners.find((item) => item.id === activePartnerId) || null : null;
  let userRole = "tenant_admin";
  if (isEngineAdmin) userRole = "engine_admin";
  else if (isSSO) userRole = "sso";

  return {
    user: user
      ? {
          name: user.name || "Utilisateur",
          // SSO users are viewers in this UI; non-SSO users retain administrative controls.
          role: userRole,
        }
      : null,
    tenant,
    partner,
    isSSO,
    isEngineAdmin,
    isTenantAdmin: !isEngineAdmin && !isSSO,
    isAdmin: !isSSO,
  };
}
