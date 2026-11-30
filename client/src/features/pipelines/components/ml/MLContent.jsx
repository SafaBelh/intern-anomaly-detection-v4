import { BarChart2, GitMerge, Microscope, TrendingUp, Users } from "lucide-react";
import { MLGroupAnalysisSection } from "./MLGroupAnalysisSection";
import { MLKpiGrid } from "./MLKpiGrid";
import { MLScoresSection } from "./MLScoresSection";
import { MLScatterSection } from "./MLScatterSection";
import { MLSectionDivider } from "./MLSectionDivider";
import { MLSeriesRadarSection } from "./MLSeriesRadarSection";
import { MLTrendsSection } from "./MLTrendsSection";
import { useMLContentModel } from "./useMLContentModel";
import styles from "./MLContent.module.css";

export function MLContent({ pipeline }) {
  const model = useMLContentModel(pipeline);

  return (
    <div className={styles.root}>
      <MLKpiGrid model={model} />
      <MLSectionDivider label="Tendances temporelles" lucide={TrendingUp} />
      <MLTrendsSection model={model} />
      <MLSectionDivider label="Analyse par groupe (série)" lucide={Users} />
      <MLGroupAnalysisSection model={model} />
      <MLSectionDivider label="Séries et radar par groupe" lucide={GitMerge} />
      <MLSeriesRadarSection model={model} />
      <MLSectionDivider label="Scores et paramètres" lucide={BarChart2} />
      <MLScoresSection model={model} />
      <MLSectionDivider label="Scatter plot anomalies" lucide={Microscope} />
      <MLScatterSection model={model} />
    </div>
  );
}
