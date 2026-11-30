import { AlertsWidget } from "./elements/AlertsWidget.js";
import { AnomaliesWidget } from "./elements/AnomaliesWidget.js";
import { ScoreWidget } from "./elements/ScoreWidget.js";
import { configureAnomalyWidgets } from "./runtime/runtimeConfig.js";

function defineOnce(tagName, elementClass) {
  if (!customElements.get(tagName)) customElements.define(tagName, elementClass);
}

function registerAnomalyWidgets() {
  defineOnce("anomaly-alerts-workspace", AlertsWidget);
  defineOnce("anomaly-anomalies-workspace", AnomaliesWidget);
  defineOnce("anomaly-score-checker", ScoreWidget);
}

function setupAnomalyWidgets(config = {}) {
  configureAnomalyWidgets(config);
  registerAnomalyWidgets();
}

registerAnomalyWidgets();

export {
  AlertsWidget,
  AnomaliesWidget,
  ScoreWidget,
  configureAnomalyWidgets,
  registerAnomalyWidgets,
  setupAnomalyWidgets,
};
