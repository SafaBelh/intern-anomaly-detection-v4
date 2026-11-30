function normalizeEndpoint(endpoint) {
  return endpoint?.trim() ? endpoint.replace(/\/+$/, "") : "/api/widgets";
}

function getRuntimeConfig() {
  return globalThis.window?.AnomalyIQWidgets;
}

function configureAnomalyWidgets(config = {}) {
  if (!globalThis.window) return;
  globalThis.window.AnomalyIQWidgets = {
    ...globalThis.window.AnomalyIQWidgets,
    ...config,
    defaults: {
      ...globalThis.window.AnomalyIQWidgets?.defaults,
      ...config.defaults,
    },
  };
  globalThis.window.dispatchEvent(new CustomEvent("anomaly-widgets-configured"));
}

function resolveEndpoint(element) {
  return normalizeEndpoint(element?.endpoint || getRuntimeConfig()?.endpoint);
}

function resolveNamedFunction(name) {
  if (!name || !globalThis.window) return undefined;
  return name.split(".").reduce((value, part) => value?.[part], globalThis.window);
}

async function resolveRuntimeToken(element) {
  const directToken = element?.token || element?.getAttribute?.("token");
  if (directToken) return directToken;

  const providerName = element?.tokenProvider || element?.getAttribute?.("token-provider");
  const provider = typeof providerName === "function" ? providerName : resolveNamedFunction(providerName);
  if (typeof provider === "function") return provider(element);

  const config = getRuntimeConfig();
  if (typeof config?.tokenProvider === "function") return config.tokenProvider(element);
  return config?.token ?? "";
}

export { configureAnomalyWidgets, getRuntimeConfig, resolveEndpoint, resolveRuntimeToken };
